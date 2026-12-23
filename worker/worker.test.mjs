import {test} from "node:test";
import assert from "node:assert/strict";
import {DatabaseSync} from "node:sqlite";
import worker from "./worker.mjs";

const now = Date.parse("2026-12-21T06:00:00Z");
const minute = 60000;
const row = {day:1, number:1, date:"2026-12-21", start:"08:30",end:"10:05",
  subject:"Тест",teacher:"Иванов И. И.",room:"105",type:"Лекция",subgroup:null};

async function fixture(t, source = () => [row]) {
  const sqlite = new DatabaseSync(":memory:");
  const DB = {
    prepare(sql) {
      const statement = sqlite.prepare(sql);
      let params = [];
      return {
        bind(...args) {params=args; return this;},
        run() {return statement.run(...params);},
        all() {return {results:statement.all(...params)};}
      };
    },
    batch(items) {return items.map(q=>q.all());}
  };

  t.mock.method(Date,"now",()=>clock);
  t.after(()=>{sqlite.close();});
  let clock = now;
  const requests = [];
  const SOURCE = {async fetch(request) {
    assert.ok(request instanceof Request);
    const url = request.url;
    const u = new URL(url);
    requests.push(u);
    const week = u.searchParams.get("date");
    const rows = source(u.searchParams.get("group"),week);
    if (!Array.isArray(rows)) return rows;
    return Response.json(rows.map(r=>({...r,date:week})),{headers:{
      "X-Schedule-Fetched-At":new Date(clock).toISOString(),"X-Schedule-Stale":"false"}});
  }};
  async function run(m) {
    clock = now + m*minute;
    return worker.scheduled({scheduledTime:clock},{DB,SOURCE});
  }
  async function api(path, expected=200) {
    const res = await worker.fetch(new Request("https://test.invalid"+path),{DB,SOURCE});
    assert.equal(res.status,expected);
    return res.json();
  }
  await run(0);
  return {api,run,requests,sqlite,DB,SOURCE};
}

test("explicit groups, search, shared lecture, missing names and coverage",async t=>{
  const {api,requests}=await fixture(t,g=>[{...row,teacher:g==="56997"?"Иванов И.И.":"Иванов И И"},{...row,teacher:""}]);
  assert.equal(requests.length,6);
  assert.ok(requests.every(u=>u.searchParams.get("group")));
  const catalog=await api("/teachers?q=ИВАН");
  assert.equal(catalog.count,1);
  assert.equal(catalog.coverage.unnamed,3);
  assert.equal(catalog.coverage.complete,false);
  assert.equal(catalog.coverage.missing.length,44);
  const current=await api("/teacher/current?id=ивановии");
  assert.equal(current.lessons.length,1);
  assert.deepEqual(current.lessons[0].groups.sort(),["ИИ-63","ИСПВ-32","ИСПВ-42"]);
  assert.equal((await api("/teacher/next?id=ивановии")).coverage.expected,94);
});

test("separate subgroups and multiple teachers",async t=>{
  const {api}=await fixture(t,g=>[{...row,teacher:"Иванов И.И., Петров П.П.",subgroup:g==="56997"?"1":"2"}]);
  assert.equal((await api("/teachers")).count,2);
  assert.equal((await api("/teacher/today?id=петровпп")).lessons.length,2);
  assert.equal((await api("/teacher/tomorrow?id=петровпп")).lessons.length,0);
});

test("rotation covers current and following weeks, including Sunday rollover",async t=>{
  const {api,run}=await fixture(t);
  for(let m=1;m<96;m++) await run(m);
  assert.equal((await api("/sync/status")).coverage.complete,true);
  assert.equal((await api("/teacher/next?id=ивановии")).lessons[0].groups.length,47);
  const next=await api("/teacher/tomorrow?id=ивановии&date=2026-12-27");
  assert.equal(next.lessons[0].date,"2026-12-28");
});

test("failed refresh retains last week data, valid empty response replaces it",async t=>{
  let result=[row];
  const {api,run,sqlite}=await fixture(t,()=>result);
  t.mock.method(console,"warn",()=>{});
  result=new Response("",{status:502});
  await run(1);
  for(let m=2;m<33;m++) await run(m);
  assert.equal((await api("/teacher/week?id=ивановии")).lessons[0].groups.length,3);
  assert.equal((await api("/sync/status")).coverage.stale.length,3);
  result=[];
  for(let m=33;m<=64;m++) await run(m);
  assert.equal((await api("/teacher/week?id=ивановии")).lessons.length,0);
  sqlite.exec("UPDATE snapshots SET fetched=0");
  assert.equal((await api("/teachers",503)).error,"SYNC_PENDING");
});

test("input validation and student compatibility", async t=>{
  const {api,requests}=await fixture(t);
  await api("/teachers?date=2026-02-30",400);
  await api("/teacher/week",400);
  await api("/unknown",404);
  await api("/week?group=56999&subgroup=2");
  assert.equal(requests.at(-1).href,"https://arcotel-schedule.hoken0729.workers.dev/week?group=56999&subgroup=2");
});

test("identify the deployed service binding build",async t=>{
  const {api}=await fixture(t);
  const status=await api("/sync/status");
  assert.equal(status.version,"4.0.0-dev.3");
  assert.equal(status.source,"SOURCE");
  const res=await worker.fetch(new Request("https://test.invalid/sync/status"),{});
  assert.equal((await res.json()).error,"SOURCE_NOT_BOUND");
});

test("daytime cycles, no extra lesson updates and bounded requests",async t=>{
  const {run,api,requests,sqlite}=await fixture(t);
  sqlite.exec("CREATE TABLE edits(n INTEGER); CREATE TRIGGER observe AFTER UPDATE OF lessons ON snapshots BEGIN INSERT INTO edits VALUES(1); END");
  const counts=[];
  for(let m=1;m<=56;m++) {
    const before=requests.length;
    await run(m);
    counts.push(requests.length-before);
    if(m===14)assert.equal((await api('/sync/status')).coverage.available,47);
    if(m===29)assert.equal((await api('/sync/status?date=2026-12-28')).coverage.available,47);
  }
  assert.ok(Math.max(...counts)<=7);
  assert.equal((await api('/sync/status?date=2027-01-04')).coverage.available,47);
  assert.equal(sqlite.prepare("SELECT count(*) n FROM edits").get().n,0);
});

test("demand queue coalesces requests, caps work, and preserves earlier weeks",async t=>{
  const {api,requests,run,sqlite}=await fixture(t);
  const url='/teacher/week?id=ивановии&date=2027-02-02';
  const empty=await api(url);
  assert.equal(empty.state,'collecting');
  assert.equal(empty.weekStart,'2027-02-01');
  for(let i=0;i<10;i++)await api(url);
  assert.equal(sqlite.prepare("SELECT count(*) n FROM demand").get().n,1);
  assert.equal(requests.length,6);
  for(let m=1;m<=40;m++){
    const start=requests.length;
    await run(m);
    assert.ok(requests.length-start<=7);
  }
  const done=await api(url);
  assert.equal(done.state,'ready');
  assert.equal(done.lessons[0].groups.length,47);
  assert.equal(sqlite.prepare("SELECT count(*) n FROM demand").get().n,0);
  assert.equal((await api('/sync/status')).coverage.complete,true);
  await api('/teacher/week?id=x&date=2028-01-01',400);
});

test("week +2 without published lessons, archive rollover and quiet hours",async t=>{
  const {api,requests,run}=await fixture(t,(_,w)=>w==='2027-01-04'?[]:[row]);
  const url='/teacher/week?id=ивановии&date=2027-01-04';
  await api(url);
  for(let m=1;m<=40;m++)await run(m);
  assert.equal((await api(url)).state,'empty');
  const before=requests.length;
  await run(15*60);
  assert.ok(requests.length-before<=2);
  await run(7*24*60);
  const archive=await api('/teacher/week?id=ивановии&date=2026-12-21');
  assert.equal(archive.state,'archive');
  assert.equal(archive.lessons[0].groups.length,47);
  assert.equal((await api('/teacher/week?id=ивановии&date=2026-12-14')).state,'no_archive');
});

test("previews read snapshots without scheduling sync or enqueuing distant weeks", async t => {
  const {DB,SOURCE,sqlite,requests}=await fixture(t);
  const env={DB,SOURCE,PREVIEW_READ_ONLY:"1"};
  sqlite.exec("PRAGMA query_only=ON");
  const count=requests.length;
  await worker.scheduled({scheduledTime:now+minute},env);
  assert.equal(requests.length,count);
  for(const path of ["/teachers","/teacher/week?id=ивановии&date=2027-02-02"]){
    const res=await worker.fetch(new Request("https://test.invalid"+path),env);
    assert.equal(res.status,200);
    const data=await res.json();
    if(path==="/teachers") assert.ok(data.teachers.length);
    else assert.equal(data.state,"collecting");
  }
  assert.equal(sqlite.prepare("SELECT count(*) n FROM demand").get().n,0);
});

test("stats use resolved teacher only, skip previews, cron, lookup and private requests", async t=>{
  const {DB,SOURCE,run}=await fixture(t);
  const events=[], jobs=[], ctx={waitUntil:p=>jobs.push(p)};
  const env={DB,SOURCE,STATS:{record:e=>events.push(e)}};
  const get=(path,headers={},extra={})=>worker.fetch(new Request("https://test.invalid/"+path,
    {headers:{"CF-Connecting-IP":"192.0.2.1",...headers}}),{...env,...extra},ctx);
  const path="teacher/week?id=ивановии";
  await run(1);
  await get("teachers");
  await get("teacher/week?id=unknown");
  await get(path,{DNT:"1"});
  await get(path,{}, {PREVIEW_READ_ONLY:"1"});
  await get(path);
  await Promise.all(jobs);
  assert.deepEqual(events,[{ip:"192.0.2.1",category:"teacher",label:row.teacher}]);
  t.mock.method(console,'warn',()=>{});
  const result=await get(path,{}, {STATS:{record:()=>{throw Error("offline")}}});
  await Promise.all(jobs);
  assert.equal(result.status,200);
});
