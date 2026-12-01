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
if(typeof module!=='undefined') module.exports=ScheduleCore;
