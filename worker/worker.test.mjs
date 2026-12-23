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

  t.mock.method(Date,"now",()=>now);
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
  return {api,run,requests,sqlite};
}

test("explicit groups, search, shared lecture, missing names and coverage",async t=>{
  const {api,requests}=await fixture(t,g=>[{...row,teacher:g==="56997"?"Иванов И.И.":"Иванов И И"},{...row,teacher:""}]);
  assert.equal(requests.length,2);
  assert.ok(requests.every(u=>u.searchParams.get("group")));
  const catalog=await api("/teachers?q=ИВАН");
  assert.equal(catalog.count,1);
  assert.equal(catalog.coverage.unnamed,2);
  assert.equal(catalog.coverage.complete,false);
  assert.equal(catalog.coverage.missing.length,45);
  const current=await api("/teacher/current?id=ивановии");
  assert.equal(current.lessons.length,1);
  assert.deepEqual(current.lessons[0].groups.sort(),["ИИ-63","ИСПВ-32"]);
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
  assert.equal((await api("/teacher/week?id=ивановии")).lessons[0].groups.length,2);
  assert.equal((await api("/sync/status")).coverage.stale.length,2);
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
  assert.equal(status.version,"4.0.0-dev.2");
  assert.equal(status.source,"SOURCE");
  const res=await worker.fetch(new Request("https://test.invalid/sync/status"),{});
  assert.equal((await res.json()).error,"SOURCE_NOT_BOUND");
});
