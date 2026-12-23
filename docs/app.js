'use strict';
const C=ScheduleCore,$=id=>document.getElementById(id);
const read=(k,f=null)=>{try{return JSON.parse(localStorage.getItem('ns:'+k))??f}catch{return f}};
const save=(k,v)=>{try{localStorage.setItem('ns:'+k,JSON.stringify(v))}catch{}};
let groups=read('groups',[]),primary=read('primary',''),browse='',primarySub=read('sub',''),browseSub='',sub=primarySub,theme=read('theme','nothing'),mode='today',offset=0,rows=[],generation=0,available=new Set();
const status=t=>$('status').textContent=t;
let role=read('role4',''),staff=read('teacher4',null),temporary=null,preview=false;
let staffList=read('staff-list',[]),partialWeeks=new Set(),staffRequest=0;
const groupId=()=>temporary?.id||browse||(role==='teacher'?staff?.id:primary);
const useTeacher=()=>C.isTeacher(groupId());
function profileUI(){
 const active=role==='teacher';
 const who=temporary?.name||groups.find(g=>g.id===groupId())?.name||(active?staff?.name:null);
 $('settings-label').textContent=(who||'Моё расписание')+(!useTeacher()&&sub?' · подгр. '+sub:'')+'  ·  Настройки';
 $('old-group').textContent=groups.find(g=>g.id===primary)?.name||'Группа и подгруппа';
 $('profile').textContent=(active?staff?.name||'Преподаватель':'Ученик')+' · Сменить роль';
 $('primary').parentElement.hidden=active;
 $('sub').parentElement.hidden=useTeacher();
 $('peek').hidden=!!temporary;
 $('return-profile').hidden=!temporary&&!browse;
 $('browse').options[0].textContent=active?'Моё расписание':'Моя группа';
 $('browse').parentElement.hidden=!!temporary;
}
function resetView(){
 offset=0;mode='today';
 document.querySelectorAll('[data-mode]').forEach(b=>b.classList.toggle('selected',b.dataset.mode===mode));
 selectors();load();
}
function chooseRole(value,person){
 if(!preview){
  if(value==='student'&&!primary){
   $('role-title').textContent='Выберите группу';
   $('role-hint').textContent='Подгруппу можно выбрать в расписании.';
   $('role-buttons').hidden=true;$('new-group').hidden=false;
   presets();
   return;
  }
  role=value;
  if(person){staff=person;save('teacher4',staff)}
  save('role4',role);
 }
 temporary=preview?person:null;browse='';sub=primarySub;
 $('roles').close();$('settings').open=false;resetView();
 if(role==='student'&&!primary&&!temporary)$('primary').focus();
}
function presets(){
 $('groups-start').replaceChildren(...groups.map(g=>option(g.name,g.id)));
 $('group-start-ok').disabled=!groups.length;
 $('group-start-refresh').hidden=!!groups.length;
}
$('group-start-ok').onclick=()=>{
 primary=$('groups-start').value;
 if(!primary)return;
 save('primary',primary);chooseRole('student');
};
$('group-start-back').onclick=showRoles;
$('group-start-refresh').onclick=()=>loadGroups();
function showRoles(){
 $('new-group').hidden=true;
 preview=false;
 $('role-title').textContent='Кто вы?';
 $('role-buttons').hidden=false;$('search-panel').hidden=true;
 $('role-hint').textContent=primary?'Ваша группа и настройки сохранятся.':'Роль можно изменить позже.';
 $('cancel-role').hidden=!role;
 if(!$('roles').open)$('roles').showModal();
}
function filterStaff(){
 const q=C.teacherKey($('staff-query').value);
 const opts=staffList.filter(t=>C.teacherKey(t.name).includes(q)).map(t=>{
  const b=element('button','',t.name);b.onclick=()=>chooseRole('teacher',t);return b;
 });
 $('staff-results').replaceChildren(...(opts.length?opts:[element('p','','Совпадений нет')]));
}
async function searchStaff(view,query=''){
 preview=view;
 const token=++staffRequest;
 $('new-group').hidden=true;
 $('role-title').textContent='Преподаватель';
 $('role-hint').textContent=view?'Временный просмотр':'Выберите своё расписание';
 $('role-buttons').hidden=true;$('search-panel').hidden=false;
 $('cancel-role').hidden=!role;
 $('staff-query').value=query;
 $('staff-hint').textContent='Обновляем список…';
 if(!$('roles').open)$('roles').showModal();
 filterStaff();$('staff-query').focus();
 const result=await C.teacherList(request);
 if(token!==staffRequest)return;
 const all=new Map((result.partial?staffList:[]).map(t=>[t.id,t]));
 if(staff)all.set(staff.id,staff);
 result.teachers.forEach(t=>all.set(t.id,t));
 staffList=[...all.values()].sort((a,b)=>a.name.localeCompare(b.name,'ru'));
 save('staff-list',staffList);
 $('staff-hint').textContent=result.partial?'Список может быть неполным.':'Текущая и следующая неделя';
 filterStaff();
}
$('roles').oncancel=e=>{if(!role)e.preventDefault()};
$('student').onclick=()=>chooseRole('student');
$('teacher').onclick=()=>searchStaff(false);
$('peek').onclick=()=>searchStaff(true);
$('profile').onclick=showRoles;
$('staff-query').oninput=filterStaff;
$('staff-refresh').onclick=()=>searchStaff(preview,$('staff-query').value);
$('staff-back').onclick=()=>preview?$('roles').close():showRoles();
$('cancel-role').onclick=()=>$('roles').close();
$('return-profile').onclick=()=>{temporary=null;browse='';sub=primarySub;resetView()};
const option=(text,val)=>{const o=document.createElement('option');o.textContent=text;o.value=val;return o};
function selectors(){
 presets();
 $('primary').replaceChildren(option('Выберите группу',''),...groups.map(g=>option(g.name,g.id)));
 $('browse').replaceChildren(option('Моя группа',''),...groups.map(g=>option(g.name,g.id)));
 $('primary').value=primary;$('browse').value=browse;$('sub').value=sub;profileUI();
}
function target(){return C.add(C.date(),offset+(mode==='tomorrow'?1:0))}
async function request(url){const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),10000);try{const r=await fetch(url,{signal:controller.signal,cache:'no-store'});if(!r.ok)throw Error('HTTP '+r.status);return {body:await r.json(),stale:['1','true'].includes((r.headers.get('X-Schedule-Stale')||'').toLowerCase()),fetched:r.headers.get('X-Schedule-Fetched-At')||new Date().toISOString()}}finally{clearTimeout(timeout)}}
async function loadGroups(){try{const {body}=await request(C.API+'groups');if(!Array.isArray(body.groups)||!body.groups.length)throw Error('Группы');groups=body.groups.filter(g=>g.id&&g.name).map(g=>({...g,id:String(g.id)}));save('groups',groups)}catch{if(!groups.length)status('Нет связи с API. Проверьте интернет и нажмите ↻.')}selectors()}
function key(id,week,sg){return 'week:'+id+':'+sg+':'+week}
let info=null,retryTimer;
function progressText(entry) {
 if(!entry)return '';
 const cover=entry.coverage;
 switch(entry.state){
  case 'collecting':return 'Собираем расписание · '+cover.available+' из '+cover.expected+' групп';
  case 'no_archive':return 'Архив за эту неделю отсутствует';
  case 'archive':return cover.complete?'Архив расписания':'Архив · есть пропуски';
  case 'empty':return 'За эту неделю пока нет занятий в расписании колледжа';
  case 'stale':return 'Не все группы удалось обновить';
  default:return entry.stale?'Данные неполные или устарели · возможны изменения':'';
 }
}
async function load(){
 clearTimeout(retryTimer);info=null;
 const token=++generation,id=groupId(),sg=useTeacher()?'':sub;
 profileUI();
 partialWeeks=new Set();
 if(!id){rows=[];available=new Set();status(groups.length?'Выберите свою группу':'Нет списка групп');render();return}
 const current=C.monday(C.date()),selected=C.monday(target()),weeks=useTeacher()&&mode==='week'?[selected]:[...new Set([current,C.add(current,7),selected])];
 function cached(){const all=[];partialWeeks=new Set();available=new Set();for(const w of weeks){const entry=read(key(id,w,sg));if(entry){if(entry.stale)partialWeeks.add(w);try{all.push(...C.normalize(entry.body,w));available.add(w)}catch{}}}rows=all.sort((a,b)=>a.date.localeCompare(b.date)||(C.minutes(a.start)<0?9999:C.minutes(a.start))-(C.minutes(b.start)<0?9999:C.minutes(b.start)))}
 cached();render();status('Обновление…');
 const results=await Promise.all(weeks.map(async w=>{
  try{
   const r=C.weekReply(await request(C.weekURL(id,w,sg)),id,w);
   C.normalize(r.body,w);
   const previous=read(key(id,w,sg));
   const preserve=C.isTeacher(id)&&previous?.body.length&&(!previous.stale||!r.body.length);
   if(token===generation&&(!previous||!r.stale||(!preserve&&Date.parse(r.fetched)>=Date.parse(previous.fetched))))save(key(id,w,sg),r);
   return r;
  }catch{return null}
 }));
 if(token!==generation)return;
 cached();
 results.forEach((v,i)=>{if(!v||v.stale)partialWeeks.add(weeks[i])});
 const entry=results[weeks.indexOf(selected)];
 if(useTeacher())info=entry;
 render();
 const message=progressText(info);
 if(message)status(message);
 else if(info?.coverage?.oldest){
  const at=new Intl.DateTimeFormat('ru-RU',{day:'numeric',month:'short',hour:'2-digit',minute:'2-digit',timeZone:'Europe/Moscow'}).format(new Date(info.coverage.oldest));
  status('Проверено по всем группам · с '+at+' МСК');
 }else status(results.every(r=>r&&!r.stale)?'Расписание обновлено · МСК':available.size?'Часть данных из кэша · возможны изменения':'Нет данных · проверьте соединение');
 if(info?.state==='collecting')retryTimer=setTimeout(()=>{if(!document.hidden)load()},60000);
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
 $('lookup').hidden=useTeacher()||!lesson.teacher;
 $('lookup').onclick=()=>{dialog.close();searchStaff(true,lesson.teacher.split(' ')[0])};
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
 const monday=C.monday(C.date());
 $('week-picker').hidden=!useTeacher()||mode!=='week';
 const picker=$('jump-date');
 picker.min=C.add(monday,-364);picker.max=C.add(monday,370);
 if(document.activeElement!==picker)picker.value=day;
 $('prev').disabled=useTeacher()&&start<=picker.min;
 $('next').disabled=useTeacher()&&end>=picker.max;
 const hero=$('hero');hero.replaceChildren();
 if(temporary) $('return-profile').textContent=temporary.name+' · Вернуться к своему расписанию';else $('return-profile').textContent='Вернуться к своему расписанию';hero.hidden=!state.primary||(useTeacher()&&mode==='week'&&start!==monday);
 hero.classList.toggle('lesson-open',Boolean(state.primary));
 if(state.primary){
  const p=state.primary;
  const live=state.active.length>0;
  const top=element('div','hero-top');
  top.append(element('small','',live?'● СЕЙЧАС':'СЛЕДУЮЩАЯ ПАРА'),element('span','',p.start+'–'+p.end));
  const body=element('div','hero-body'),info=element('div','');
  info.append(lessonTitle('h2',p),element('div','hero-meta',[C.audience(p),p.subgroup?'подгр. '+p.subgroup:''].filter(Boolean).join(' · ')));
  body.append(info);
  if(p.room){
   const room=element('div','room-number',p.room);
   room.append(element('small','','КАБИНЕТ'));body.append(room);
  }
  hero.append(top,body);
  if(live){
   const track=element('div','pair-progress'),fill=element('div','');
   const start=C.instant(p.date,p.start);
   fill.style.width=(100*(+now-start)/(C.instant(p.date,p.end)-start))+'%';
   track.append(fill);hero.append(track);
  }else if(p.date!==C.date())hero.append(element('div','hero-meta',human(p.date)));
  hero.append(element('div','timer',countdown(state,now)));
 }
 const list=$('lessons');list.replaceChildren();let last='',lastEnd=0;
 for(const r of rows.filter(r=>r.date>=start&&r.date<=end)){
 if(mode==='week'&&r.date!==last)list.append(element('h2','dayheading',human(r.date)));
 if(r.date!==last){last=r.date;lastEnd=0}
 const gap=C.minutes(r.start)-lastEnd;
 if(lastEnd>0&&gap>=40)list.append(element('div','break-time',(gap>=90?'Окно':'Перерыв')+' · '+gap+' мин'));
 lastEnd=Math.max(lastEnd,C.minutes(r.end));
 const item=element('article','lesson lesson-open'+(state.active.includes(r)?' active':C.timed(r)&&C.instant(r.date,r.end)<=+now?' past':''));
 const time=element('div','time');time.append(element('div','',r.start||'—'),element('div','',r.end||'—'));
 const info=element('div');info.append(lessonTitle('h3',r),element('p','',[r.room?'Каб. '+r.room:'',C.audience(r),r.subgroup?'Подгр. '+r.subgroup:''].filter(Boolean).join(' · ')));if(r.type)info.append(element('p','',r.type));item.append(time,info);list.append(item)
 }
 if(!list.children.length)list.append(element('div','empty',!groupId()?'Выберите группу':info?.state==='no_archive'?'Эту неделю ещё не сохраняли':info?.state==='empty'?'Проверьте позднее':info?.state==='collecting'?'Список обновится автоматически':useTeacher()&&partialWeeks.has(C.monday(day))?'Не все данные получены':available.has(C.monday(day))?'Нет занятий':'Нет сохранённых данных на эту дату'));
}
function countdown(s,n){const total=Math.max(0,Math.ceil((s.target-+n)/60000));return (s.active.length?'До конца ':'До начала ')+(total>=60?Math.floor(total/60)+' ч ':'')+total%60+' мин'}
$('primary').onchange=()=>{if(!$('primary').value){selectors();return}primary=$('primary').value;browse='';sub=primarySub;save('primary',primary);selectors();load()};
$('browse').onchange=()=>{browse=$('browse').value;sub=browse?browseSub:primarySub;resetView()};
$('sub').onchange=()=>{sub=$('sub').value;if(browse)browseSub=sub;else{primarySub=sub;save('sub',sub)}load()};
if(!Array.from($('theme').options).some(option=>option.value===theme)){theme='nothing';save('theme',theme)}
$('theme').value=theme;document.documentElement.dataset.theme=theme;$('theme').onchange=()=>{theme=$('theme').value;save('theme',theme);document.documentElement.dataset.theme=theme;render()};
$('refresh').onclick=async()=>{if(!groups.length)await loadGroups();await load()};
for(const b of document.querySelectorAll('[data-mode]'))b.onclick=()=>{mode=b.dataset.mode;offset=0;document.querySelectorAll('[data-mode]').forEach(x=>x.classList.toggle('selected',x===b));load()};
$('jump-date').onchange=()=>{
 const el=$('jump-date');
 if(!el.value||!el.validity.valid)return;
 offset=(Date.parse(el.value)-Date.parse(C.date()))/86400000;
 load();
};
$('prev').onclick=()=>{offset-=mode==='week'?7:1;load()};$('next').onclick=()=>{offset+=mode==='week'?7:1;load()};
$('copywidget').onclick=async()=>{try{const r=await fetch('./widgets/NothingSchedule.js');if(!r.ok)throw Error();await navigator.clipboard.writeText(await r.text());$('copywidget').textContent='Скопировано'}catch{$('copywidget').textContent='Скачайте JS по ссылке'}};
selectors();if(!role||(role==='teacher'&&!staff)||(role==='student'&&!primary))showRoles();loadGroups().then(load);setInterval(render,15000);setInterval(()=>{if(!document.hidden&&info?.state!=='collecting')load()},300000);document.addEventListener('visibilitychange',()=>{if(!document.hidden)load()});if('serviceWorker'in navigator)navigator.serviceWorker.register('./sw.js').catch(()=>{});
