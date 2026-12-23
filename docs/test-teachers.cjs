const assert = require('node:assert/strict');
const C = require('./core.js');
const id = 'teacher:ивановии', week = '2026-12-21';
const request = new URL(C.weekURL(id, week, '2'));
assert.equal(request.pathname, '/teacher/week');
assert.equal(request.searchParams.get('id'), 'ивановии');
assert.ok(!request.searchParams.has('subgroup'));
assert.equal(C.teacherKey(' Иванов И. И.'), 'ивановии');
const row = {date:week,subject:'Тест',start:'08:30',end:'10:05',groups:['ИСС-61','ИСС-62']};
const reply = {body:{weekStart:week,id:id.slice(8),lessons:[row],coverage:{complete:false}}};
assert.equal(C.weekReply(reply,id,week).stale,true);
assert.equal(C.audience(row),'ИСС-61, ИСС-62');
assert.equal(C.normalize([row,{...row,groups:['ИСС-63']}],week).length,2);
assert.throws(()=>C.weekReply(reply,'teacher:другой',week));
assert.throws(()=>C.weekReply(reply,id,'2026-12-28'));
assert.equal(C.weekReply(reply,'56999',week),reply);
C.teacherList(async url=>{
 if(!url.includes(C.monday(C.date())))throw Error('offline');
 return {body:{coverage:{complete:true},teachers:[{id:id.slice(8),name:'Иванов И. И.'}]}};
}).then(result=>{
 assert.equal(result.partial,true);
 assert.equal(result.teachers[0].id,id);
 console.log('Teacher API checks passed');
});
