from zhixu.infrastructure.public_assets import page_response
"""Independent paper catalogue, editable categories and live report backlinks."""
import json
import shutil
import tempfile
import time
import uuid
from pathlib import Path
from urllib.parse import quote

from fastapi import HTTPException, Request
from fastapi.responses import FileResponse, RedirectResponse

from zhixu.library import category_order
from zhixu.library.papers import paper_entries, pdf_facts
from zhixu.infrastructure.access import ROOM, actor_id

MAX_PDF = 200 * 1024**2


def install_literature_routes(app, data, base, db, lock, session, csrf, thumbnails):
    access = app.state.access
    category_order.install(db)
    files = data / 'paper-files'
    files.mkdir(exist_ok=True, mode=0o700)
    with db() as c:
        c.executescript('''
        CREATE TABLE IF NOT EXISTS paper_categories(id TEXT PRIMARY KEY, name TEXT NOT NULL UNIQUE COLLATE NOCASE);
        CREATE TABLE IF NOT EXISTS library_papers(id TEXT PRIMARY KEY, title TEXT NOT NULL, pages INTEGER NOT NULL, created REAL NOT NULL);
        CREATE TABLE IF NOT EXISTS paper_labels(document TEXT PRIMARY KEY, title TEXT, category_id TEXT REFERENCES paper_categories(id));
        CREATE TABLE IF NOT EXISTS paper_category_suppressions(name TEXT PRIMARY KEY COLLATE NOCASE);
        CREATE TABLE IF NOT EXISTS library_paper_deletions(document TEXT PRIMARY KEY, created REAL NOT NULL);
        ''')

    def catalogue():
        # Derive backlinks from current published versions; removed/replaced references cannot linger.
        with lock:
            with db() as c:
                reports = c.execute('SELECT m.id,m.updated,v.id AS version,v.meta,rs.created_by FROM materials m JOIN versions v ON m.current=v.id JOIN resource_spaces rs ON rs.kind="material" AND rs.id=m.id AND rs.workspace_id="research-room" ORDER BY m.updated DESC').fetchall()
                uploaded = c.execute('SELECT p.* FROM library_papers p JOIN workspace_papers w ON w.paper_id=p.id WHERE w.workspace_id=? AND w.manual=1 ORDER BY p.created DESC',(ROOM,)).fetchall()
                labels = {r['paper_id']: dict(r) for r in c.execute('SELECT * FROM workspace_papers WHERE workspace_id=?',(ROOM,))}
                deleted = {r['paper_id'] for r in c.execute('SELECT paper_id FROM workspace_papers WHERE workspace_id=? AND removed_at IS NOT NULL',(ROOM,))}
            items = {}
            for report in reports:
                meta = json.loads(report['meta'])
                root = data / 'versions' / report['version']
                for entry in paper_entries(root, meta, report['id']):
                    pid = entry['id']
                    if pid in deleted:
                        continue
                    item = items.setdefault(pid, dict(entry, _root=root, _category=meta.get('topic', ''), _creator=report['created_by'], sources=[], manual=False, created=report['updated']))
                    item['sources'].append({'id': report['id'], 'title': meta['title'], 'date': meta.get('date', ''),
                        'url': '/materials/' + report['id'] + '/' + quote(meta['entry'], safe='/') if meta.get('entry') else '/papers/' + report['id'] + '?paper=' + pid})
            for row in uploaded:
                pid = row['id']
                if pid in deleted:
                    continue
                item = items.setdefault(pid, dict(id=pid, title=row['title'], pages=row['pages'], _category='', sources=[], created=row['created']))
                item.update(manual=True, _root=files, path=pid + '.pdf')
            with db() as c:
                suppressed={r['name'].casefold() for r in c.execute('SELECT name FROM workspace_category_suppressions WHERE workspace_id=?',(ROOM,))}
                categories=[dict(r) for r in c.execute('SELECT id,name FROM workspace_categories WHERE workspace_id=? ORDER BY name',(ROOM,))]
                existing={r['name'].casefold() for r in categories};changed=False
                for name in {x['_category'] for x in items.values() if x['_category']}:
                    if name!='未分类' and name.casefold() not in suppressed|existing:
                        cid=uuid.uuid4().hex;c.execute('INSERT INTO workspace_categories VALUES(?,?,?)',(cid,ROOM,name));categories.append({'id':cid,'name':name});existing.add(name.casefold());changed=True
                for pid,item in items.items():
                    if pid not in labels:
                        c.execute('INSERT OR IGNORE INTO workspace_papers(workspace_id,paper_id,created_by,created) VALUES(?,?,?,?)',(ROOM,pid,item.get('_creator',1),item['created']));changed=True
                if changed:access.sync_legacy(c)
            with db() as c:
                order = category_order.ranks(c, 'papers')
            categories.sort(key=lambda row: (order.get(row['id'], 1000000), row['name']))
            by_name = {r['name']: r['id'] for r in categories}
            thumbnail_states = thumbnails.statuses()
            for pid, item in items.items():
                label = labels.get(pid)
                item['category_id'] = label['category_id'] if label and label['category_override'] else by_name.get(item['_category'])
                if label and label['title']:
                    item['title'] = label['title']
                prefix = '/api/materials/library/papers/' + pid
                item.update(file_url=prefix + '/file', download_url=prefix + '/file?download=true', reader_url='/papers/library?paper=' + pid,
                            thumbnail_url=prefix + '/thumbnail', thumbnail_state=thumbnail_states.get(pid, 'pending'))
            return categories, items

    def load(pid=None):
        _, items = catalogue()
        if pid is None:
            return {'title': '文献库'}, [public(p) for p in items.values()]
        if pid not in items:
            raise HTTPException(404, '论文不存在。')
        item = items[pid]
        return item['_root'], item

    def public(item):
        return {k: v for k, v in item.items() if not k.startswith('_') and k != 'path'}

    @app.get('/literature')
    def page(request: Request):
        try:
            session(request)
        except HTTPException:
            return RedirectResponse('/login?next=/literature', 303)
        return page_response(base / 'static/literature.html')

    @app.get('/api/literature')
    def list_papers(request: Request):
        user = session(request)
        categories, items = catalogue()
        with db() as c:
            bookmarks = {r['document'] for r in c.execute('SELECT document FROM reading_states WHERE user_id=? AND bookmarked=1', (user['user_id'],))}
        return {'categories': categories, 'papers': [dict(public(p), bookmarked=p['id'] in bookmarks) for p in items.values()]}

    def category_name(body):
        name = body.get('name') if isinstance(body, dict) else None
        if not isinstance(name, str) or not 1 <= len(name.strip()) <= 40:
            raise HTTPException(422, '分类名称须为 1–40 个字符。')
        return name.strip()

    @app.delete('/api/literature/papers/{pid}')
    def delete_paper(pid: str, request: Request):
        csrf(request)
        with lock:
            with db() as c:
                if c.execute('SELECT 1 FROM workspace_papers WHERE workspace_id=? AND paper_id=? AND removed_at IS NOT NULL', (ROOM,pid)).fetchone():
                    return {'ok': True, 'repeated': True}
            _, items = catalogue()
            if pid not in items:
                raise HTTPException(404, '论文不存在，请刷新文献列表。')
            # Catalogue removal must survive rebuilding backlinks from published decks.
            # Keep originals and private notes: existing decks/tasks may still use them.
            with db() as c:
                c.execute('UPDATE workspace_papers SET removed_at=? WHERE workspace_id=? AND paper_id=?',(time.time(),ROOM,pid));access.sync_legacy(c)
        return {'ok': True}

    @app.post('/api/literature/categories')
    async def create_category(request: Request):
        csrf(request)
        name = category_name(await request.json())
        if name=='未分类':raise HTTPException(422,'未分类是默认归档位置，无需创建。')
        with lock, db() as c:
            c.execute('DELETE FROM workspace_category_suppressions WHERE workspace_id=? AND name=?',(ROOM,name))
            existing = c.execute('SELECT id,name FROM workspace_categories WHERE workspace_id=? AND name=?', (ROOM,name)).fetchone()
            if existing:
                return dict(existing)
            if c.execute('SELECT count(*) FROM workspace_categories WHERE workspace_id=?',(ROOM,)).fetchone()[0] >= 200:
                raise HTTPException(422, '分类最多 200 个。')
            cid = uuid.uuid4().hex
            c.execute('INSERT INTO workspace_categories VALUES(?,?,?)', (cid,ROOM,name));access.sync_legacy(c)
        return {'id': cid, 'name': name}

    def delete_category_name(name):
        if name=='未分类':raise HTTPException(422,'未分类是默认归档位置，不能删除。')
        with lock:
            _,items=catalogue()
            with db() as c:
                row=c.execute('SELECT id FROM workspace_categories WHERE workspace_id=? AND name=?',(ROOM,name)).fetchone()
                cid=row['id'] if row else None
                affected=[p['id'] for p in items.values() if cid and p['category_id']==cid]
                for pid in affected:
                    c.execute('UPDATE workspace_papers SET category_id=NULL,category_override=1 WHERE workspace_id=? AND paper_id=?',(ROOM,pid))
                c.execute('DELETE FROM category_order WHERE workspace_id=? AND kind=? AND item=?',(ROOM,'topics',name))
                if cid:
                    c.execute('DELETE FROM category_order WHERE workspace_id=? AND kind=? AND item=?',(ROOM,'papers',cid))
                    c.execute('UPDATE workspace_papers SET category_id=NULL,category_override=1 WHERE workspace_id=? AND category_id=?',(ROOM,cid))
                    c.execute('DELETE FROM workspace_categories WHERE workspace_id=? AND id=?',(ROOM,cid))
                c.execute('INSERT OR IGNORE INTO workspace_category_suppressions VALUES(?,?)',(ROOM,name));access.sync_legacy(c)
                for row in c.execute('SELECT d.id,d.meta FROM drafts d JOIN resource_spaces r ON r.kind="draft" AND r.id=d.id AND r.workspace_id="research-room" WHERE published IS NULL').fetchall():
                    meta=json.loads(row['meta'])
                    if meta.get('topic','').casefold()==name.casefold():
                        meta['topic']='未分类';c.execute('UPDATE drafts SET meta=?,updated=? WHERE id=?',(json.dumps(meta,ensure_ascii=False),time.time(),row['id']))
        return {'ok':True,'papers_moved':len(affected),'destination':'未分类'}

    @app.delete('/api/literature/categories/{cid}')
    def delete_category(cid:str,request:Request):
        csrf(request)
        with db() as c:row=c.execute('SELECT name FROM workspace_categories WHERE workspace_id=? AND id=?',(ROOM,cid)).fetchone()
        if not row:return {'ok':True,'repeated':True}
        return delete_category_name(row['name'])

    @app.get('/api/manage/topics')
    def list_topics(request:Request):
        access.require(session(request),'papers.manage')
        with db() as c:
            names={r['name'] for r in c.execute('SELECT name FROM workspace_categories WHERE workspace_id=?',(ROOM,))}
            names.update(json.loads(r['meta']).get('topic','') for r in c.execute('SELECT v.meta FROM materials m JOIN versions v ON v.id=m.current JOIN resource_spaces rs ON rs.kind="material" AND rs.id=m.id AND rs.workspace_id="research-room"'))
            names.update(json.loads(r['meta']).get('topic','') for r in c.execute('SELECT d.meta FROM drafts d JOIN resource_spaces rs ON rs.kind="draft" AND rs.id=d.id AND rs.workspace_id="research-room" WHERE published IS NULL'))
            deleted={r['name'].casefold() for r in c.execute('SELECT name FROM workspace_category_suppressions WHERE workspace_id=?',(ROOM,))}
            order = category_order.ranks(c, 'topics')
        return sorted((n for n in names if n and n!='未分类' and n.casefold() not in deleted), key=lambda n: (order.get(n, 1000000), n))

    @app.put('/api/manage/topics/order')
    @app.put('/api/literature/categories/order')
    async def reorder_categories(request: Request):
        csrf(request)
        body = await request.json()
        ids = body.get('ids') if isinstance(body, dict) else None
        previous = body.get('previous') if isinstance(body, dict) else None
        if any(not isinstance(value, list) or len(value)>2000 or any(not isinstance(x,str) for x in value)
               or len(value)!=len(set(value)) for value in (ids, previous)):
            raise HTTPException(422, '分类顺序无效。')
        kind = 'topics' if request.url.path.startswith('/api/manage/topics') else 'papers'
        with lock:
            current = list_topics(request) if kind=='topics' else [row['id'] for row in catalogue()[0]]
            if previous != current or set(ids) != set(current):
                raise HTTPException(409, '分类已发生变化，请刷新后重新排序。')
            with db() as c:
                c.execute('DELETE FROM category_order WHERE workspace_id=? AND kind=?', (ROOM,kind))
                c.executemany('INSERT INTO category_order VALUES(?,?,?,?)',
                              [(ROOM,kind,item,index) for index,item in enumerate(ids)])
        return {'ok': True}

    @app.delete('/api/manage/topics/{name:path}')
    def delete_topic(name:str,request:Request):
        csrf(request)
        return delete_category_name(category_name({'name':name}))

    @app.post('/api/literature/classify')
    async def classify(request: Request):
        csrf(request)
        body = await request.json()
        if not isinstance(body, dict):
            raise HTTPException(422, '分类信息无效。')
        ids, cid, title = body.get('ids'), body.get('category_id'), body.get('title')
        if not isinstance(ids, list) or not 1 <= len(ids) <= 100 or any(not isinstance(x, str) for x in ids):
            raise HTTPException(422, '请选中 1–100 篇论文。')
        if cid is not None and not isinstance(cid, str):
            raise HTTPException(422, '分类无效。')
        if title is not None and (len(ids) != 1 or not isinstance(title, str) or not 1 <= len(title.strip()) <= 200):
            raise HTTPException(422, '单篇论文标题须为 1–200 个字符。')
        with lock:
            _, items = catalogue()
            if any(pid not in items for pid in ids):
                raise HTTPException(404, '选中的论文已不存在，请刷新。')
            with db() as c:
                if cid is not None and not c.execute('SELECT 1 FROM workspace_categories WHERE workspace_id=? AND id=?', (ROOM,cid)).fetchone():
                    raise HTTPException(422, '分类不存在。')
                for pid in set(ids):
                    c.execute('UPDATE workspace_papers SET category_id=?,category_override=1,title=COALESCE(?,title) WHERE workspace_id=? AND paper_id=?',(cid,title.strip() if title is not None else None,ROOM,pid))
                access.sync_legacy(c)
        return {'ok': True}

    @app.post('/api/literature/upload')
    async def upload(request: Request, category_id: str | None = None):
        csrf(request)
        if shutil.disk_usage(data).free < 2 * 1024**3:
            raise HTTPException(507, '服务器空间不足，请先整理文件。')
        with tempfile.TemporaryDirectory(dir=data / 'tmp') as td:
            temp = Path(td) / 'paper.pdf'
            async with request.form(max_files=1, max_fields=0) as form:
                source = form.get('file')
                name = getattr(source, 'filename', '') or ''
                if not name or '/' in name or '\\' in name or Path(name).suffix.lower() != '.pdf':
                    raise HTTPException(422, '请选择 PDF 原稿，文件名不能包含目录。')
                size = 0
                with temp.open('wb') as out:
                    while chunk := await source.read(1024 * 1024):
                        size += len(chunk)
                        if size > MAX_PDF:
                            raise HTTPException(413, '单篇 PDF 不能超过 200MB。')
                        out.write(chunk)
                pid, pages, title = pdf_facts(temp)
            with lock:
                access.require(session(request),'papers.upload')
                _, items = catalogue()
                duplicate = pid in items
                with db() as c:
                    if category_id and not c.execute('SELECT 1 FROM workspace_categories WHERE workspace_id=? AND id=?', (ROOM,category_id)).fetchone():
                        raise HTTPException(422, '分类不存在，请重新选择。')
                    dest = files / (pid + '.pdf')
                    created_file = not dest.exists()
                    try:
                        if created_file:
                            temp.replace(dest)
                        c.execute('INSERT OR IGNORE INTO library_papers VALUES(?,?,?,?)', (pid, title or Path(name).stem[:200], pages, time.time()))
                        c.execute('INSERT INTO workspace_papers(workspace_id,paper_id,manual,created_by,created) VALUES(?,?,1,?,?) ON CONFLICT(workspace_id,paper_id) DO UPDATE SET manual=1,removed_at=NULL',(ROOM,pid,session(request)['user_id'],time.time()))
                        if category_id and (not duplicate or 'papers.manage' in session(request)['permissions']):
                            c.execute('UPDATE workspace_papers SET category_override=1,category_id=? WHERE workspace_id=? AND paper_id=?',(category_id,ROOM,pid))
                        access.sync_legacy(c)
                        c.commit()
                    except Exception:
                        if created_file:
                            dest.unlink(missing_ok=True)
                        raise
            thumbnails.enqueue(pid, dest)
            return {'id': pid, 'title': title or Path(name).stem, 'duplicate': duplicate, 'pages': pages}

    load.inventory = catalogue
    return load
