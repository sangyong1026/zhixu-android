import {request, remember} from './speaker-common.js';
import {PdfPreview} from './pdf-preview.js';

const get = id => document.getElementById(id);
const sid = location.pathname.split('/').at(-1);
const endpoint = '/api/speaker/' + encodeURIComponent(sid);
const pdf = new PdfPreview();
const choices = get('speaker-choices');
const dismissedMappingNotices = new Set();
const html = get('speaker-html');
const viewport = get('speaker-viewport');
const details = get('speaker-details');
const detailsToggle = get('speaker-details-toggle');
let payload, status, source, localPage = 0, documentPage = 1, following = true, readingFile = false;
let font = Number(remember('speaker-font')) || 18;
let zoom = 1;
let lastView = '', displayedPage = '', timer, inFlight = false, ended = false, online = true;
let lastScrollTop = 0, scrollDistance = 0;
const selected = () => payload.sources.find(item => item.id === source);
const formatNames = {pdf:'PDF',html:'HTML',docx:'Word',markdown:'MD',text:'TXT'};
const mapped = item => !item || Object.keys(item.map).length > 0;
const mappedPage = (item, index) => {
  if (!item) return undefined;
  const id = payload.slides[index].id;
  return Object.hasOwn(item.map, id) ? item.map[id] : undefined;
};
const independent = item => Boolean(item && (readingFile || mappedPage(item, localPage) === undefined));

function resetScroll() {
  viewport.scrollTo(0,0);
  lastScrollTop = 0;
  scrollDistance = 0;
}

function setDetailsOpen(open) {
  details.hidden = !open;
  detailsToggle.setAttribute('aria-expanded', String(open));
  detailsToggle.setAttribute('aria-label', open ? '收起阅读选项' : '展开阅读选项');
  lastScrollTop = viewport.scrollTop;
  scrollDistance = 0;
}

detailsToggle.onclick = () => setDetailsOpen(details.hidden);
viewport.addEventListener('scroll', () => {
  const top = Math.max(0, viewport.scrollTop);
  const delta = top-lastScrollTop;
  lastScrollTop = top;
  if (!delta) return;
  scrollDistance = Math.sign(delta)===Math.sign(scrollDistance) ? scrollDistance+delta : delta;
  if (details.hidden && (top<=6 || scrollDistance<=-24)) {
    setDetailsOpen(true);
  } else if (!details.hidden && scrollDistance>=44 && !details.querySelector(':focus-visible')) {
    setDetailsOpen(false);
  }
}, {passive:true});

function notice(text, dismissible = false) {
  const label = get('speaker-notice-text');
  if (label.textContent !== text) label.textContent = text;
  get('speaker-dismiss-notice').hidden = !dismissible;
  get('speaker-notice').hidden = !text;
}
function resetRenderer() {
  lastView = '';
  pdf.dispose();
  html.removeAttribute('src');
}
function syncLabel(independentReading) {
  const badge = get('speaker-sync');
  const paused = !online || !status.live;
  const label = ended ? '演示已结束' : paused ? '同步已暂停'
    : independentReading ? '独立阅读' : following ? '跟随电脑' : '自由浏览';
  if (badge.textContent!==label) badge.textContent = label;
  badge.dataset.mode = ended || (!paused && independentReading) ? 'quiet'
    : paused || !following ? 'paused' : 'live';
}
async function drawPdf(item, page) {
  const container = get('speaker-pdf');
  const canvas = container.querySelector('canvas');
  const status = get('speaker-pdf-state');
  const {paddingLeft, paddingRight} = getComputedStyle(viewport);
  const availableWidth = viewport.clientWidth-parseFloat(paddingLeft)-parseFloat(paddingRight)-2;
  const width = Math.max(64, availableWidth)*zoom;
  const key = [item.id, page, width].join(':');
  if (lastView === key) return;
  lastView = key;
  canvas.hidden = true;
  status.textContent = '正在读取 PDF…';
  try {
    if (await pdf.draw(canvas, {id:item.id, file_url:item.url}, page, width) && lastView===key) {
      canvas.hidden = false;
      status.textContent = '';
    }
  } catch {
    if (lastView===key) status.textContent = 'PDF 暂时无法读取，请重新选择讲稿。';
  }
}

function render({resetOnPageChange=false}={}) {
  if (!payload) return;
  const item = selected();
  const slide = payload.slides[localPage];
  const next = payload.slides[localPage+1];
  const hasMapping = mapped(item);
  const destination = mappedPage(item, localPage);
  const independentReading = independent(item);
  const showPdf = item?.format==='pdf';
  const showHtml = Boolean(item && !showPdf);
  const independentPdf = showPdf && independentReading;
  const independentHtml = showHtml && independentReading;

  let pageKey = 'slide:' + slide.id;
  const copy = get('speaker-copy');
  const toggle = get('speaker-document-mode');
  syncLabel(independentReading);
  const title = get('speaker-title');
  title.textContent = title.title = payload.title;
  get('speaker-picker').disabled = ended;
  const name = get('speaker-source-name');
  name.textContent = name.title = item?.name || '稿件内置讲稿';
  const type = get('speaker-source-type');
  type.textContent = formatNames[item?.format] || '内置';
  type.dataset.format = item?.format || '';
  get('speaker-controls').hidden = independentHtml;
  detailsToggle.hidden = false;
  toggle.hidden = !item || !hasMapping || ended;
  toggle.textContent = readingFile ? '恢复按页跟随' : '独立阅读';
  toggle.classList.toggle('speaker-resume', readingFile);
  if (ended) notice('保留已读取的内容，可返回网站。');
  else if (!online || !status.live) notice('电脑连接中断，显示最后同步的内容。');
  else if (item && !hasMapping) {
    if (dismissedMappingNotices.has(item.id)) notice('');
    else notice('未关联页码', true);
  }
  else if (item && destination === undefined && !readingFile) notice('本页未关联，已保留讲稿供你阅读。');
  else notice('');

  copy.hidden = Boolean(item);
  get('speaker-pdf').hidden = !showPdf;
  html.hidden = !showHtml;
  if (showPdf) {
    if (!independentReading) documentPage = destination;
    pageKey = 'pdf:' + item.id + ':' + documentPage;
    drawPdf(item, documentPage);
  }
  if (showHtml) {
    const fragment = !independentReading ? '#' + encodeURIComponent(destination) : '';
    // Keep the same document and scroll position while looking at an unmapped slide.
    const current = html.getAttribute('src');
    const sameDocument = current?.split('#', 1)[0] === item.url;
    if (!sameDocument || (fragment && current !== item.url + fragment)) {
      html.setAttribute('src', item.url + fragment);
    }
    pageKey = 'document:' + html.getAttribute('src');
  }

  get('speaker-slide-title').textContent = slide.title || '第 ' + (localPage+1) + ' 页';
  get('speaker-note').textContent = slide.notes || '这一页暂无讲稿。';
  get('speaker-next').hidden = !next || Boolean(item);
  get('speaker-next').querySelector('span').textContent = next?.title || '';
  copy.style.setProperty('--sp-size', font + 'px');

  const page = independentPdf ? documentPage-1 : localPage;
  const total = independentPdf ? item.pages : payload.slides.length;
  get('speaker-prev').disabled = page<=0;
  get('speaker-next-page').disabled = page>=total-1;
  get('speaker-prev').setAttribute('aria-label', independentPdf ? 'PDF 上一页' : '上一页演示');
  get('speaker-next-page').setAttribute('aria-label', independentPdf ? 'PDF 下一页' : '下一页演示');
  get('speaker-prev').hidden = independentHtml;
  get('speaker-next-page').hidden = independentHtml;
  const pdfCount = 'PDF 第 ' + documentPage + ' / ' + (item?.pages || 0) + ' 页';
  get('speaker-page').textContent = independentPdf ? pdfCount : '演示 ' + (page+1) + ' / ' + total;
  get('speaker-pdf-page').hidden = !showPdf || independentPdf;
  get('speaker-pdf-page').textContent = showPdf ? pdfCount : '';
  get('speaker-follow').hidden = !hasMapping || following || readingFile || !status.live || !online || ended;
  get('speaker-follow').textContent = '回到电脑第 ' + (status.page+1) + ' 页';
  get('speaker-scale').hidden = showHtml;
  get('speaker-smaller').setAttribute('aria-label', showPdf ? '缩小 PDF' : '缩小讲稿字号');
  get('speaker-larger').setAttribute('aria-label', showPdf ? '放大 PDF' : '放大讲稿字号');
  // A slide change may still show the same physical PDF page and need no scroll reset.
  if (resetOnPageChange && displayedPage && displayedPage!==pageKey) resetScroll();
  displayedPage = pageKey;
}

function pick(id) {
  const item = payload.sources.find(entry => entry.id===id);
  source = item?.id || '';
  remember('speaker-source:' + payload.key, source);
  documentPage = 1;
  readingFile = !!item && remember('speaker-reading-mode:' + payload.key + ':' + source) === true;
  following = !readingFile && mapped(item);
  localPage = status.page;
  resetRenderer();
  render();
  choices.close();
  resetScroll();
}

function openPicker() {
  const options = document.createDocumentFragment();
  for (const item of [{id:'', name:'稿件内置讲稿'}, ...payload.sources]) {
    const option = document.createElement('button');
    option.type = 'button';
    option.className = 'speaker-choice';
    option.setAttribute('aria-current', String(item.id===source));
    const type = document.createElement('span');
    type.className = 'speaker-file-type';
    type.textContent = formatNames[item.format] || '内置';
    type.dataset.format = item.format || '';
    type.setAttribute('aria-hidden','true');
    const description = document.createElement('span');
    const name = document.createElement('strong');
    const detail = document.createElement('small');
    name.textContent = item.name;
    name.title = item.name;
    detail.textContent = [item.format==='pdf' ? item.pages+' 页' : '',
      mapped(item.id ? item : null) ? '可跟随电脑' : '独立阅读'].filter(Boolean).join(' · ');
    description.append(name,detail);
    option.append(type,description);
    option.onclick = () => pick(item.id);
    options.append(option);
  }
  get('speaker-options').replaceChildren(options);
  if (!choices.open) choices.showModal();
}

function move(delta) {
  const item = selected();
  if (item?.format==='pdf' && independent(item)) {
    documentPage = Math.max(1, Math.min(item.pages, documentPage+delta));
  } else {
    following = false;
    localPage = Math.max(0, Math.min(payload.slides.length-1, localPage+delta));
  }
  render({resetOnPageChange:true});
}

function resize(direction) {
  if (selected()?.format==='pdf') zoom = Math.max(1, Math.min(2, zoom+direction*.2));
  else {
    font = Math.max(15, Math.min(28, font+direction));
    remember('speaker-font',font);
  }
  render();
}

function endView(message) {
  ended = true;
  clearTimeout(timer);
  if (payload) render();
  else {
    get('speaker-sync').textContent = '演示不可用';
    notice(message);
  }
}

async function refreshNotes() {
  const next = await request(endpoint + '/notes');
  const initial = !payload;
  payload = next;
  if (initial) source = remember('speaker-source:' + next.key) ?? next.default_source ?? '';
  if (source && !selected()) {
    source = '';
    readingFile = false;
    following = true;
    resetRenderer();
  }
  if (initial) {
    const item = selected();
    readingFile = !!item && remember('speaker-reading-mode:' + next.key + ':' + source) === true;
    following = !readingFile && mapped(item);
  }
  if (following || initial) localPage = next.page;
  status = next;
}

async function tick() {
  if (inFlight || ended || document.hidden) return;
  clearTimeout(timer);
  inFlight = true;
  try {
    if (!payload) await refreshNotes();
    else {
      const live = await request(endpoint);
      if (live.sources_revision!==payload.sources_revision) await refreshNotes();
      else status = live;
      if (following && status.live) localPage = status.page;
    }
    online = true;
    render({resetOnPageChange:true});
  } catch (error) {
    if ([401,403,409,404,410].includes(error.status)) {
      // Clear private content when login or role changes. A normal end keeps it on screen.
      if ([401,403].includes(error.status)) {
        payload = null;
        resetRenderer();
        get('speaker-copy').hidden = true;
        get('speaker-pdf').hidden = true;
        html.hidden = true;
        get('speaker-controls').hidden = true;
        get('speaker-picker').disabled = true;
        const title = get('speaker-title');
        title.textContent = title.title = '';
        const name = get('speaker-source-name');
        name.textContent = name.title = '稿件内置讲稿';
        get('speaker-source-type').textContent = '内置';
        delete get('speaker-source-type').dataset.format;
        for (const id of ['speaker-scale','speaker-document-mode','speaker-follow']) get(id).hidden = true;
        setDetailsOpen(true);
        detailsToggle.hidden = true;
        if (choices.open) choices.close();
      }
      endView(error.message);
    } else {
      online = false;
      if (payload) render();
      else notice('暂时无法连接，正在重试…');
    }
  } finally {
    inFlight = false;
    if (!ended && !document.hidden) timer = setTimeout(tick, 2200);
  }
}

get('speaker-picker').onclick = openPicker;
get('speaker-dismiss-notice').onclick = () => {
  dismissedMappingNotices.add(source);
  notice('');
  get('speaker-picker').focus({preventScroll:true});
};
get('speaker-prev').onclick = () => move(-1);
get('speaker-next-page').onclick = () => move(1);
get('speaker-document-mode').onclick = () => {
  readingFile = !readingFile;
  remember('speaker-reading-mode:' + payload.key + ':' + source, readingFile);
  following = !readingFile;
  if (following) localPage = status.page;
  render({resetOnPageChange:true});
};
get('speaker-follow').onclick = () => {
  following = true;
  localPage = status.page;
  render({resetOnPageChange:true});
};
get('speaker-smaller').onclick = () => resize(-1);
get('speaker-larger').onclick = () => resize(1);
choices.addEventListener('click', event => {
  if (event.target !== choices) return;
  const {left, right, top, bottom} = choices.getBoundingClientRect();
  if (event.clientX<left || event.clientX>right || event.clientY<top || event.clientY>bottom) choices.close();
});
document.addEventListener('visibilitychange', () => { if (!document.hidden) tick(); });
addEventListener('online', tick);
addEventListener('offline', () => { online=false;if(payload)render(); });
addEventListener('resize', () => { if(payload && selected()?.format==='pdf') render(); });
tick();
