"""Same-account companion notes for a versioned playback window."""

import hashlib
import io
import json
import mimetypes
import os
import re
import time
import uuid
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import quote, urlsplit

from fastapi import HTTPException, Request
from fastapi.responses import FileResponse, RedirectResponse, Response
from starlette.concurrency import run_in_threadpool
from pypdf import PdfReader

from zhixu.infrastructure.public_assets import page_response
from zhixu.library.content import safe_name
from zhixu.presentations.editor_service import editable, engine
from zhixu.presentations.speaker_documents import FORMATS, DOCUMENT_FORMATS, document_html

LIVE_SECONDS = 75
SESSION_SECONDS = 12 * 3600
MAX_FILE = 10 * 1024**2
MAX_HTML = 2 * 1024**2
HTML_POLICY = "sandbox; default-src 'none'; style-src 'unsafe-inline'; img-src data:; font-src data:; frame-ancestors 'self'; base-uri 'none'; form-action 'none'"


class Anchors(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()

    def handle_starttag(self, tag, attrs):
        for key, value in attrs:
            if value and (key == 'id' or (tag == 'a' and key == 'name')):
                self.ids.add(value)


def inspect_notes(content, kind):
    if kind in DOCUMENT_FORMATS:
        return None, document_html(content, kind)[1]
    if kind == 'pdf':
        try:
            if not content.startswith(b'%PDF-'):
                raise ValueError()
            reader = PdfReader(io.BytesIO(content))
            if reader.is_encrypted:
                raise ValueError()
            pages = len(reader.pages)
            if not 1 <= pages <= 500:
                raise ValueError()
        except Exception as error:
            raise HTTPException(422, '请选择未加密、最多 500 页的有效 PDF。') from error
        return pages, []
    try:
        source = content.decode('utf-8-sig')
    except UnicodeError as error:
        raise HTTPException(422, 'HTML 讲稿须使用 UTF-8 编码。') from error
    parser = Anchors()
    parser.feed(source)
    return None, sorted(parser.ids)


def anchor_id(value):
    return value[0] if isinstance(value, (list, tuple)) else value


def effective_mapping(source, slides):
    if source['value'] is not None:
        return json.loads(source['value'])
    if source['format'] != 'html':
        return {}
    anchors = set(json.loads(source['anchors']))
    return {slide['id']: slide['id'] for slide in slides if slide['id'] in anchors}


def promote_sources(c, draft, material, version):
    """Carry private associations into the publication and retain only matching maps."""
    head = c.execute('SELECT revision FROM editor_heads WHERE draft_id=?', (draft,)).fetchone()
    if head:
        c.execute("""INSERT OR IGNORE INTO speaker_maps(source_id,revision,value)
            SELECT m.source_id,?,m.value FROM speaker_maps m JOIN speaker_sources s ON s.id=m.source_id
            WHERE s.kind='draft' AND s.target=? AND m.revision=?""", (version, draft, head['revision']))
        c.execute("""DELETE FROM speaker_sources WHERE kind='draft' AND target=?
            AND bundle_revision IS NOT NULL AND bundle_revision<>?""", (draft, head['revision']))
    c.execute("""UPDATE speaker_sources SET target=?,kind='published',
        bundle_revision=CASE WHEN bundle_path IS NOT NULL THEN ? END WHERE kind='draft' AND target=?""",
        (material, version, draft))
    c.execute("DELETE FROM speaker_sessions WHERE kind='draft' AND target=?", (draft,))


def install_speaker(app, data, base, db, lock, session, csrf, draft_row, record_access):
    access = app.state.access
    with db() as c:
        c.executescript("""
        CREATE TABLE IF NOT EXISTS speaker_sessions(
          id TEXT PRIMARY KEY, play_token TEXT NOT NULL UNIQUE, user_id INTEGER NOT NULL, desktop TEXT NOT NULL,
          kind TEXT NOT NULL, target TEXT NOT NULL, revision TEXT NOT NULL,
          title TEXT NOT NULL, slides TEXT NOT NULL, page INTEGER NOT NULL, total INTEGER NOT NULL,
          sources_revision INTEGER NOT NULL DEFAULT 0,
          started REAL NOT NULL, touched REAL NOT NULL);
        CREATE INDEX IF NOT EXISTS speaker_sessions_owner ON speaker_sessions(user_id,touched);
        CREATE TABLE IF NOT EXISTS speaker_sources(
          id TEXT PRIMARY KEY, user_id INTEGER NOT NULL, kind TEXT NOT NULL, target TEXT NOT NULL,
          name TEXT NOT NULL, format TEXT NOT NULL, bundle_path TEXT, bundle_revision TEXT,
          content BLOB, pages INTEGER, anchors TEXT NOT NULL);
        CREATE INDEX IF NOT EXISTS speaker_sources_owner ON speaker_sources(user_id,kind,target);
        CREATE TABLE IF NOT EXISTS speaker_maps(
          source_id TEXT NOT NULL REFERENCES speaker_sources(id) ON DELETE CASCADE,
          revision TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(source_id,revision));
        CREATE TRIGGER IF NOT EXISTS speaker_purge_draft AFTER DELETE ON drafts BEGIN
          DELETE FROM speaker_sources WHERE kind='draft' AND target=OLD.id;
          DELETE FROM speaker_sessions WHERE kind='draft' AND target=OLD.id;
        END;
        """)

    def resource(kind, target, user):
        if not re.fullmatch(r'[0-9a-f]{32}', target):
            raise HTTPException(404, '稿件不存在。')
        if kind == 'draft':
            access.require(user, 'content.edit')
            access.resource('draft', target, user)
            row = draft_row(target)
            return data/'drafts'/target, json.loads(row['meta']), None
        if kind != 'published':
            raise HTTPException(404, '稿件不存在。')
        access.resource('material', target, user)
        with db() as c:
            row = c.execute('SELECT v.id,v.meta FROM materials m JOIN versions v ON m.current=v.id WHERE m.id=?', (target,)).fetchone()
        if not row:
            raise HTTPException(404, '这份演示已下架或不存在。')
        return data/'versions'/row['id'], json.loads(row['meta']), row['id']

    def active(sid, user, desktop=False, with_slides=False):
        now = time.time()
        with db() as c:
            fields = ('p.id,p.user_id,p.desktop,p.kind,p.target,p.revision,p.title,'
                      'p.page,p.total,p.sources_revision,p.touched')
            if with_slides:
                fields += ',p.slides'
            row = c.execute(f'''SELECT {fields} FROM speaker_sessions p JOIN sessions s
                ON p.desktop=s.hash AND p.user_id=s.user_id
                WHERE p.id=? AND p.user_id=? AND p.started>? AND s.expires>?''',
                (sid, user['user_id'], now-SESSION_SECONDS, now)).fetchone()
        if not row or (desktop and row['desktop'] != user['hash']):
            raise HTTPException(404, '演示已结束。')
        root, meta, revision = resource(row['kind'], row['target'], user)
        if row['kind']=='draft' and row['revision'].startswith('html-'):
            if legacy_revision(legacy_entry(root, meta)) != row['revision']:
                raise HTTPException(410, '导入稿件已更新，请在电脑重新开启演示。')
        if revision and revision != row['revision']:
            raise HTTPException(410, '已发布版本已更新，请在电脑重新开启演示。')
        return row, root, meta

    def summary(row):
        return {'id': row['id'], 'title': row['title'], 'page': row['page'],
                'total': row['total'], 'live': time.time()-row['touched'] < LIVE_SECONDS,
                'sources_revision': row['sources_revision']}

    def changed(c, row):
        c.execute('UPDATE speaker_sessions SET sources_revision=sources_revision+1 WHERE user_id=? AND kind=? AND target=?',
                  (row['user_id'], row['kind'], row['target']))

    def source_rows(c, row):
        return c.execute('''SELECT s.id,s.name,s.format,s.bundle_path,s.pages,s.anchors,m.value
            FROM speaker_sources s LEFT JOIN speaker_maps m ON s.id=m.source_id AND m.revision=?
            WHERE s.user_id=? AND s.kind=? AND s.target=? AND (s.bundle_revision IS NULL OR s.bundle_revision=?) ORDER BY s.rowid''',
            (row['revision'], row['user_id'], row['kind'], row['target'], row['revision'])).fetchall()

    def bundle_file(root, name, meta):
        path = safe_name(name)
        file = (root/path).resolve()
        papers = {item['path'] for item in meta.get('papers', [])}
        # Older ZIP imports tagged every PDF as a paper, including clearly named scripts.
        named_script = re.search(r'讲稿|(?:^|[\W_])(?:speaker[\W_]+)?notes?(?:$|[\W_])', file.stem, re.IGNORECASE)
        tagged_paper = path in papers and path != meta.get('notes') and not named_script
        if (path == meta.get('entry') or path.startswith(('assets/papers/', 'runtime/'))
                or tagged_paper or file.suffix.lower() not in FORMATS
                or not file.is_relative_to(root.resolve()) or not file.is_file()):
            raise HTTPException(404, '这份讲稿文件不可用。')
        return file

    def file_bytes(file, fmt):
        if file.stat().st_size > (MAX_FILE if fmt == 'pdf' else MAX_HTML):
            raise HTTPException(413, 'PDF 最多 10 MB，其他讲稿最多 2 MB。')
        return file.read_bytes()

    def add_bundle(row, root, meta, path):
        file = bundle_file(root, path, meta)
        fmt = FORMATS[file.suffix.lower()]
        with lock, db() as c:
            existing = c.execute('SELECT id FROM speaker_sources WHERE user_id=? AND kind=? AND target=? AND bundle_path=? AND bundle_revision=?',
                                 (row['user_id'], row['kind'], row['target'], path, row['revision'])).fetchone()
            if existing:
                return existing['id']
            pages, anchors = inspect_notes(file_bytes(file, fmt), fmt)
            return insert_source(c, row, file.name, fmt, path, None, pages, anchors)

    def insert_source(c, row, name, fmt, path, content, pages, anchors):
        if c.execute('SELECT count(*) FROM speaker_sources WHERE user_id=? AND kind=? AND target=? AND (bundle_revision IS NULL OR bundle_revision=?)',
                     (row['user_id'], row['kind'], row['target'], row['revision'])).fetchone()[0] >= 8:
            raise HTTPException(422, '每份稿件最多关联 8 份讲稿。')
        if content:
            used = c.execute('SELECT COALESCE(sum(length(content)),0) FROM speaker_sources WHERE user_id=?',
                             (row['user_id'],)).fetchone()[0]
            if used + len(content) > 50*1024**2:
                raise HTTPException(422, '讲稿上传空间已用满，请先移除旧文件。')
        identifier = uuid.uuid4().hex
        c.execute('INSERT INTO speaker_sources VALUES(?,?,?,?,?,?,?,?,?,?,?)',
                  (identifier, row['user_id'], row['kind'], row['target'], name, fmt, path, row['revision'] if path else None, content, pages,
                   json.dumps([item for item in anchors if len(anchor_id(item))<=180][:500], ensure_ascii=False)))
        changed(c, row)
        return identifier

    @app.get('/present/{kind}/{target}')
    def player(kind: str, target: str, request: Request):
        try:
            user = session(request)
        except HTTPException as error:
            if error.status_code != 401:
                raise
            return RedirectResponse('/login?next='+quote(request.url.path, safe=''), 303)
        root, meta, _ = resource(kind, target, user)
        if kind == 'published' and request.query_params.get('mode') == 'original':
            legacy_entry(root, meta)
            return RedirectResponse(f"/materials/{target}/{quote(meta['entry'], safe='/')}", 303)
        return page_response(base/'static/speaker-player.html')

    @app.get('/speaker/{sid}')
    def phone(sid: str, request: Request):
        try:
            session(request)
        except HTTPException as error:
            if error.status_code != 401:
                raise
            return RedirectResponse('/login?next='+quote(request.url.path, safe=''), 303)
        return page_response(base/'static/speaker.html')

    @app.post('/api/speaker')
    async def start(request: Request):
        csrf(request)
        user = session(request)
        body = await request.json()
        if not isinstance(body, dict) or not isinstance(body.get('target'), str):
            raise HTTPException(422, '请选择要演示的稿件。')
        kind, target = body.get('kind'), body['target']
        root, meta, revision = resource(kind, target, user)
        legacy = not editable(root)
        if legacy:
            entry = legacy_entry(root, meta)
            revision = revision or legacy_revision(entry)
            slides = []
        elif kind == 'draft':
            value = await run_in_threadpool(app.state.editor_bridge['read'], target, request)
            revision, deck = value['revision'], value['deck']
        else:
            value = await run_in_threadpool(engine, base, action='read', source=(root/'index.html').read_text())
            deck = value['deck']
        if not legacy:
            slides = [{key: slide[key] for key in ('id', 'title', 'notes')} for slide in deck['slides']]
            if not slides:
                raise HTTPException(422, '稿件还没有页面。')
        initial = next((i for i, slide in enumerate(slides) if slide['id']==body.get('slide')), 0)
        sid, play_token, now = uuid.uuid4().hex, uuid.uuid4().hex, time.time()
        with lock, db() as c:
            c.execute('DELETE FROM speaker_sessions WHERE started<? OR touched<?', (now-SESSION_SECONDS, now-900))
            if c.execute('SELECT count(*) FROM speaker_sessions WHERE user_id=? AND touched>?',
                         (user['user_id'], now-LIVE_SECONDS)).fetchone()[0] >= 8:
                raise HTTPException(409, '最多同时开启 8 份演示，请先结束不用的窗口。')
            c.execute('INSERT INTO speaker_sessions VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)',
                      (sid, play_token, user['user_id'], user['hash'], kind, target, revision, meta['title'] or '未命名演示',
                       json.dumps(slides, ensure_ascii=False), initial, len(slides), 0, now, now))
        row, _, _ = active(sid, user, desktop=True)
        if Path(meta.get('notes','')).suffix.lower() in FORMATS:
            try:
                await run_in_threadpool(add_bundle, row, root, meta, meta['notes'])
            except HTTPException:
                pass  # The mobile view still has built-in notes when an archived attachment is unavailable.
        entry_path = quote(meta['entry'], safe='/') if legacy else 'index.html'
        return {**summary(row), 'play_url': f'/speaker-player/{play_token}/{entry_path}',
                'slide': slides[initial]['id'] if slides else None, 'legacy':legacy}

    @app.get('/api/speaker/active')
    def discover(request: Request):
        user = session(request)
        with db() as c:
            ids = [row['id'] for row in c.execute('SELECT id FROM speaker_sessions WHERE user_id=? AND touched>? AND total>0 ORDER BY started DESC',
                                                 (user['user_id'], time.time()-LIVE_SECONDS))]
        result = []
        for sid in ids:
            try:
                row, _, _ = active(sid, user)
                result.append({**summary(row), 'kind':row['kind'], 'target':row['target']})
            except HTTPException:
                continue
        return {'sessions': result}

    @app.get('/api/speaker/{sid}')
    def status(sid: str, request: Request):
        return summary(active(sid, session(request))[0])

    @app.put('/api/speaker/{sid}')
    async def heartbeat(sid: str, request: Request):
        csrf(request)
        row, _, _ = active(sid, session(request), desktop=True, with_slides=True)
        body = await request.json()
        if not isinstance(body, dict):
            raise HTTPException(422, '播放位置无效。')
        slides = json.loads(row['slides'])
        index = next((i for i, slide in enumerate(slides) if slide['id']==body.get('slide')), None)
        if index is None:
            raise HTTPException(422, '播放位置无效。')
        with lock, db() as c:
            c.execute('UPDATE speaker_sessions SET page=?,touched=? WHERE id=?', (index, time.time(), sid))
        return {'ok': True}

    @app.post('/api/speaker/{sid}/pages')
    async def register_legacy_pages(sid: str, request: Request):
        csrf(request)
        user = session(request)
        body = await request.json()
        slides = body.get('slides') if isinstance(body, dict) else None
        if not isinstance(slides, list) or not 1 <= len(slides) <= 300:
            raise HTTPException(422, '未识别到 1–300 页演示。')
        keys = set()
        for slide in slides:
            if (not isinstance(slide, dict) or set(slide) != {'id','title','notes'}
                    or not all(isinstance(slide[k], str) for k in slide)
                    or not re.fullmatch(r'[a-zA-Z0-9_.:-]{1,180}', slide['id'])
                    or slide['id'] in keys or len(slide['title'])>150 or len(slide['notes'])>1500):
                raise HTTPException(422, '无法识别导入演示的页面。')
            keys.add(slide['id'])
        page = body.get('page')
        if type(page) is not int or not 0 <= page < len(slides):
            raise HTTPException(422, '播放页码无效。')
        with lock, db() as c:
            row, root, _ = active(sid, user, desktop=True)
            if editable(root):
                raise HTTPException(409, '此稿件使用知序播放器。')
            if row['total']:
                return summary(row)
            c.execute('UPDATE speaker_sessions SET slides=?,total=?,page=?,touched=? WHERE id=?',
                      (json.dumps(slides, ensure_ascii=False),len(slides),page,time.time(),sid))
        return {'ok': True}

    @app.post('/api/speaker/{sid}/end')
    def end(sid: str, request: Request):
        csrf(request)
        user = session(request)
        with lock, db() as c:
            c.execute('DELETE FROM speaker_sessions WHERE id=? AND desktop=? AND user_id=?',
                      (sid, user['hash'], user['user_id']))
        return {'ok': True}

    @app.get('/api/speaker/{sid}/notes')
    def notes(sid: str, request: Request):
        user = session(request)
        row, root, meta = active(sid, user, with_slides=True)
        if not row['total']:
            raise HTTPException(409, '电脑正在识别演示页面。')
        slides = json.loads(row['slides'])
        sources = []
        default_source = ''
        with db() as c:
            associated = source_rows(c, row)
        for item in associated:
            if item['bundle_path']:
                try:
                    bundle_file(root, item['bundle_path'], meta)
                except HTTPException:
                    continue
            if item['bundle_path'] and item['bundle_path'] == meta.get('notes'):
                default_source = item['id']
            sources.append({'id': item['id'], 'name': item['name'], 'format': item['format'],
                            'pages': item['pages'], 'map': effective_mapping(item, slides),
                            'url': f'/api/speaker/{sid}/files/{item["id"]}'})
        return {**summary(row), 'key': f'{user["user_id"]}:{row["kind"]}:{row["target"]}',
                'slides': slides, 'sources': sources,
                'default_source': default_source if not any(slide['notes'] for slide in slides) else ''}

    @app.get('/api/speaker/{sid}/sources')
    def manage_sources(sid: str, request: Request):
        row, root, meta = active(sid, session(request), desktop=True, with_slides=True)
        with db() as c:
            associated = source_rows(c, row)
        paths = []
        for file in root.rglob('*'):
            if file.suffix.lower() not in FORMATS:
                continue
            path = file.relative_to(root).as_posix()
            try:
                bundle_file(root, path, meta)
            except (HTTPException, ValueError):
                continue
            paths.append(path)
        slides = json.loads(row['slides'])
        return {'available': sorted(paths), 'slides': slides,
                'sources': [{'id': item['id'], 'name': item['name'], 'format': item['format'],
                             'pages': item['pages'], 'anchors': json.loads(item['anchors']),
                             'map': effective_mapping(item, slides)} for item in associated]}

    @app.post('/api/speaker/{sid}/sources')
    async def attach(sid: str, request: Request):
        csrf(request)
        row, root, meta = active(sid, session(request), desktop=True)
        if request.headers.get('content-type','').startswith('multipart/form-data'):
            async with request.form(max_files=1, max_fields=0) as form:
                file = form.get('file')
                name = Path(getattr(file, 'filename', '') or '').name
                fmt = FORMATS.get(Path(name).suffix.lower())
                if not fmt or len(name)>200:
                    raise HTTPException(422, '请选择 PDF、HTML、Word、Markdown 或 TXT 讲稿。')
                limit = MAX_FILE if fmt == 'pdf' else MAX_HTML
                content = await file.read(limit+1)
                if not content or len(content)>limit:
                    raise HTTPException(413, 'PDF 最多 10 MB，其他讲稿最多 2 MB。')
            pages, anchors = await run_in_threadpool(inspect_notes, content, fmt)
            with lock, db() as c:
                identifier = insert_source(c, row, name, fmt, None, content, pages, anchors)
        else:
            body = await request.json()
            if not isinstance(body, dict) or not isinstance(body.get('path'), str):
                raise HTTPException(422, '请选择稿件内的讲稿文件。')
            identifier = await run_in_threadpool(add_bundle, row, root, meta, body['path'])
        return {'id': identifier}

    @app.put('/api/speaker/{sid}/sources/{source_id}')
    async def map_source(sid: str, source_id: str, request: Request):
        csrf(request)
        row, _, _ = active(sid, session(request), desktop=True, with_slides=True)
        mapping = await request.json()
        ids = {slide['id'] for slide in json.loads(row['slides'])}
        if not isinstance(mapping, dict) or not set(mapping).issubset(ids):
            raise HTTPException(422, '请选择当前版本的幻灯片。')
        with lock, db() as c:
            item = next((item for item in source_rows(c, row) if item['id']==source_id), None)
            if not item:
                raise HTTPException(404, '讲稿已移除。')
            anchors = {anchor_id(value) for value in json.loads(item['anchors'])}
            for value in mapping.values():
                valid = (type(value) is int and 1 <= value <= item['pages']) if item['format']=='pdf' else isinstance(value,str) and value in anchors
                if not valid:
                    raise HTTPException(422, '讲稿页码或章节不存在。')
            c.execute('INSERT OR REPLACE INTO speaker_maps VALUES(?,?,?)',
                      (source_id, row['revision'], json.dumps(mapping, ensure_ascii=False)))
            changed(c, row)
        return {'ok': True}

    @app.delete('/api/speaker/{sid}/sources/{source_id}')
    def remove_source(sid: str, source_id: str, request: Request):
        csrf(request)
        row, _, _ = active(sid, session(request), desktop=True)
        with lock, db() as c:
            c.execute('DELETE FROM speaker_sources WHERE id=? AND user_id=? AND kind=? AND target=?',
                      (source_id, row['user_id'], row['kind'], row['target']))
            changed(c, row)
        return {'ok': True}

    @app.get('/api/speaker/{sid}/files/{source_id}')
    def attachment(sid: str, source_id: str, request: Request):
        row, root, meta = active(sid, session(request))
        with db() as c:
            item = c.execute('SELECT * FROM speaker_sources WHERE id=? AND user_id=? AND kind=? AND target=? AND (bundle_revision IS NULL OR bundle_revision=?)',
                             (source_id, row['user_id'], row['kind'], row['target'], row['revision'])).fetchone()
        if not item:
            raise HTTPException(404, '讲稿已移除。')
        content = item['content']
        if item['bundle_path']:
            file = bundle_file(root, item['bundle_path'], meta)
            if item['format']=='pdf':
                return FileResponse(file, media_type='application/pdf')
            content = file_bytes(file, 'html')
        if item['format'] in DOCUMENT_FORMATS:
            content, _ = document_html(content, item['format'])
        if item['format'] != 'pdf':
            return Response(content, media_type='text/html; charset=utf-8', headers={'Content-Security-Policy': HTML_POLICY})
        return Response(content, media_type='application/pdf')

    @app.get('/speaker-player/{token}/{path:path}')
    def playback_file(token: str, path: str, request: Request):
        # The opaque player frame cannot send cookies with module imports. This
        # separate capability stays on the desktop, and dies with its login.
        with db() as c:
            grant = c.execute('SELECT id,user_id FROM speaker_sessions WHERE play_token=?', (token,)).fetchone()
        if not grant:
            raise HTTPException(404)
        user = access.user(grant['user_id'])
        row, root, meta = active(grant['id'], user)
        name = safe_name(path)
        if not editable(root):
            response = legacy_asset(base, root, meta, name, token, request)
            if row['kind']=='published' and name==meta['entry']:
                record_access(user, 'view', row['target'], name)
            return response
        if name == 'index.html':
            file = (data/'editor-revisions'/row['target']/(row['revision']+'.html')
                    if row['kind']=='draft' else root/'index.html')
        elif name.startswith('runtime/'):
            folder = (base/'static/editor/runtime').resolve()
            file = (base/'static/editor'/name).resolve()
            if not file.is_relative_to(folder):
                raise HTTPException(404)
        else:
            file = (root/name).resolve()
            if not file.is_relative_to(root.resolve()) or file.suffix.lower() not in {
                    '.png','.jpg','.jpeg','.webp','.gif','.svg','.pdf'}:
                raise HTTPException(404)
        if not file.is_file():
            raise HTTPException(404, '播放资源已不存在。')
        if row['kind']=='published' and name=='index.html':
            record_access(user, 'view', row['target'], meta['entry'])
        kind = mimetypes.guess_type(file.name)[0]
        return FileResponse(file, media_type=kind, headers={'Access-Control-Allow-Origin': '*',
                            'Cross-Origin-Resource-Policy': 'cross-origin'})


def legacy_revision(entry):
    stat = entry.stat()
    key = f'{entry.name}:{stat.st_size}:{stat.st_mtime_ns}'
    return 'html-' + hashlib.sha256(key.encode()).hexdigest()


def legacy_entry(root, meta):
    name = meta.get('entry') or ''
    if Path(name).suffix.lower() not in {'.html', '.htm'}:
        raise HTTPException(422, '请先为这份演示选择 HTML 主入口。')
    entry = (root/safe_name(name)).resolve()
    if not entry.is_relative_to(root.resolve()) or not entry.is_file():
        raise HTTPException(404, '演示主入口不存在。')
    return entry


def legacy_asset(base, root, meta, name, token, request):
    entry = legacy_entry(root, meta)
    origin = urlsplit(os.getenv('LIBRARY_ORIGIN') or str(request.base_url))
    if origin.scheme not in {'http','https'} or not re.fullmatch(r'[a-zA-Z0-9.\[\]:-]+', origin.netloc):
        raise HTTPException(503, '播放地址配置无效。')
    prefix = f'{origin.scheme}://{origin.netloc}/speaker-player/{token}/'
    policy = (
        f"sandbox allow-scripts; default-src 'none'; script-src 'unsafe-inline' {prefix}; "
        f"style-src 'unsafe-inline' {prefix}; img-src {prefix} data: blob:; font-src {prefix} data:; "
        f"media-src {prefix} blob:; connect-src {prefix}; frame-ancestors 'self'; base-uri 'none'; form-action 'none'"
    )
    headers = {'Access-Control-Allow-Origin': '*', 'Cross-Origin-Resource-Policy': 'cross-origin',
               'Content-Security-Policy': policy, 'Referrer-Policy': 'no-referrer'}
    if name == 'zhixu-companion-bridge.js':
        return FileResponse(base/'static/speaker-legacy-bridge.js', media_type='application/javascript', headers=headers)
    file = (root/name).resolve()
    if not file.is_relative_to(root.resolve()) or not file.is_file() or file == root/'zhixu-deck.json':
        raise HTTPException(404)
    if file == entry:
        # Add the bridge to the served copy without modifying the archive.
        if file.stat().st_size > 8*1024**2:
            raise HTTPException(413, '导入演示的 HTML 主入口过大。')
        bridge = f'<script defer src="/speaker-player/{token}/zhixu-companion-bridge.js"></script>'
        try:
            content = file.read_text(encoding='utf-8-sig')
        except UnicodeError as error:
            raise HTTPException(422, '演示页面须使用 UTF-8 编码。') from error
        close = list(re.finditer(r'</body\s*>', content, re.IGNORECASE))
        index = close[-1].start() if close else len(content)
        return Response(content[:index]+bridge+content[index:], media_type='text/html', headers=headers)
    return FileResponse(file, media_type=mimetypes.guess_type(file.name)[0], headers=headers)
