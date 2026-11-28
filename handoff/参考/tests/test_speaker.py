import io

from pypdf import PdfWriter

from test_editor import editor, new, op
from test_visitors import anonymous, visitor


def phone_login(owner):
    mobile = anonymous(owner)
    response = mobile.post('/api/login', json={'username': 'owner', 'password': 'editor-test-long-passphrase'})
    response.raise_for_status()
    mobile.headers['X-CSRF-Token'] = response.json()['csrf']
    return mobile


def session_for(client, kind, target, slide=None):
    response = client.post('/api/speaker', json={'kind': kind, 'target': target, 'slide': slide})
    response.raise_for_status()
    return response.json()


def test_two_devices_follow_saved_revision_and_expire(editor, monkeypatch):
    from zhixu.presentations import speaker
    desktop = editor
    draft = new(desktop)
    slides = [{'op':'notes','slide':'slide-1','text':'Private speaker notes'},
              {'op':'insert_slide','slide':'slide-2','blocks':[]}]
    draft = op(desktop, draft, slides, 'two-slides').json()
    mobile = phone_login(desktop)
    other = visitor(desktop)
    assert mobile.get('/api/speaker/active').json() == {'sessions': []}
    live = session_for(desktop, 'draft', draft['draft_id'], 'slide-2')
    path = '/api/speaker/' + live['id']
    link = live['play_url']

    assert mobile.get('/api/speaker/active').json()['sessions'][0]['page'] == 1
    assert mobile.get(path+'/notes').json()['slides'][0]['notes'] == 'Private speaker notes'
    assert other.get('/api/speaker/active').json() == {'sessions': []}
    assert other.get(path+'/notes').status_code == 404
    assert mobile.put(path, json={'slide':'slide-1'}).status_code == 404
    assert desktop.put(path, json={'slide':'outside-version'}).status_code == 422
    assert desktop.put(path, json={'slide':'slide-1'}).status_code == 200
    assert mobile.get(path).json()['page'] == 0
    assert 'slides' not in mobile.get(path).json()
    assert anonymous(desktop).get(link.replace(link.split('/')[2], live['id'])).status_code == 404
    assert 'data-slide-id' in desktop.get(link).text
    assert desktop.get(link.replace('index.html','runtime/deck.js')).status_code == 200
    assert desktop.get(link.replace('index.html','zhixu-deck.json')).status_code == 404

    # Clock advances independently of the session's lifetime. The same desktop can rejoin.
    monkeypatch.setattr(speaker, 'LIVE_SECONDS', -1)
    assert not mobile.get(path).json()['live']
    assert mobile.get('/api/speaker/active').json() == {'sessions': []}
    monkeypatch.setattr(speaker, 'LIVE_SECONDS', 75)
    assert desktop.put(path, json={'slide':'slide-2'}).status_code == 200
    assert mobile.get(path).json()['live']

    edited = op(desktop, draft, [{'op':'notes','slide':'slide-1','text':'Unplayed revision'}], 'later').json()
    assert edited['revision'] != draft['revision']
    assert mobile.get(path+'/notes').json()['slides'][0]['notes'] == 'Private speaker notes'
    desktop.post('/api/logout').raise_for_status()
    assert mobile.get(path).status_code == 404
    assert mobile.get(link).status_code == 404


def test_pdf_html_selection_safe_mapping_and_removal(editor):
    desktop = editor
    draft = new(desktop)
    mobile = phone_login(desktop)
    live = session_for(desktop, 'draft', draft['draft_id'])
    sid = live['id']
    path = '/api/speaker/' + sid
    pdf = io.BytesIO()
    writer = PdfWriter()
    writer.add_blank_page(width=600,height=800)
    writer.add_blank_page(width=600,height=800)
    writer.write(pdf)

    pdf_source = desktop.post(path+'/sources', files={'file':('讲稿.pdf', pdf.getvalue())})
    pdf_source.raise_for_status()
    pid = pdf_source.json()['id']
    html_source = desktop.post(path+'/sources', files={'file':('讲稿.html', b'<section id="chapter-01">Script</section>')})
    html_source.raise_for_status()
    hid = html_source.json()['id']

    assert desktop.put(path+'/sources/'+pid, json={'slide-1':3}).status_code == 422
    assert desktop.put(path+'/sources/'+pid, json={'slide-1':2}).status_code == 200
    assert desktop.put(path+'/sources/'+hid, json={'slide-1':'missing'}).status_code == 422
    assert desktop.put(path+'/sources/'+hid, json={'slide-1':'chapter-01'}).status_code == 200
    assert mobile.put(path+'/sources/'+hid, json={}).status_code == 404
    response = mobile.get(path+'/notes')
    sources = response.json()['sources']
    assert {s['format']:s['map'] for s in sources} == {'pdf':{'slide-1':2}, 'html':{'slide-1':'chapter-01'}}
    assert response.json()['sources_revision'] == 4
    preview = mobile.get(path+'/files/'+hid)
    assert preview.status_code == 200 and "sandbox;" in preview.headers['content-security-policy']
    assert 'no-store' in preview.headers['cache-control']
    assert mobile.get(path+'/files/'+pid).content.startswith(b'%PDF-')
    assert visitor(desktop).get(path+'/files/'+pid).status_code == 404
    desktop.delete(path+'/sources/'+pid).raise_for_status()
    assert mobile.get(path+'/files/'+pid).status_code == 404
    desktop.post(path+'/end').raise_for_status()
    assert mobile.get(path+'/notes').status_code == 404


def test_published_companion_reader_and_bundle_attachment(editor):
    desktop = editor
    draft = new(desktop)
    root = desktop.app.state.data/'drafts'/draft['draft_id']
    (root/'中文讲稿.html').write_text('<h1 id="intro">讲稿附件</h1>')
    desktop.put('/api/drafts/'+draft['draft_id'], json={**draft['meta'], 'notes':'中文讲稿.html',
                'editor_revision':draft['revision']}).raise_for_status()
    started = session_for(desktop, 'draft', draft['draft_id'])
    path = '/api/speaker/' + started['id']
    source = desktop.post(path+'/sources', files={'file':('私人讲稿.html', b'<h2 id="private">Private</h2>')}).json()
    desktop.put(path+'/sources/'+source['id'], json={'slide-1':'private'}).raise_for_status()
    published = desktop.post('/api/drafts/'+draft['draft_id']+'/publish').json()
    assert desktop.get(path).status_code == 404
    owner_play = session_for(desktop, 'published', published['material_id'])
    own = desktop.get('/api/speaker/'+owner_play['id']+'/notes').json()['sources']
    assert next(item for item in own if item['id']==source['id'])['map'] == {'slide-1':'private'}
    reader = visitor(desktop)
    live = session_for(reader, 'published', published['material_id'])
    notes = reader.get('/api/speaker/'+live['id']+'/notes').json()
    assert [s['name'] for s in notes['sources']] == ['中文讲稿.html']
    assert '讲稿附件' in reader.get(notes['sources'][0]['url']).text
    assert reader.post('/api/speaker', json={'kind':'draft','target':draft['draft_id']}).status_code == 403


def test_imported_html_pages_and_exact_chapter_matches(editor):
    import zipfile

    desktop = editor
    mobile = phone_login(desktop)
    draft = desktop.post('/api/drafts', json={}).json()
    path = '/api/drafts/' + draft['id']
    archive = io.BytesIO()
    pdf = io.BytesIO()
    writer = PdfWriter()
    writer.add_blank_page(width=600, height=800)
    writer.write(pdf)
    with zipfile.ZipFile(archive, 'w') as bundle:
        bundle.writestr('中文逐页讲稿.pdf', pdf.getvalue())
        bundle.writestr('original-paper.pdf', pdf.getvalue())
        bundle.writestr('deck/index.html', '<main id="stage"></main><script src="deck.js"></script>')
        bundle.writestr('deck/deck.js', 'document.title = "Playback";')
        bundle.writestr('讲稿.html', '<h1 id="first">第一节</h1><h2 id="second">第二节</h2>')
    desktop.post(path+'/upload', files={'file':('imported.zip', archive.getvalue())}).raise_for_status()
    desktop.put(path, json={'title':'外部稿件','topic':'测试','entry':'deck/index.html','notes':'讲稿.html'}).raise_for_status()
    mid = desktop.post(path+'/publish').json()['material_id']
    started = session_for(desktop, 'published', mid)
    live = '/api/speaker/' + started['id']
    url = started['play_url']
    assert started['legacy'] and started['total'] == 0
    assert mobile.get('/api/speaker/active').json()['sessions'] == []
    frame = desktop.get(url)
    assert 'zhixu-companion-bridge.js' in frame.text
    assert 'sandbox allow-scripts' in frame.headers['content-security-policy']
    assert 'allow-same-origin' not in frame.headers['content-security-policy']
    assert desktop.get(url.replace('index.html','deck.js')).text == 'document.title = "Playback";'
    assert 'zhixu-companion-bridge.js' not in desktop.get('/materials/'+mid+'/deck/index.html').text

    pages = {'slides':[{'id':'first','title':'第一页','notes':''},
                       {'id':'second','title':'第二页','notes':''}], 'page':0}
    assert mobile.post(live+'/pages', json=pages).status_code == 404
    desktop.post(live+'/pages', json=pages).raise_for_status()
    available = desktop.get(live+'/sources').json()['available']
    assert '中文逐页讲稿.pdf' in available
    assert 'original-paper.pdf' not in available
    assert mobile.get('/api/speaker/active').json()['sessions'][0]['total'] == 2
    data = mobile.get(live+'/notes').json()
    source = data['sources'][0]
    assert source['id'] == data['default_source']
    assert source['map'] == {'first':'first','second':'second'}
    desktop.put(live+'/sources/'+source['id'], json={}).raise_for_status()
    assert mobile.get(live+'/notes').json()['sources'][0]['map'] == {}
    desktop.put(live, json={'slide':'second'}).raise_for_status()
    assert mobile.get(live).json()['page'] == 1


def test_uploaded_word_markdown_and_text_render_as_safe_documents(editor):
    import zipfile

    draft = new(editor)
    live = '/api/speaker/' + session_for(editor,'draft',draft['draft_id'])['id']
    word = io.BytesIO()
    with zipfile.ZipFile(word,'w') as bundle:
        bundle.writestr('word/document.xml', '''<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
          <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>方法</w:t></w:r></w:p>
          <w:p><w:r><w:t>Word 讲稿正文</w:t></w:r></w:p></w:body></w:document>''')
    assert editor.post(live+'/sources', files={'file':('bad.docx', b'not a Word file')}).status_code == 422
    formats = [('方法.docx',word.getvalue(),'docx'),('研究.md',b'# Methods\n<script>word</script>','markdown'),
               ('notes.txt',b'This is the script.','text')]
    for name, content, fmt in formats:
        result = editor.post(live+'/sources',files={'file':(name,content)})
        result.raise_for_status()
        source = result.json()['id']
        reply = editor.get(live+'/files/'+source)
        assert reply.status_code == 200 and 'sandbox;' in reply.headers['content-security-policy']
        assert '<script>' not in reply.text
        if fmt == 'text':
            assert 'This is the script.' in reply.text
        else:
            assert 'id="section-1"' in reply.text
            editor.put(live+'/sources/'+source,json={'slide-1':'section-1'}).raise_for_status()
    assert [item['format'] for item in editor.get(live+'/notes').json()['sources']] == ['docx','markdown','text']
