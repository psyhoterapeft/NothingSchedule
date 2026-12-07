const assert=require('node:assert/strict'), C=require('./core.js');
const week='2026-11-30';
const lesson=(date,number,start,end,subject='Тест')=>({date,number,start,end,subject});
const rows=C.normalize([lesson(week,2,'10:25','12:00','Литература'),lesson(week,0,'10:15','10:55','Классный час'),lesson('2026-12-01',1,'08:30','10:05','Физика')],week);
assert.equal(rows[1].start,'11:15');
assert.equal(rows[0].start,'10:15');
assert.equal(C.normalize([lesson(week,2,'11:15','12:50')],week)[0].start,'11:15');
assert.equal(C.normalize([lesson(week,2,'10:00','11:00')],week)[0].start,'10:00');
assert.equal(C.state(rows,new Date('2026-11-30T08:30:00Z')).primary.subject,'Литература');
assert.equal(C.state(rows,new Date('2026-11-30T12:00:00Z')).displayDay,'2026-12-01');
assert.equal(C.state(rows,new Date('2026-11-30T12:00:00Z')).lessons[0].subject,'Физика');
assert.equal(C.date(new Date('2026-11-30T22:00:00Z')),'2026-12-01');
assert.throws(()=>C.normalize([lesson('2026-12-07',1,'08:30','10:05')],week));
assert.equal(C.normalize([rows[0],rows[0]],week).length,1);
assert.ok(C.weekURL('56999',week,'1').includes('subgroup=1'));
assert.deepEqual(C.pairParts({start:'8:30',end:'10:05'}), [
 {label:'1-й урок',range:'08:30–09:15'},
 {label:'Перемена',range:'09:15–09:20'},
 {label:'2-й урок',range:'09:20–10:05'},
]);
assert.equal(C.pairParts(rows[1])[1].range,'12:00–12:05');
assert.deepEqual(C.pairParts({start:'08:30',end:'09:50'}), []);
assert.deepEqual(C.pairParts({start:'',end:'10:05'}), []);
console.log('15 core checks passed');
(async()=>{const groups=await fetch(C.API+'groups');assert.equal(groups.status,200);assert.equal(groups.headers.get('access-control-allow-origin'),'*');const g=(await groups.json()).groups;assert.ok(g.length>0);const r=await fetch(C.weekURL('56999',week));assert.equal(r.status,200);const lessons=C.normalize(await r.json(),week);assert.ok(lessons.length>0);console.log('Live API:',g.length,'groups;',lessons.length,'lessons')})().catch(e=>{console.error(e);process.exitCode=1});
