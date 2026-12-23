const escape=s=>String(s).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;');
const num=n=>n.toLocaleString('ru-RU');
const date=s=>s.slice(8)+'.'+s.slice(5,7);
export function dashboard({series,unique,ranks},period,demo=false){
 const idx=({'1':0,'7':1,'30':2})[Number(period)]??1;
 const days=[1,7,30][idx],rows=ranks[idx],total=rows.reduce((s,x)=>s+x.n,0);
 const peak=Math.max(1,...series.map(x=>x.n));
 const rank=(kind,title)=>{
   const list=rows.filter(r=>r.category===kind);
   const count=list.reduce((s,x)=>s+x.n,0);
   const row=r=>`<div class="row"><span>${escape(r.label)}</span><b>${num(r.n)}</b><i style="width:${100*r.n/list[0].n}%"></i></div>`;
   return `<article><h2>${title}<small>${num(count)}</small></h2>${list.slice(0,5).map(row).join('')||'<p>Пока нет запросов</p>'}
   ${list.length>5?'<details><summary>Ещё '+(list.length-5)+'</summary>'+list.slice(5).map(row).join('')+'</details>':''}</article>`;
 };
 return `<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>NothingSchedule · Статистика</title><style>
*{box-sizing:border-box}body{margin:0;background:#0b0b0c;color:#f5f5f5;font:16px/1.45 system-ui,sans-serif;--red:#ff585d}
main{max-width:970px;margin:auto;padding:32px 5%}header,h2,nav,.row,footer{display:flex;align-items:center;justify-content:space-between;gap:12px}
header{font:15px monospace}header:before{content:'';background:radial-gradient(circle,var(--red) 3px,transparent 4px) 0 0/11px 11px;width:22px;height:33px}
header span{flex:1}h1{font-size:clamp(31px,6vw,54px);letter-spacing:-.05em;line-height:1.04;margin:36px 0 12px}p,small,footer,summary{font-size:14px;color:#b8b8bc}
section{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin:22px 0 10px}article{min-width:0;background:#1c1c1e;padding:22px;border-radius:24px}
section b{display:block;font:clamp(24px,5vw,45px) monospace;margin-top:8px;overflow-wrap:anywhere}section article:first-child{background:#f2f2ef;color:#111}section article:first-child small{color:#555}
h2{font-size:19px;letter-spacing:-.025em;margin:0 0 20px}h2 small{font:16px monospace}
.chart{height:135px;display:flex;align-items:flex-end;gap:1%;margin-top:24px;border-bottom:1px solid #494949}
.chart a{background:#ddd;flex:1;border-radius:6px 6px 0 0;min-height:1px}.chart a:last-child,.chart a:hover,.chart a:focus{background:var(--red)}
footer{margin-top:10px;font:12px monospace}nav{margin:26px 0 16px;flex-wrap:wrap;font-weight:600}nav div{display:flex;gap:4px}nav a{font-size:14px;padding:9px 14px;border-radius:22px;color:white;background:#242426;text-decoration:none}
[aria-current]{background:#fafafa;color:#111}aside{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.row{position:relative;padding:11px 0;border-bottom:1px solid #333}.row i{position:absolute;height:2px;bottom:-1px;background:var(--red)}.row span{overflow-wrap:anywhere}.row b{font:16px monospace}
summary{cursor:pointer;padding:12px 0}article p{margin-bottom:0}strong{color:var(--red)}
@media(max-width:620px){main{padding:24px 4%}aside{grid-template-columns:1fr}section{gap:6px}section article{padding:15px 9px;border-radius:16px}article{padding:17px}small{font-size:13px}h2{font-size:17px}header{font-size:13px}nav a{padding:8px 12px}}
</style><main><header><span>NothingSchedule</span>${date(series[29].day)} · МСК</header>
${demo?'<strong>Демонстрационные данные</strong>':''}
<h1>Аудитория</h1><p>Уникальные сетевые адреса за период. Это приблизительная оценка.</p>
<section>${unique.map((n,i)=>'<article><small>'+['Сегодня','7 дней','30 дней'][i]+'</small><b>'+num(n)+'</b></article>').join('')}</section>
<article><h2>По дням <small>30 дней</small></h2>
<div class="chart">${series.map(r=>'<a tabindex="0" aria-label="'+date(r.day)+' · '+r.n+'" title="'+date(r.day)+' · '+r.n+'" style="height:'+100*r.n/peak+'%"></a>').join('')}</div>
<footer>${[0,7,14,21,29].map(i=>'<span>'+date(series[i].day)+'</span>').join('')}</footer>
<details><summary>Значения по дням</summary>${series.slice().reverse().map(r=>'<div class="row">'+date(r.day)+'<b>'+r.n+'</b></div>').join('')}</details></article>
<nav>Запросы · ${num(total)}<div>${[1,7,30].map((n,i)=>'<a '+(i===idx?'aria-current="page"':'')+' href="?days='+n+'">'+['Сегодня','7 дней','30 дней'][i]+'</a>').join('')}</div></nav>
<aside>${rank('group','Группы')}${rank('teacher','Расписания преподавателей')}</aside>
<p>Запросы недельного расписания, включая синхронизацию и виджеты. Популярность расписания не означает, что преподаватель пользуется приложением.</p>
<p>Общий Wi-Fi объединяет людей, смена сети и VPN могут посчитать одного человека несколько раз. Данные до подключения счётчика отсутствуют.</p></main></html>`;
}
