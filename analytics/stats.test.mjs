import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {readFileSync} from 'node:fs';
import {collect,report,cleanup,dateAt} from './metrics.mjs';
import {dashboard} from './panel.mjs';
import {authorized} from './access.mjs';
function setup(t){
 const sql=new DatabaseSync(':memory:');
 t.after(()=>sql.close());
 const STATS_DB={
   prepare(q){return {q,params:[],bind(...p){this.params=p;return this}}},
   batch(ops){return ops.map(({q,params})=>({results:sql.prepare(q).all(...params)}))}
 };
 return {sql,env:{STATS_DB,STATS_KEY:'k'.repeat(32)}};
}
const now=Date.parse('2026-12-23T21:00:00Z');
const group={ip:'192.0.2.1',category:'group',label:'ИСС-62'};
test('MSK, deduplication between workers, privacy, rolling windows, retention',async t=>{
 const {sql,env}=setup(t);
 assert.equal(dateAt(now),'2026-12-24');
 await collect(env,group,now);
 await collect(env,{...group,category:'teacher',label:'Тестов А.А.'},now);
 await collect(env,group,now-1);
 for(const d of [6,7,29,30])await collect(env,{...group,ip:'192.0.2.'+d},now-d*86400000);
 const r=await report(env.STATS_DB,now);
 assert.deepEqual(r.unique,[1,2,4]);
 assert.equal(r.ranks[1].find(x=>x.category==='group').n,3);
 assert.equal(r.series[29].n,1);
 assert.ok(!JSON.stringify(r).includes('token'));
 assert.ok(!JSON.stringify(sql.prepare('SELECT * FROM visitors').all()).includes(group.ip));
 await cleanup(env.STATS_DB,now);
 assert.equal(sql.prepare('SELECT count(*) n FROM visitors').get().n,5);
 assert.equal(sql.prepare('SELECT count(*) n FROM totals').get().n,6);
});
test('student hook excludes internal traffic, previews, opt-outs, preserves week',async()=>{
 const snippet=readFileSync(new URL('./student-week.txt',import.meta.url),'utf8');
 const call=new Function('request','env','ctx','g','json','week','headers','const path="/week";'+snippet);
 const events=[],jobs=[];
 for(const headers of [{},{'X-NS-Internal':'1'},{DNT:'1'},{'Sec-GPC':'1'},{preview:'1'}]){
   const req=new Request("https://example.org/week",{headers:{'CF-Connecting-IP':group.ip,'User-Agent':'okhttp',...headers}});
   assert.equal(call(req,{STATS:{record:e=>events.push(e)},PREVIEW_READ_ONLY:headers.preview},
     {waitUntil:p=>jobs.push(p)},{name:group.label},x=>x,123,()=>({})),123);
 }
 await Promise.all(jobs);
 assert.deepEqual(events,[group]);
});
test('empty dashboard and untrusted labels',async t=>{
 const {env}=setup(t);
 assert.match(dashboard(await report(env.STATS_DB,now),'7'),/Пока нет/);
 await collect(env,{...group,label:'<svg onload=bad>'},now);
 assert.doesNotMatch(dashboard(await report(env.STATS_DB,now),'1'),/<svg/);
});
test('access fails closed and verifies owner, audience and issuer',async()=>{
 const req=new Request('https://example.org/',{headers:{'cf-access-jwt-assertion':'invalid'}});
 const env={TEAM_DOMAIN:'https://test.cloudflareaccess.com',POLICY_AUD:'aud',OWNER_EMAIL:'owner@example.org'};
 assert.equal(await authorized(req,{}),false);
 assert.equal(await authorized(req,env),false);
 assert.equal(await authorized(req,env,async()=>({payload:{email:'other@example.org'}})),false);
 assert.equal(await authorized(req,env,async(_jwt,_keys,options)=>{
   assert.equal(options.audience,'aud');assert.equal(options.issuer,env.TEAM_DOMAIN);
   return {payload:{email:env.OWNER_EMAIL}};
 }),true);
});
