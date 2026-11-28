from zhixu.infrastructure.public_assets import page_response
"""Account-private reading positions, bookmarks and a cross-paper note index."""
import json
import math
import time

from fastapi import HTTPException, Request
from fastapi.responses import FileResponse, RedirectResponse


ZOOMS = {'fit', '0.75', '1', '1.5', '2'}


def install_reading_routes(app, base, db, lock, session, csrf, library_load):
    with db() as c:
        c.executescript('''
        CREATE TABLE IF NOT EXISTS reading_states(
            user_id INTEGER NOT NULL REFERENCES users(id), document TEXT NOT NULL,
            page INTEGER NOT NULL DEFAULT 1, furthest INTEGER NOT NULL DEFAULT 0,
            scroll REAL NOT NULL DEFAULT 0, zoom TEXT NOT NULL DEFAULT 'fit',
            bookmarked INTEGER NOT NULL DEFAULT 0, last_read REAL, observed REAL NOT NULL DEFAULT 0,
            PRIMARY KEY(user_id,document));
        CREATE INDEX IF NOT EXISTS personal_reading_recent ON reading_states(user_id,last_read DESC);
        ''')

    def state_obj(row, pages):
        if row is None:
            return {'page': 1, 'furthest': 0, 'scroll': 0, 'zoom': 'fit', 'bookmarked': False, 'last_read': None, 'observed': 0}
        return {'page': min(row['page'], pages), 'furthest': min(row['furthest'], pages),
                'scroll': row['scroll'], 'zoom': row['zoom'], 'bookmarked': bool(row['bookmarked']), 'last_read': row['last_read'], 'observed': row['observed']}

    @app.get('/reading')
    def page(request: Request):
        try:
            session(request)
        except HTTPException:
            return RedirectResponse('/login?next=/reading', 303)
        return page_response(base / 'static/reading.html')

    @app.get('/api/reading')
    def overview(request: Request):
        user = session(request)
        _, papers = library_load()
        by_id = {p['id']: p for p in papers}
        with db() as c:
            states = {r['document']: r for r in c.execute('SELECT * FROM reading_states WHERE user_id=?', (user['user_id'],))}
            categories = [dict(r) for r in c.execute('SELECT id,name FROM workspace_categories WHERE workspace_id="research-room" ORDER BY name')]
            rows = c.execute('SELECT * FROM paper_annotations WHERE user_id=? ORDER BY updated DESC,id', (user['user_id'],)).fetchall()
        notes = []
        for row in rows:
            if row['document'] not in by_id:
                continue  # Keep stored notes, but never expose a removed/unpublished document.
            note = {k: row[k] for k in ('id', 'document', 'page', 'text', 'color', 'created', 'updated')}
            note['rect'] = json.loads(row['rect']) if row['rect'] else None
            note.update(json.loads(row['selection']) if row['selection'] else {'quote': '', 'rects': []})
            notes.append(note)
        counts = {}
        for note in notes:
            counts[note['document']] = counts.get(note['document'], 0) + 1
        for paper in papers:
            paper['reading'] = state_obj(states.get(paper['id']), paper['pages'])
            paper['note_count'] = counts.get(paper['id'], 0)
        return {'papers': papers, 'categories': categories, 'notes': notes}

    @app.get('/api/reading/{pid}')
    def position(pid: str, request: Request):
        user = session(request)
        _, paper = library_load(pid)
        with db() as c:
            row = c.execute('SELECT * FROM reading_states WHERE user_id=? AND document=?', (user['user_id'], pid)).fetchone()
        return {**state_obj(row, paper['pages']), 'server_time': time.time()}

    @app.put('/api/reading/{pid}')
    async def save(pid: str, request: Request):
        csrf(request, admin=False)
        user = session(request)
        _, paper = library_load(pid)
        body = await request.json()
        if not isinstance(body, dict) or not body or set(body) - {'page', 'scroll', 'zoom', 'bookmarked', 'observed'}:
            raise HTTPException(422, '阅读信息格式无效。')
        if 'page' in body and (type(body['page']) is not int or not 1 <= body['page'] <= paper['pages']):
            raise HTTPException(422, '阅读页码超出论文范围。')
        if 'scroll' in body and (type(body['scroll']) not in (int, float) or not math.isfinite(body['scroll']) or not 0 <= body['scroll'] <= 1):
            raise HTTPException(422, '阅读位置无效。')
        if 'zoom' in body and (not isinstance(body['zoom'], str) or body['zoom'] not in ZOOMS):
            raise HTTPException(422, '阅读缩放无效。')
        if 'bookmarked' in body and type(body['bookmarked']) is not bool:
            raise HTTPException(422, '收藏状态无效。')
        if ('scroll' in body or 'zoom' in body or 'observed' in body) and 'page' not in body:
            raise HTTPException(422, '保存阅读位置需要页码。')
        observed = body.get('observed', time.time())
        if type(observed) not in (int, float) or not math.isfinite(observed) or not 0 <= observed <= time.time() + 30:
            raise HTTPException(422, '阅读记录时间无效，请刷新阅读器。')
        with lock, db() as c:
            c.execute('BEGIN IMMEDIATE')
            row = c.execute('SELECT * FROM reading_states WHERE user_id=? AND document=?', (user['user_id'], pid)).fetchone()
            values = state_obj(row, paper['pages'])
            if 'page' in body and observed >= values['observed']:
                values.update(page=body['page'], furthest=max(values['furthest'], body['page']),
                              scroll=body.get('scroll', 0), zoom=body.get('zoom', values['zoom']), last_read=time.time(), observed=observed)
            if 'bookmarked' in body:
                values['bookmarked'] = body['bookmarked']
            c.execute('''INSERT INTO reading_states(user_id,document,page,furthest,scroll,zoom,bookmarked,last_read,observed)
                VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(user_id,document) DO UPDATE SET
                page=excluded.page,furthest=excluded.furthest,scroll=excluded.scroll,zoom=excluded.zoom,
                bookmarked=excluded.bookmarked,last_read=excluded.last_read,observed=excluded.observed''',
                      (user['user_id'], pid, values['page'], values['furthest'], values['scroll'], values['zoom'], int(values['bookmarked']), values['last_read'], values['observed']))
        return {**values, 'server_time': time.time()}
