/* Appended to core.js by build. Scriptable runtime only. */
(async()=>{
const C=ScheduleCore, fm=FileManager.local(), dir=fm.joinPath(fm.documentsDirectory(),'nothing-schedule-v1');
if(!fm.fileExists(dir))fm.createDirectory(dir,true);
const path=k=>fm.joinPath(dir,k+'.json'),read=(k,f=null)=>{try{return JSON.parse(fm.readString(path(k)))}catch{return f}},save=(k,v)=>fm.writeString(path(k),JSON.stringify(v));
async function get(url){const r=new Request(url);r.timeoutInterval=10;const body=await r.loadJSON();if(r.response.statusCode!==200)throw Error('HTTP '+r.response.statusCode);const h=r.response.headers;const header=k=>Object.entries(h).find(([name])=>name.toLowerCase()===k)?.[1];return {body,stale:['1','true'].includes(String(header('x-schedule-stale')).toLowerCase()),fetched:header('x-schedule-fetched-at')||new Date().toISOString()}}
let settings=read('settings');
if(!config.runsInWidget){
 try{
 const role=new Alert();role.title='Чьё расписание показать?';
 role.addAction('Ученик');role.addAction('Преподаватель');role.addCancelAction('Отмена');
 const selected=await role.presentSheet();
 if(selected===1){
  const search=new Alert();search.title='Преподаватель';search.addTextField('Фамилия',C.isTeacher(settings?.id)?settings.name:'');
  search.addAction('Найти');search.addCancelAction('Отмена');
  if(await search.presentAlert()===0){
   const {teachers,partial}=await C.teacherList(get);
   const matches=teachers.filter(t=>C.teacherKey(t.name).includes(C.teacherKey(search.textFieldValue(0))));
   if(!matches.length)throw Error(partial?'Список неполный. Попробуйте позже.':'Преподаватель не найден');
   const pick=new Alert();pick.title='Выберите преподавателя';
   matches.forEach(t=>pick.addAction(t.name));pick.addCancelAction('Отмена');
   const index=await pick.presentSheet();
   if(index>=0){settings={...matches[index],sub:'',theme:settings?.theme||'nothing'};save('settings',settings)}
  }
 }else if(selected===0){
 const response=await get(C.API+'groups'), groups=response.body.groups; if(!Array.isArray(groups)||!groups.length)throw Error('Нет групп');
 const a=new Alert();a.title='Nothing Schedule';a.message='Введите название группы (например, ИСС-62) или её ID.';a.addTextField('Группа',settings?.name||'');a.addTextField('Подгруппа: 1, 2 или пусто',settings?.sub||'');a.addAction('Обычная тема');a.addAction('АЛЕКСЕЙ');a.addCancelAction('Отмена');
 const choice=await a.presentAlert();
 if(choice>=0){const value=a.textFieldValue(0).trim().toLowerCase(),g=groups.find(g=>String(g.id)===value||g.name.toLowerCase()===value);if(!g)throw Error('Группа не найдена');const sub=a.textFieldValue(1).trim();if(!['','1','2'].includes(sub))throw Error('Подгруппа должна быть 1, 2 или пустой');settings={id:String(g.id),name:g.name,sub,theme:choice===1?'aleksey':'nothing'};save('settings',settings)}
 }
 }catch(e){const a=new Alert();a.title='Ошибка настройки';a.message=String(e);a.addAction('OK');await a.presentAlert()}
}
const parameter=(args.widgetParameter||'').trim();if(parameter){const [id,sub='']=parameter.split(':');if(/^\d+$/.test(id)&&['','1','2'].includes(sub))settings={...settings,id,name:id,sub}}
const w=new ListWidget();w.backgroundColor=new Color('#171717');w.setPadding(12,12,12,12);
w.url='https://psyhoterapeft.github.io/NothingSchedule/';
const aleksey=settings?.theme==='aleksey';
const fontNames=['Georgia-Bold','Menlo-Italic','HelveticaNeue-CondensedBlack','Georgia-BoldItalic','CourierNewPSMT'];
let lineIndex=0;
if(aleksey){
 const gradient=new LinearGradient();
 gradient.colors=[new Color('#bd4d8c'),new Color('#a6a22d')];
 gradient.locations=[0,1];
 gradient.startPoint=new Point(0,0);
 gradient.endPoint=new Point(1,1);
 w.backgroundGradient=gradient;
 const title=w.addStack();
 Array.from('АЛЕКСЕЙ').forEach((letter,index)=>{
  const style=index%C.alekseyColors.length, glyph=title.addText(letter);
  glyph.font=new Font(fontNames[style],13);
  glyph.textColor=new Color(C.alekseyColors[style]);
 });
 w.addSpacer(3);
}
const line=(parent,text,size=12,color='#f4f4f4',bold=false)=>{const v=parent.addText(String(text));v.font=bold?Font.boldSystemFont(size):Font.systemFont(size);if(aleksey){const style=lineIndex++%C.alekseyColors.length;v.font=new Font(fontNames[style],size);color=C.alekseyColors[style]}v.textColor=new Color(color);v.lineLimit=1;v.minimumScaleFactor=.65;return v};
line(w,'NOTHING / '+(settings?.name||'SCHEDULE'),10,'#ff525b',true);w.addSpacer(7);
if(!settings){line(w,'Выберите профиль',15,'#fff',true);line(w,'Запустите Scriptable',11,'#aaa')}
else{
 const now=new Date(),week=C.monday(C.date(now));let offline=false,rows=[];
 for(const date of [week,C.add(week,7)]){const k='week-'+encodeURIComponent(settings.id)+'-'+settings.sub+'-'+date;let old=read(k);try{const r=C.weekReply(await get(C.weekURL(settings.id,date,settings.sub)),settings.id,date);C.normalize(r.body,date);if(!old||!r.stale||(Date.parse(r.fetched)>=Date.parse(old.fetched)&&(!C.isTeacher(settings.id)||r.body.length||!old.body.length))){old=r;save(k,r)}if(r.stale)offline=true}catch{offline=true}if(old){try{rows.push(...C.normalize(old.body,date))}catch{offline=true}}}
 const state=C.state(rows,now),p=state.primary,family=config.widgetFamily||'medium';
 const label=day=>new Intl.DateTimeFormat('ru-RU',{weekday:'short',day:'numeric',month:'short',timeZone:'UTC'}).format(new Date(day+'T12:00:00Z'));
 line(w,p?(state.active.length?'ИДЁТ ПАРА':'СЛЕДУЮЩАЯ ПАРА'):offline?'ДАННЫЕ НЕПОЛНЫЕ':'НЕТ БЛИЖАЙШИХ ПАР',10,'#aaa');
 if(p){w.addSpacer(3);line(w,C.subjectName(p.subject,family==='small'),family==='small'?17:20,'#fff',true);line(w,label(p.date)+' · '+p.start+'–'+p.end,11,'#aaa');if(p.room||p.groups)line(w,[p.room?'Каб. '+p.room:'',p.groups?C.audience(p):''].filter(Boolean).join(' · '),11,'#aaa');const mins=Math.max(0,Math.ceil((state.target-+now)/60000));line(w,(state.active.length?'До конца ':'До начала ')+(mins>=60?Math.floor(mins/60)+' ч ':'')+mins%60+' мин',12,'#ff525b',true)}
 if(family!=='small'&&state.active.length&&state.next){w.addSpacer(6);line(w,'Далее: '+C.subjectName(state.next.subject,true)+' · '+state.next.start,12,'#ddd')}
 if(family==='large'){w.addSpacer(9);line(w,label(state.displayDay).toUpperCase(),11,'#aaa',true);for(const r of state.lessons.slice(0,6)){w.addSpacer(3);line(w,(r.start||'—')+'  '+C.subjectName(r.subject,true)+(r.room?' · '+r.room:'')+(r.groups?' · '+C.audience(r):''),12,state.active.includes(r)?'#ff525b':'#eee')}}
 w.addSpacer();line(w,offline?'Кэш / возможны изменения':'Обновлено '+now.toLocaleTimeString('ru-RU',{timeZone:'Europe/Moscow',hour:'2-digit',minute:'2-digit'})+' МСК',9,'#888');
 w.refreshAfterDate=new Date(Math.max(+now+60000,Math.min(+now+15*60000,state.target||Infinity)));
}
if(config.runsInWidget)Script.setWidget(w);else await w.presentMedium();Script.complete();
})();
