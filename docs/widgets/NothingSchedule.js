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
   const key=JSON.stringify([r.date,r.number,r.start,r.end,r.subject,r.teacher,r.groups,r.room,r.type,r.subgroup]);
   unique.set(key,r);
  }
  return [...unique.values()].sort((a,b)=>a.date.localeCompare(b.date)||((minutes(a.start)<0?9999:minutes(a.start))-(minutes(b.start)<0?9999:minutes(b.start)))||a.number-b.number);
 }
 const timed = r => minutes(r.start)>=0 && minutes(r.end)>minutes(r.start);
 const alekseyColors = ['#7e7932','#966282','#a88c26','#ad553b','#725675'];
 function pairParts(lesson) {
  const start = minutes(lesson.start);
  if (start < 0 || minutes(lesson.end) - start !== 95) return [];
  const time = m => String(Math.floor(m/60)).padStart(2,'0')+':'+String(m%60).padStart(2,'0');
  return [['1-й урок',0,45],['Перемена',45,50],['2-й урок',50,95]]
   .map(([label,from,to]) => ({label,range:time(start+from)+'–'+time(start+to)}));
 }
 function state(rows,now=new Date()) {
  const today=date(now), t=+now, active=rows.filter(r=>r.date===today && timed(r) && instant(r.date,r.start)<=t && t<instant(r.date,r.end));
  const next=rows.find(r=>timed(r)&&instant(r.date,r.start)>t);
  const primary=active[0]||next||null;
  const displayDay=primary?.date||today;
  return {today,displayDay,active,next,primary,lessons:rows.filter(r=>r.date===displayDay),target:primary?instant(primary.date,active.length?primary.end:primary.start):null};
 }
 const STAFF='https://arcotel-schedule-dev.hoken0729.workers.dev/';
 const isTeacher=id=>String(id).startsWith('teacher:');
 const teacherKey=s=>s.normalize('NFC').toLowerCase().replace(/[.\s]+/gu,'');
 const audience=r=>Array.isArray(r.groups)?r.groups.join(', '):r.teacher;
 function weekReply(reply,id,week){
  if(!isTeacher(id))return reply;
  const data=reply.body;
  if(data?.id!==id.slice(8)||data.weekStart!==week||!Array.isArray(data.lessons)||!data.coverage)throw Error('Некорректная неделя');
  return {...reply,body:data.lessons,coverage:data.coverage,state:data.state,stale:reply.stale||!data.coverage.complete||(!data.lessons.length&&data.coverage.unnamed>0)};
 }
 async function teacherList(request){
  const week=monday(date()), names=new Map();
  let partial=false;
  await Promise.all([week,add(week,7)].map(async day=>{
   try{
    const reply=await request(STAFF+'teachers?date='+day);
    if(!reply.body.coverage?.complete||reply.stale)partial=true;
    for(const t of reply.body.teachers)if(t.id&&t.name)names.set(t.id,{id:'teacher:'+t.id,name:t.name});
   }catch{partial=true}
  }));
  return {teachers:Array.from(names.values()).sort((a,b)=>a.name.localeCompare(b.name,'ru')),partial};
 }
 const weekURL=(group,day,sub='')=>isTeacher(group)?STAFF+'teacher/week?id='+encodeURIComponent(group.slice(8))+'&date='+monday(day):API+'week?group='+encodeURIComponent(group)+'&date='+monday(day)+(sub?'&subgroup='+encodeURIComponent(sub):'');
 // BEGIN GENERATED SUBJECTS
 const subjectAliases = new Map([["администрирование сетевых операционных систем",["Админ. сетевых ОС","Админ. сетевых ОС"]],["архитектура аппаратных средств",["Архитектура аппаратных средств","Архитектура АС"]],["безопасность жизнедеятельности",["БЖД","БЖД"]],["безопасность компьютерных сетей",["Безопасность комп. сетей","Безопасность сетей"]],["внедрение и поддержка компьютерных систем",["Внедрение и поддержка КС","Поддержка КС"]],["графический дизайн и мультимедиа",["Граф. дизайн и мультимедиа","Граф. дизайн"]],["дискретная математика",["Дискретная математика","Дискретная мат."]],["дискретная математика с элементами математической логики",["Дискретная математика и логика","Дискр. мат. и логика"]],["защита информации в инфокоммуникационных системах и сетях связи",["Защита информации в ИКС","Защита инф. в ИКС"]],["защита информации в информационно-телекоммуникационных системах и сетях с использованием программных и программно-аппаратных средств защиты",["Защита информации: программные средства","Программная защита"]],["защита информации в информационно-телекоммуникационных системах и сетях с использованием технических средств защиты",["Защита информации: технические средства","Тех. защита информации"]],["индивидуальный проект",["Индивидуальный проект","Инд. проект"]],["инженерная компьютерная графика",["Инженерная графика","Инженерная графика"]],["иностранный язык в профессиональной деятельности",["Профессиональный иностранный язык","Проф. ин. язык"]],["инструментальные средства разработки программного обеспечения",["Инструменты разработки ПО","Инструменты ПО"]],["информационные технологии",["Информационные технологии","Инф. технологии"]],["криптографическая защита информации",["Криптографическая защита","Криптозащита"]],["математические методы решения типовых прикладных задач",["Математические методы прикладных задач","Мат. методы задач"]],["математический аппарат в отрасли информационных технологий",["Математический аппарат в ИТ","Мат. аппарат в ИТ"]],["математическое моделирование",["Математическое моделирование","Мат. моделирование"]],["микропроцессорные системы",["Микропроцессорные системы","Микропроц. системы"]],["монтаж и обслуживание инфокоммуникационных систем с коммутацией пакетов и каналов",["Монтаж ИКС: пакеты и каналы","ИКС: пакеты и каналы"]],["монтаж и обслуживание оптических систем передачи транспортных сетей",["Монтаж оптических систем передачи","Монтаж оптич. систем"]],["монтаж и эксплуатация компьютерных сетей",["Монтаж и эксплуатация комп. сетей","Монтаж комп. сетей"]],["монтаж и эксплуатация мультисервисных сетей абонентского доступа",["Монтаж мультисервисных сетей доступа","Монтаж сетей доступа"]],["монтаж и эксплуатация мультисервисных сетей мобильной связи и кабельного телевидения",["Монтаж сетей мобильной связи и КТВ","Монтаж моб. сетей/КТВ"]],["монтаж и эксплуатация направляющих систем",["Монтаж направляющих систем","Монтаж напр. систем"]],["монтаж и эксплуатация оборудования направляющих систем радио и оптической связи",["Монтаж направляющих систем радио и оптики","Монтаж радио/оптики"]],["монтаж и эксплуатация систем видеонаблюдения и систем безопасности",["Монтаж видеонаблюдения и безопасности","Видео и безопасность"]],["монтаж и эксплуатация средств систем радио- и мобильной связи",["Монтаж радио- и мобильной связи","Монтаж радио/моб. связи"]],["обеспечение безопасности веб-приложений",["Безопасность веб-приложений","Безопасность веба"]],["обеспечение качества функционирования компьютерных систем",["Качество компьютерных систем","Качество комп. систем"]],["операционные системы и среды",["Операционные системы и среды","ОС и среды"]],["оптимизация веб-приложений",["Оптимизация веб-приложений","Оптимизация веба"]],["организация администрирования компьютерных систем",["Администрирование компьютерных систем","Админ. комп. систем"]],["организация, принципы построения и функционирования компьютерных сетей",["Построение и работа компьютерных сетей","Построение комп. сетей"]],["основы алгоритмизации и программирования",["Алгоритмизация и программирование","Алгоритмы и прогр."]],["основы безопасности и защиты родины",["ОБЗР","ОБЗР"]],["основы информационной безопасности",["Основы инф. безопасности","Основы инф. безоп."]],["основы проектирования баз данных",["Основы проектирования БД","Проектирование БД"]],["основы финансовой грамотности",["Финансовая грамотность","Фин. грамотность"]],["основы электронной и вычислительной техники",["Электронная и вычислительная техника","Электронная и ВТ"]],["основы электротехники",["Основы электротехники","Основы электротехники"]],["планирование и организация работы структурного подразделения",["Планирование работы подразделения","Планирование отдела"]],["поддержка и тестирование программных модулей",["Поддержка и тестирование модулей","Поддержка и тест ПО"]],["правовое обеспечение профессиональной деятельности",["Правовое обеспечение профессии","Правовое обеспечение"]],["приемо-передающие устройства, линейные сооружения связи и источники электропитания",["Приёмопередатчики, линии связи и питание","Приёмопередатчики"]],["программирование микроконтроллеров",["Программирование МК","Прогр. МК"]],["проектирование и разработка веб-приложений",["Проектирование и разработка веба","Разработка веба"]],["разработка кода информационных систем",["Разработка кода ИС","Разработка кода ИС"]],["разработка прикладных приложений",["Прикладная разработка","Прикладная разработка"]],["современные технологии управления структурным подразделением организации",["Технологии управления подразделением","Управление отделом"]],["телекоммуникационные системы и сети",["Телеком. системы и сети","Телеком. системы и сети"]],["теоретические основы конвергенции логических, интеллектуальных сетей и инфокоммуникационных технологий в инфокоммуникационных сетях связи",["Конвергенция сетей и ИКТ","Конвергенция сетей"]],["теория электрических цепей",["Теория электрических цепей","Теория эл. цепей"]],["тестирование информационных систем",["Тестирование ИС","Тестирование ИС"]],["технологии автоматизации технологических процессов",["Автоматизация технологических процессов","Автоматизация ТП"]],["технология выполнения работ",["Технология выполнения работ","Технология работ"]],["технология обеспечения информационной безопасности систем радиосвязи, мобильной связи и телерадиовещания",["Инф. безопасность радио, мобильной связи и ТВ","ИБ радио/моб. связи/ТВ"]],["технология разработки и защиты баз данных",["Разработка и защита БД","Разработка и защита БД"]],["технология разработки программного обеспечения",["Технология разработки ПО","Технология разработки ПО"]],["учебная практика. выполнение работ по одной или нескольким профессиям рабочих, должностям служащих",["Учебная практика: рабочие профессии","Уч. практика: профессии"]],["учебная практика. выполнение работ по профессии",["Учебная практика: работы по профессии","Уч. практика: работы"]],["учебная практика. организация работ по предоставлению услуг почтовой связи и работы объекта почтовой связи",["Учебная практика: почтовая связь","Уч. практика: почта"]],["физическая защита линий связи информационно-телекоммуникационных систем и сетей",["Физическая защита линий связи","Физ. защита линий"]],["физическая культура",["Физическая культура","Физкультура"]],["экономика и управление",["Экономика и управление","Экономика и управл."]],["эксплуатация объектов сетевой инфраструктуры",["Эксплуатация объектов сети","Экспл. объектов сети"]],["эксплуатация сетевой инфраструктуры",["Эксплуатация сетевой инфраструктуры","Экспл. сетевой инфр."]],["элементы высшей математики",["Элементы высшей математики","Высшая математика"]],["иностранный язык",["Иностранный язык","Ин. язык"]]]);
 const subjectSuffix = /((?:\s*\(\s*\d+(?:\s*[,/]\s*\d+)*\s*\))+)$/
 function subjectName(subject,compact=false) {
  const clean=subject.trim(), ending=clean.match(subjectSuffix);
  const base=(ending?clean.slice(0,ending.index):clean).trim().replace(/\.+$/,'').trim().replace(/\s+/g,' ').toLowerCase().replace(/ё/g,'е');
  const alias=subjectAliases.get(base);
  return alias?alias[compact?1:0]+(ending?' '+ending[0].trim():''):subject;
 }
 // END GENERATED SUBJECTS
 return {weekReply,isTeacher,teacherKey,teacherList,audience,pairParts,alekseyColors,subjectName,API,date,add,monday,minutes,instant,normalize,timed,state,weekURL};
})();


/* Appended to core.js by build. Scriptable runtime only. */
await (async()=>{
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
