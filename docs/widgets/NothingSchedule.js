/* Shared schedule logic (web + Scriptable). */
const ScheduleCore = (() => {
 const API = 'https://arcotel-schedule.hoken0729.workers.dev/';
 const date = (d = new Date()) => new Intl.DateTimeFormat('sv-SE',{timeZone:'Europe/Moscow',year:'numeric',month:'2-digit',day:'2-digit'}).format(d);
 const add = (day,n) => new Date(Date.parse(day+'T00:00:00Z')+n*86400000).toISOString().slice(0,10);
 const monday = day => add(day,-((new Date(day+'T00:00:00Z').getUTCDay()+6)%7));
 const minutes = value => /^([01]?\d|2[0-3]):[0-5]\d$/.test(value || '') ? Number(value.split(':')[0])*60+Number(value.split(':')[1]) : -1;
 const instant = (day,time) => Date.parse(day+'T'+String(time).padStart(5,'0')+':00+03:00');
 const bells = {2:['10:25','12:00','11:15','12:50'],3:['12:40','14:15','13:30','15:05'],4:['14:25','16:00','15:15','16:50'],5:['16:10','17:45','17:00','18:35'],6:['17:55','19:30','18:45','20:20']};
 function normalize(rows,week) {
  if (!Array.isArray(rows)) throw Error('Некорректное расписание');
  const unique = new Map();
  for(const raw of rows) {
   if(!raw || !/^\d{4}-\d{2}-\d{2}$/.test(raw.date) || monday(raw.date)!==week || typeof raw.subject!=='string' || !raw.subject.trim()) throw Error('Некорректная пара');
   const r={...raw}; const b=bells[r.number];
   if(r.date===week && r.date>='2026-09-01' && r.date<='2027-08-31' && b && r.start===b[0] && r.end===b[1]) [r.start,r.end]=b.slice(2);
   const key=JSON.stringify([r.date,r.number,r.start,r.end,r.subject,r.teacher,r.room,r.type,r.subgroup]);
   unique.set(key,r);
  }
  return [...unique.values()].sort((a,b)=>a.date.localeCompare(b.date)||((minutes(a.start)<0?9999:minutes(a.start))-(minutes(b.start)<0?9999:minutes(b.start)))||a.number-b.number);
 }
 const timed = r => minutes(r.start)>=0 && minutes(r.end)>minutes(r.start);
 function state(rows,now=new Date()) {
  const today=date(now), t=+now, active=rows.filter(r=>r.date===today && timed(r) && instant(r.date,r.start)<=t && t<instant(r.date,r.end));
  const next=rows.find(r=>timed(r)&&instant(r.date,r.start)>t);
  const primary=active[0]||next||null;
  const displayDay=primary?.date||today;
  return {today,displayDay,active,next,primary,lessons:rows.filter(r=>r.date===displayDay),target:primary?instant(primary.date,active.length?primary.end:primary.start):null};
 }
 const weekURL=(group,day,sub='')=>API+'week?group='+encodeURIComponent(group)+'&date='+monday(day)+(sub?'&subgroup='+encodeURIComponent(sub):'');
 return {API,date,add,monday,minutes,instant,normalize,timed,state,weekURL};
})();


/* Appended to core.js by build. Scriptable runtime only. */
await (async()=>{
const C=ScheduleCore, fm=FileManager.local(), dir=fm.joinPath(fm.documentsDirectory(),'nothing-schedule-v1');
if(!fm.fileExists(dir))fm.createDirectory(dir,true);
const path=k=>fm.joinPath(dir,k+'.json'),read=(k,f=null)=>{try{return JSON.parse(fm.readString(path(k)))}catch{return f}},save=(k,v)=>fm.writeString(path(k),JSON.stringify(v));
async function get(url){const r=new Request(url);r.timeoutInterval=10;const body=await r.loadJSON();if(r.response.statusCode!==200)throw Error('HTTP '+r.response.statusCode);const h=r.response.headers;const header=k=>Object.entries(h).find(([name])=>name.toLowerCase()===k)?.[1];return {body,stale:['1','true'].includes(String(header('x-schedule-stale')).toLowerCase()),fetched:header('x-schedule-fetched-at')||new Date().toISOString()}}
let settings=read('settings');
if(!config.runsInWidget){
 try{const response=await get(C.API+'groups'), groups=response.body.groups; if(!Array.isArray(groups)||!groups.length)throw Error('Нет групп');
 const a=new Alert();a.title='Nothing Schedule';a.message='Введите название группы (например, ИСС-62) или её ID.';a.addTextField('Группа',settings?.name||'');a.addTextField('Подгруппа: 1, 2 или пусто',settings?.sub||'');a.addAction('Сохранить');a.addCancelAction('Отмена');
 if(await a.presentAlert()===0){const value=a.textFieldValue(0).trim().toLowerCase(),g=groups.find(g=>String(g.id)===value||g.name.toLowerCase()===value);if(!g)throw Error('Группа не найдена');const sub=a.textFieldValue(1).trim();if(!['','1','2'].includes(sub))throw Error('Подгруппа должна быть 1, 2 или пустой');settings={id:String(g.id),name:g.name,sub};save('settings',settings)}
 }catch(e){const a=new Alert();a.title='Ошибка настройки';a.message=String(e);a.addAction('OK');await a.presentAlert()}
}
const parameter=(args.widgetParameter||'').trim();if(parameter){const [id,sub='']=parameter.split(':');if(/^\d+$/.test(id)&&['','1','2'].includes(sub))settings={id,name:id,sub}}
const w=new ListWidget();w.backgroundColor=new Color('#171717');w.setPadding(12,12,12,12);
w.url='https://psyhoterapeft.github.io/NothingSchedule/';
const line=(parent,text,size=12,color='#f4f4f4',bold=false)=>{const v=parent.addText(String(text));v.font=bold?Font.boldSystemFont(size):Font.systemFont(size);v.textColor=new Color(color);v.lineLimit=1;v.minimumScaleFactor=.65;return v};
line(w,'NOTHING / '+(settings?.name||'SCHEDULE'),10,'#ff525b',true);w.addSpacer(7);
if(!settings){line(w,'Выберите группу',15,'#fff',true);line(w,'Запустите Scriptable',11,'#aaa')}
else{
 const now=new Date(),week=C.monday(C.date(now));let offline=false,rows=[];
 for(const date of [week,C.add(week,7)]){const k='week-'+settings.id+'-'+settings.sub+'-'+date;let old=read(k);try{const r=await get(C.weekURL(settings.id,date,settings.sub));C.normalize(r.body,date);if(!old||Date.parse(r.fetched)>=Date.parse(old.fetched)||!r.stale){old=r;save(k,r)}if(r.stale)offline=true}catch{offline=true}if(old){try{rows.push(...C.normalize(old.body,date))}catch{offline=true}}}
 const state=C.state(rows,now),p=state.primary,family=config.widgetFamily||'medium';
 const label=day=>new Intl.DateTimeFormat('ru-RU',{weekday:'short',day:'numeric',month:'short',timeZone:'UTC'}).format(new Date(day+'T12:00:00Z'));
 line(w,p?(state.active.length?'ИДЁТ ПАРА':'СЛЕДУЮЩАЯ ПАРА'):'НЕТ БЛИЖАЙШИХ ПАР',10,'#aaa');
 if(p){w.addSpacer(3);line(w,p.subject,family==='small'?17:20,'#fff',true);line(w,label(p.date)+' · '+p.start+'–'+p.end,11,'#aaa');if(p.room)line(w,'Каб. '+p.room,11,'#aaa');const mins=Math.max(0,Math.ceil((state.target-+now)/60000));line(w,(state.active.length?'До конца ':'До начала ')+(mins>=60?Math.floor(mins/60)+' ч ':'')+mins%60+' мин',12,'#ff525b',true)}
 if(family!=='small'&&state.active.length&&state.next){w.addSpacer(6);line(w,'Далее: '+state.next.subject+' · '+state.next.start,12,'#ddd')}
 if(family==='large'){w.addSpacer(9);line(w,label(state.displayDay).toUpperCase(),11,'#aaa',true);for(const r of state.lessons.slice(0,6)){w.addSpacer(3);line(w,(r.start||'—')+'  '+r.subject+(r.room?' · '+r.room:''),12,state.active.includes(r)?'#ff525b':'#eee')}}
 w.addSpacer();line(w,offline?'Кэш / возможны изменения':'Обновлено '+now.toLocaleTimeString('ru-RU',{timeZone:'Europe/Moscow',hour:'2-digit',minute:'2-digit'})+' МСК',9,'#888');
 w.refreshAfterDate=new Date(Math.max(+now+60000,Math.min(+now+15*60000,state.target||Infinity)));
}
if(config.runsInWidget)Script.setWidget(w);else await w.presentMedium();Script.complete();
})();
