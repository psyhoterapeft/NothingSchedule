'use strict';
const C=ScheduleCore,$=id=>document.getElementById(id);
const read=(k,f=null)=>{try{return JSON.parse(localStorage.getItem('ns:'+k))??f}catch{return f}};
const save=(k,v)=>{try{localStorage.setItem('ns:'+k,JSON.stringify(v))}catch{}};
let groups=read('groups',[]),primary=read('primary',''),browse='',primarySub=read('sub',''),browseSub='',sub=primarySub,theme=read('theme','nothing'),mode='today',offset=0,rows=[],generation=0,available=new Set();
const status=t=>$('status').textContent=t;
const groupId=()=>browse||primary;
const option=(text,val)=>{const o=document.createElement('option');o.textContent=text;o.value=val;return o};
function selectors(){
 $('primary').replaceChildren(option('Выберите группу',''),...groups.map(g=>option(g.name,g.id)));
 $('browse').replaceChildren(option('Моя группа',''),...groups.map(g=>option(g.name,g.id)));
 $('primary').value=primary;$('browse').value=browse;$('sub').value=sub;
}
function target(){return C.add(C.date(),offset+(mode==='tomorrow'?1:0))}
async function request(url){const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),10000);try{const r=await fetch(url,{signal:controller.signal,cache:'no-store'});if(!r.ok)throw Error('HTTP '+r.status);return {body:await r.json(),stale:['1','true'].includes((r.headers.get('X-Schedule-Stale')||'').toLowerCase()),fetched:r.headers.get('X-Schedule-Fetched-At')||new Date().toISOString()}}finally{clearTimeout(timeout)}}
async function loadGroups(){try{const {body}=await request(C.API+'groups');if(!Array.isArray(body.groups)||!body.groups.length)throw Error('Группы');groups=body.groups.filter(g=>g.id&&g.name).map(g=>({...g,id:String(g.id)}));save('groups',groups)}catch{if(!groups.length)status('Нет связи с API. Проверьте интернет и нажмите ↻.')}selectors()}
function key(id,week,sg){return 'week:'+id+':'+sg+':'+week}
async function load(){
 const token=++generation,id=groupId(),sg=sub;
 if(!id){rows=[];available=new Set();status(groups.length?'Выберите свою группу':'Нет списка групп');render();return}
 const current=C.monday(C.date()),selected=C.monday(target()),weeks=[...new Set([current,C.add(current,7),selected])];
 function cached(){const all=[];available=new Set();for(const w of weeks){const entry=read(key(id,w,sg));if(entry){try{all.push(...C.normalize(entry.body,w));available.add(w)}catch{}}}rows=all.sort((a,b)=>a.date.localeCompare(b.date)||(C.minutes(a.start)<0?9999:C.minutes(a.start))-(C.minutes(b.start)<0?9999:C.minutes(b.start)))}
 cached();render();status('Обновление…');
 const results=await Promise.all(weeks.map(async w=>{try{const r=await request(C.weekURL(id,w,sg));C.normalize(r.body,w);const previous=read(key(id,w,sg));if(!previous||Date.parse(r.fetched)>=Date.parse(previous.fetched)||!r.stale)save(key(id,w,sg),r);return r.stale?'stale':'ok'}catch{return 'error'}}));
 if(token!==generation)return;cached();render();status(results.every(r=>r==='ok')?'Расписание обновлено · МСК':available.size?'Часть данных из кэша · возможны изменения':'Нет данных · проверьте соединение');
}
function element(tag,cls,value){const e=document.createElement(tag);if(cls)e.className=cls;if(value!==undefined)e.textContent=value;return e}
function paintText(node,value){
 if(theme!=='aleksey'){node.textContent=value;return node}
 let index=0;
 const letters=Array.from(value,letter=>{
  if(!letter.trim())return document.createTextNode(letter);
  const look=index++%C.alekseyColors.length, glyph=element('span','aleksey-glyph glyph-'+look,letter);
  glyph.style.color=C.alekseyColors[look];
  return glyph;
 });
 node.replaceChildren(...letters);
 return node;
}
function lessonTitle(tag,lesson){
 const button=element('button','subject-full');
 button.type='button';
 button.setAttribute('aria-label','Открыть пару: '+lesson.subject);
 button.onclick=()=>openLesson(lesson);
 const heading=element(tag,'');
 heading.append(paintText(button,C.subjectName(lesson.subject)));
 return heading;
}
function openLesson(lesson){
 const parts=C.pairParts(lesson);
 const range=(lesson.start||'—')+'–'+(lesson.end||'—');
 const dialog=$('lesson-dialog');
 if(typeof dialog.showModal!=='function'){
  alert([lesson.subject,range,...parts.map(({label,range})=>label+' · '+range)].join('\n'));
  return;
 }
 paintText($('lesson-title'),lesson.subject);
 paintText($('lesson-time'),range);
 const list=$('lesson-parts');
 list.hidden=!parts.length;
 list.replaceChildren(...parts.map(({label,range})=>paintText(element('li',''),label+' · '+range)));
 if(!dialog.open)dialog.showModal();
}
function human(day){return new Intl.DateTimeFormat('ru-RU',{weekday:'long',day:'numeric',month:'long',timeZone:'UTC'}).format(new Date(day+'T12:00:00Z'))}
function render(){
 const day=target(),start=mode==='week'?C.monday(day):day,end=mode==='week'?C.add(start,6):day,now=new Date(),state=C.state(rows,now);
 $('date').textContent=mode==='week'?human(start)+' — '+human(end):human(day);
 const hero=$('hero');hero.replaceChildren();hero.hidden=!state.primary;
 hero.classList.toggle('lesson-open',Boolean(state.primary));
 if(state.primary){const p=state.primary;hero.append(element('small','',state.active.length?'ИДЁТ ПАРА':'СЛЕДУЮЩАЯ ПАРА'),lessonTitle('h2',p),element('div','',human(p.date)+' · '+p.start+'–'+p.end+(p.room?' · каб. '+p.room:'')),element('div','timer',countdown(state,now)))}
 const list=$('lessons');list.replaceChildren();let last='';
 for(const r of rows.filter(r=>r.date>=start&&r.date<=end)){
 if(mode==='week'&&r.date!==last){list.append(element('h2','dayheading',human(r.date)));last=r.date}
 const item=element('article','lesson lesson-open'+(state.active.includes(r)?' active':C.timed(r)&&C.instant(r.date,r.end)<=+now?' past':''));
 const time=element('div','time');time.append(element('div','',r.start||'—'),element('div','',r.end||'—'));
 const info=element('div');info.append(lessonTitle('h3',r),element('p','',[r.room?'Каб. '+r.room:'',r.teacher,r.subgroup?'Подгр. '+r.subgroup:''].filter(Boolean).join(' · ')));if(r.type)info.append(element('p','',r.type));item.append(time,info);list.append(item)
 }
 if(!list.children.length)list.append(element('div','empty',!groupId()?'Выберите группу':available.has(C.monday(day))?'Нет занятий':'Нет сохранённых данных на эту дату'));
}
function countdown(s,n){const total=Math.max(0,Math.ceil((s.target-+n)/60000));return (s.active.length?'До конца ':'До начала ')+(total>=60?Math.floor(total/60)+' ч ':'')+total%60+' мин'}
$('primary').onchange=()=>{primary=$('primary').value;browse='';sub=primarySub;save('primary',primary);selectors();load()};
$('browse').onchange=()=>{browse=$('browse').value;sub=browse?browseSub:primarySub;$('sub').value=sub;load()};
$('sub').onchange=()=>{sub=$('sub').value;if(browse)browseSub=sub;else{primarySub=sub;save('sub',sub)}load()};
$('theme').value=theme;document.documentElement.dataset.theme=theme;$('theme').onchange=()=>{theme=$('theme').value;save('theme',theme);document.documentElement.dataset.theme=theme;render()};
$('refresh').onclick=async()=>{if(!groups.length)await loadGroups();await load()};
for(const b of document.querySelectorAll('[data-mode]'))b.onclick=()=>{mode=b.dataset.mode;offset=0;document.querySelectorAll('[data-mode]').forEach(x=>x.classList.toggle('selected',x===b));load()};
$('prev').onclick=()=>{offset-=mode==='week'?7:1;load()};$('next').onclick=()=>{offset+=mode==='week'?7:1;load()};
$('copywidget').onclick=async()=>{try{const r=await fetch('./widgets/NothingSchedule.js');if(!r.ok)throw Error();await navigator.clipboard.writeText(await r.text());$('copywidget').textContent='Скопировано'}catch{$('copywidget').textContent='Скачайте JS по ссылке'}};
selectors();loadGroups().then(load);setInterval(render,15000);setInterval(()=>{if(!document.hidden)load()},300000);document.addEventListener('visibilitychange',()=>{if(!document.hidden)load()});if('serviceWorker'in navigator)navigator.serviceWorker.register('./sw.js').catch(()=>{});
