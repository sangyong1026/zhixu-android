import {test} from 'node:test';
import assert from 'node:assert/strict';
import {matchSpeakerPages,pdfMatchEntries} from '../static/speaker-matching.js';

test('speaker matches numbered headings and exact titles while keeping uncertainty reviewable', () => {
  const slides = [
    {id:'intro',title:'Graph Completion Basics'},
    {id:'settings',title:'Experimental settings'},
    {id:'results',title:'Results on missing modalities'},
    {id:'repeat-a',title:'Overview'},
    {id:'repeat-b',title:'Overview'},
  ];
  const pages = [
    {value:1, titles:['Cover']},
    {value:2, number:1, titles:['Graph Completion Basics']},
    {value:3, titles:['Experimental settings']},
    {value:4, titles:['Results on missing modalities by task']},
    {value:5, titles:['Overview']},
  ];
  const first = matchSpeakerPages(slides,pages,'pdf');
  assert.deepEqual([...first.exact],[
    ['intro',{value:2,reason:'讲稿编号'}],
    ['settings',{value:3,reason:'标题一致'}],
  ]);
  assert.deepEqual([...first.suggestions],[['results',[4]]]);
});

test('conflicting numbering and title stay pending and matching HTML IDs take precedence', () => {
  const slides = [{id:'intro',title:'Overview'}, {id:'conclusion',title:'Conclusion'}];
  const pdf = matchSpeakerPages(slides,[
    {value:2,number:2,titles:['Overview']},
    {value:3,number:1,titles:['Other page']},
  ],'pdf');
  assert.deepEqual([...pdf.exact],[['conclusion',{value:2,reason:'讲稿编号'}]]);
  assert.deepEqual(pdf.suggestions.get('intro'),[3,2]);
  const html = matchSpeakerPages(slides,[
    {value:'intro',titles:['Another heading']}, {value:'ending',titles:['Conclusion']},
  ],'html');
  assert.deepEqual(html.exact.get('intro'),{value:'intro',reason:'章节 ID'});
  assert.deepEqual(html.exact.get('conclusion'),{value:'ending',reason:'标题一致'});
});

test('printed notes can map several numbered sections on one PDF page', () => {
  const slides = [
    {id:'intro',title:'Paper information'},
    {id:'method',title:'Experimental approach'},
    {id:'results',title:'Evaluation summary'},
    {id:'closing',title:'Closing remarks'},
  ];
  const pages = [
    ['逐页中文讲稿','01 · Paper A','论文信息','The paper title',
      ...Array(15).fill('Body text · PDF p.1'), '02 · Paper A','任务','Experimental approach',
      '03 · Paper B','结果','Evaluation summary'],
    ['04 · 三篇比较','总结','Closing remarks'],
  ];
  const result = matchSpeakerPages(slides, pdfMatchEntries(pages, slides.length), 'pdf');
  assert.deepEqual([...result.exact].map(([id,{value}])=>[id,value]),[
    ['intro',1], ['method',1], ['results',1], ['closing',2],
  ]);
  assert.equal(result.suggestions.size,0);
});

test('ordinary PDFs and inconsistent note numbering keep the existing matching rules', () => {
  const numbered = ['01 · Paper A','02 · Paper B'];
  const ordinary = pdfMatchEntries([['Research report', ...numbered]], 2);
  const repeated = pdfMatchEntries([['逐页中文讲稿', '01 · Paper A'], ['01 · Paper B']], 2);
  const outOfOrder = pdfMatchEntries([['逐页中文讲稿', ...numbered.slice().reverse()]], 2);
  const contents = pdfMatchEntries([['逐页中文讲稿', '目录', ...numbered]], 2);
  const wrongTotal = pdfMatchEntries([['逐页中文讲稿', '幻灯片 01 / 03 · A', '幻灯片 02 / 03 · B']], 2);
  for (const entries of [ordinary, repeated, outOfOrder, contents, wrongTotal]) {
    assert.ok(entries.every(entry=>entry.number===undefined));
  }
  const single = pdfMatchEntries([['中文逐页讲稿 01 / 02'], ['中文逐页讲稿 02 / 02']], 2);
  assert.deepEqual(single.map(entry=>entry.number),[1,2]);
});

test('explicit slide counters take precedence over a separately numbered reference index', () => {
  const entries = pdfMatchEntries([
    ['中文汇报讲稿','幻灯片 01 / 02 · Paper A','论文标题','幻灯片 02 / 02 · Paper A','结果'],
    ['文献参考索引','01 · 原论文第 3 页','02 · 原论文第 5 页'],
  ], 2);
  assert.deepEqual(entries.map(({number,value})=>[number,value]),[[1,1],[2,1]]);
});
