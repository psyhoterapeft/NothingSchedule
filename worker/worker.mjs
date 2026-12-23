// Independent teacher API. Source is the public student Worker, never the staff portal.
const ORIGIN = "https://arcotel-schedule.hoken0729.workers.dev";
const STUDENT = new Set(["/", "/health", "/groups", "/week", "/today", "/tomorrow", "/current", "/next"]);
const TEACHER = new Set(["/teachers", "/teacher/week", "/teacher/today", "/teacher/tomorrow",
  "/teacher/current", "/teacher/next", "/sync/status"]);
const HOUR = 3600000;
const dayAt = ms => new Date(ms + 3 * HOUR).toISOString().slice(0, 10);
const shift = (date, n) => new Date(Date.parse(date) + n * 86400000).toISOString().slice(0, 10);
const monday = date => shift(date, -((new Date(date).getUTCDay() + 6) % 7));
const stamp = (date, time) => Date.parse(date + "T" + time + ":00+03:00");
const key = name => name.normalize("NFC").toLowerCase().replace(/[.\s]+/gu, "");
const groups = new Map(
[["56997","ИИ-63"],["55718","ИСПВ-32"],["55958","ИСПВ-42"],["56745","ИСПВ-52"],["55716","ИСПП-31"],["55720","ИСПП-34"],["55957","ИСПП-41"],["56507","ИСПП-43"],["55959","ИСПП-45"],["56746","ИСПП-51"],["56750","ИСПП-55"],["55393","ИСС-21"],["55395","ИСС-22"],["55723","ИСС-31"],["55724","ИСС-32"],["55964","ИСС-41"],["55965","ИСС-45"],["56747","ИСС-51"],["56748","ИСС-52"],["56998","ИСС-61"],["56999","ИСС-62"],["57000","ИСС-64"],["55714","КСК-31"],["55955","КСК-41"],["56749","КСК-51"],["56992","КСК-61"],["55721","ОИБ-31"],["55961","ОИБ-41"],["56751","ОИБ-51"],["57001","ОИБ-61"],["55960","П-41"],["55722","РМТ-31"],["55962","РМТ-41"],["55963","РМТ-45"],["56752","РМТ-51"],["56753","РМТ-52"],["57002","РМТ-61"],["57003","РМТ-62"],["56995","РПО-61"],["56996","РПО-62"],["57004","РПО-65"],["55715","ССА-31"],["55956","ССА-41"],["56754","ССА-51"],["56755","ССА-55"],["56993","ССА-61"],["56994","ССА-65"]]
);
const schema = `CREATE TABLE IF NOT EXISTS snapshots (
  week TEXT NOT NULL, gid TEXT NOT NULL, attempted INTEGER NOT NULL,
  fetched INTEGER, failed INTEGER NOT NULL, lessons TEXT NOT NULL DEFAULT '[]',
  unnamed INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (week,gid)
)`;

// Match only unambiguous surname + two initials. Keep unknown formats intact.
function names(raw) {
  const clean = raw.replace(/\s+/gu, " ").trim();
  if (!clean || /^[-–—]+$/.test(clean)) return [];
  const parts = clean.match(/[\p{L}’'-]+\s+\p{L}\s*\.\s*\p{L}\s*\./gu);
  if (parts?.length && !parts.reduce((s, p) => s.replace(p, ""), clean).replace(/[\s,;/]+/g, ""))
    return [...new Set(parts)];
  return clean.split(/\s*[;\n]+\s*/).filter(Boolean);
}

function prepare(rows, week) {
  if (!Array.isArray(rows)) throw Error("Invalid week");
  const lessons = [];
  let unnamed = 0;
  for (const row of rows) {
    if (typeof row.teacher !== "string" || !row.subject || !Number.isInteger(row.day) ||
        row.day < 1 || row.day > 7 || row.date !== shift(week, row.day - 1))
      throw Error("Unexpected lesson");
    const teachers = names(row.teacher).filter(t => key(t));
    if (!teachers.length) unnamed++;
    for (const teacher of teachers) lessons.push({...row, teacher, id: key(teacher)});
  }
  return {lessons, unnamed};
}

async function refresh(db, week, gid, now, get) {
  let data;
  try {
    const res = await get(ORIGIN + "/week?group=" + gid + "&date=" + week,
      {signal: AbortSignal.timeout(16000)});
    if (!res.ok) throw Error("Upstream HTTP " + res.status);
    const fetched = Date.parse(res.headers.get("X-Schedule-Fetched-At"));
    if (!Number.isFinite(fetched) || fetched > now + 60000) throw Error("Bad timestamp");
    const failed = Number(res.headers.get("X-Schedule-Stale") !== "false");
    data = {fetched, failed, ...prepare(await res.json(), week)};
  } catch (error) {
    console.warn("Sync failed", week, gid, error.message);
    await db.prepare(`INSERT INTO snapshots(week,gid,attempted,failed) VALUES(?,?,?,1)
      ON CONFLICT(week,gid) DO UPDATE SET attempted=excluded.attempted,failed=1
      WHERE attempted < excluded.attempted`).bind(week, gid, now).run();
    return;
  }
  // Only update freshness metadata if the actual timetable is unchanged.
  const body = JSON.stringify(data.lessons);
  const updated = await db.prepare(`UPDATE snapshots SET attempted=?,fetched=?,failed=?,unnamed=?
    WHERE week=? AND gid=? AND attempted<? AND fetched<=? AND lessons=?`)
    .bind(now,data.fetched,data.failed,data.unnamed,week,gid,now,data.fetched,body).run();
  if ((updated.meta?.changes ?? updated.changes) > 0) return;
  await db.prepare(`INSERT INTO snapshots(week,gid,attempted,fetched,failed,lessons,unnamed)
    VALUES(?,?,?,?,?,?,?) ON CONFLICT(week,gid) DO UPDATE SET
    attempted=excluded.attempted,failed=excluded.failed,fetched=excluded.fetched,
    lessons=excluded.lessons,unnamed=excluded.unnamed
    WHERE attempted < excluded.attempted AND (fetched IS NULL OR fetched <= excluded.fetched)`)
    .bind(week, gid, now, data.fetched, data.failed, body, data.unnamed).run();
}

const queueSchema = "CREATE TABLE IF NOT EXISTS demand(week TEXT PRIMARY KEY, requested INTEGER NOT NULL)";
const groupIds = JSON.stringify([...groups.keys()]);
const MIN = 60000;
const offsetWeek = (start,n) => shift(start,n*7);
const weekNumber = (start,week) => (Date.parse(week)-Date.parse(start))/(7*86400000);
const MAX_WEEKS = 52;

// Return only the oldest slots to JS, including groups with no D1 record yet.
function oldest(db, week, count, cutoff) {
  return db.prepare(`SELECT g.value AS gid FROM json_each(?) g
    LEFT JOIN snapshots s ON s.week=? AND s.gid=g.value
    WHERE s.attempted IS NULL OR s.attempted<?
    ORDER BY s.attempted,g.key LIMIT ?`).bind(groupIds,week,cutoff,count);
}

async function sync(db, now, get = fetch) {
  await db.batch([db.prepare(schema),db.prepare(queueSchema)]);
  const current = monday(dayAt(now));
  const minute = Math.floor(now / MIN);
  const hour = (Math.floor(now / HOUR) + 3) % 24;
  const night = hour < 6;
  if (minute % 60 === 0) {
    await db.batch([
      db.prepare("DELETE FROM snapshots WHERE week < ?").bind(offsetWeek(current,-MAX_WEEKS)),
      db.prepare("DELETE FROM demand WHERE week < ?").bind(offsetWeek(current,2))
    ]);
  }

  // Fixed budget: opening a date never triggers a synchronous fan-out to the college.
  const plan = new Map();
  function add(n, count, age) {
    if (count) plan.set(offsetWeek(current,n), {count, cutoff:now-age*MIN});
  }
  if (night) {
    if (minute%2===0) add(0,1,55);
    else if (minute%4===1) add(1,1,120);
  } else {
    add(0,minute%3===2 ? 4 : 3,10);
    add(1,minute%3===2 ? 1 : 2,24);
  }
  const regularSlots = plan.size;
  // 47 groups / 3 hours and 47 groups / 12 hours, with headroom for missed ticks.
  if (minute%3===0) add(2,1,150);
  else if (minute%15===1) add(3,1,660);
  else if (minute%15===2) add(4,1,660);

  const queue = await db.prepare("SELECT week,requested FROM demand WHERE week>=? ORDER BY requested,week LIMIT 1")
    .bind(offsetWeek(current,2)).all();
  const job = queue.results[0];
  if (job) {
    const count = (night ? 1 : 2) - (plan.size - regularSlots);
    const prior = plan.get(job.week);
    if (count || prior) plan.set(job.week, {
      count: count + (prior?.count || 0),
      cutoff: job.requested - HOUR
    });
  } else if (!night && plan.size === regularSlots) {
    // Bootstrap week +2 promptly, then fall back to the regular three-hour sweep.
    add(2,1,24*60);
  }
  if (!plan.size) return;
  const weeks=[...plan.keys()];
  const results=await db.batch(weeks.map(w=>{
    const {count,cutoff}=plan.get(w);
    return oldest(db,w,count,cutoff);
  }));
  const tasks=[];
  for (const [i,week] of weeks.entries()) {
    const rows=results[i].results;
    if (week===job?.week && !rows.length)
      await db.prepare("DELETE FROM demand WHERE week=? AND requested=?").bind(week,job.requested).run();
    for (const {gid} of rows) tasks.push([week,gid]);
  }
  // No more than three simultaneous service requests, even on a cold start.
  async function drain() {
    while (tasks.length) {
      const [week,gid]=tasks.shift();
      await refresh(db,week,gid,now,get);
    }
  }
  await Promise.all([drain(),drain(),drain()]);
}

function merge(rows) {
  const slots = new Map();
  for (const {gid, value} of rows) {
    if (!groups.has(gid)) continue;
    const r = JSON.parse(value);
    const signature = JSON.stringify([r.date,r.start,r.end,r.number,r.subject,r.room,r.type,r.subgroup,r.id,
      r.start && r.end && r.room ? null : gid]);
    if (!slots.has(signature)) slots.set(signature, {...r, groups: []});
    const names = slots.get(signature).groups;
    if (!names.includes(groups.get(gid))) names.push(groups.get(gid));
  }
  return [...slots.values()].sort((a,b) => a.date.localeCompare(b.date) ||
    (a.start || "99:99").localeCompare(b.start || "99:99"));
}

function reply(body, status = 200) {
  const headers = {"Access-Control-Allow-Origin":"*", "Cache-Control":"no-store",
    "Access-Control-Allow-Methods":"GET, OPTIONS", "Access-Control-Allow-Headers":"Content-Type",
    "Access-Control-Expose-Headers":"X-Schedule-Stale, X-Schedule-Fetched-At"};
  if (body.coverage) {
    headers["X-Schedule-Stale"] = String(!body.coverage.complete);
    if (body.coverage.oldest) headers["X-Schedule-Fetched-At"] = body.coverage.oldest;
  }
  return Response.json(body, {status, headers});
}

async function serve(request, db, now = Date.now(), get = fetch, readOnly = false, onWeek = null) {
  const u = new URL(request.url);
  const path = u.pathname.replace(/\/+$/, "") || "/";
  if (request.method === "OPTIONS") return reply({});
  if (request.method !== "GET") return reply({error:"METHOD"},405);
  if (u.origin === ORIGIN) return reply({error:"USE_SEPARATE_WORKER"},503);
  if (STUDENT.has(path)) return get(ORIGIN + path + u.search);
  if (!TEACHER.has(path)) return reply({error:"NOT_FOUND"},404);
  if (!db) return reply({error:"DB_NOT_BOUND"},503);
  const today = dayAt(now);
  const date = u.searchParams.get("date") ?? today;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !Number.isFinite(Date.parse(date)) || shift(date,0) !== date)
    return reply({error:"BAD_DATE"},400);
  const next = path === "/teacher/next";
  const current = path === "/teacher/current";
  if ((current || next) && date !== today) return reply({error:"TODAY_ONLY"},400);
  const target = path === "/teacher/tomorrow" ? shift(date,1) : date;
  const week = monday(target);
  const future = shift(monday(today),7);
  const offset = weekNumber(monday(today),week);
  const archived = offset < 0;
  if (Math.abs(offset)>MAX_WEEKS) return reply({error:"WEEK_OUT_OF_RANGE"},400);
  const end = next ? future : week;
  const id = key(u.searchParams.get("id") ?? "");
  if (path.startsWith("/teacher/") && !id) return reply({error:"ID_REQUIRED"},400);
  const catalog = path === "/teachers";
  const status = path === "/sync/status";
  const cutoff = archived ? 1 : now - 24 * HOUR;
  const queries = [db.prepare("SELECT week,gid,fetched,failed,unnamed,lessons!='[]' OR unnamed>0 AS published FROM snapshots WHERE week BETWEEN ? AND ?")
    .bind(week,end)];
  if (!status) {
    const select = catalog
      ? "SELECT DISTINCT s.gid, json_extract(j.value,'$.id') AS id, json_extract(j.value,'$.teacher') AS name"
      : "SELECT s.gid, j.value";
    const sql = select + " FROM snapshots s, json_each(s.lessons) j WHERE s.week BETWEEN ? AND ? AND s.fetched >= ?";
    const args = [week,end,cutoff];
    queries.push(catalog ? db.prepare(sql).bind(...args)
      : db.prepare(sql + " AND instr(s.lessons,?)>0 AND json_extract(j.value,'$.id')=?").bind(...args,JSON.stringify(id),id));
  }
  let results;
  try {
    results = await db.batch(queries);
  } catch (error) {
    if (!/no such table: (?:main\.)?snapshots/i.test(error.message)) throw error;
    return reply({error:"SYNC_PENDING"},503);
  }
  const [meta, data] = results;
  const state = new Map(meta.results.map(r => [r.week + r.gid,r]));
  const missing = [], stale = [], times = [];
  let unnamed = 0, publishedGroups = 0;
  for (const start of new Set([week,end])) {
    for (const [gid, name] of groups) {
      const row = state.get(start + gid);
      if (!row?.fetched || row.fetched < cutoff) {
        missing.push({week:start,group:name});
        continue;
      }
      times.push(row.fetched);
      unnamed += row.unnamed;
      if (row.published) publishedGroups++;
      const age = offset>=3 ? 16 : offset===2 ? 5 : start===future ? 4 : 2;
      if (row.failed || (!archived && now - row.fetched > age * HOUR))
        stale.push({week:start,group:name});
    }
  }
  const coverage = {complete: !missing.length && !stale.length, available: times.length,
    expected: times.length + missing.length, missing, stale, unnamed,
    publishedGroups, latest: times.length ? new Date(Math.max(...times)).toISOString() : null,
    oldest: times.length ? new Date(Math.min(...times)).toISOString() : null};
  const stateName = archived ? (times.length ? "archive" : "no_archive") :
    missing.length ? "collecting" : stale.length ? "stale" : publishedGroups ? "ready" : "empty";
  const base = {weekStart:week, coverage, state:stateName};
  if (!readOnly && !status && offset>=2 && (missing.length || stale.length)) {
    await db.prepare("INSERT OR IGNORE INTO demand(week,requested) VALUES(?,?)").bind(week,now).run();
  }
  if (status) return reply({...base,version:"4.0.0-dev.3",source:"SOURCE"});
  if (!times.length && offset>=0 && offset<2) return reply({...base,error:"SYNC_PENDING"},503);
  if (catalog) {
    const q = key(u.searchParams.get("q") || "");
    const unique = new Map();
    for (const r of data.results) if (groups.has(r.gid) && r.id.includes(q))
      unique.set(r.id,{id:r.id,name:r.name});
    const teachers = [...unique.values()].sort((a,b) => a.name.localeCompare(b.name,"ru"));
    return reply({...base,count:teachers.length,teachers});
  }
  let lessons = merge(data.results);
  if (next || current) {
    lessons = lessons.filter(l => l.start && l.end && (next ? stamp(l.date,l.start) > now :
      stamp(l.date,l.start) <= now && now < stamp(l.date,l.end)));
    if (next && lessons.length)
      lessons = lessons.filter(l => l.date === lessons[0].date && l.start === lessons[0].start);
  } else if (path !== "/teacher/week") lessons = lessons.filter(l => l.date === target);
  if (path === "/teacher/week" && lessons.length && !readOnly) onWeek?.(lessons[0].teacher);
  return reply({...base,id,lessons});
}

function source(env) {
  return (url, init) => {
    const req = new Request(url, init);
    req.headers.set("X-NS-Internal","1");
    return env.SOURCE.fetch(req);
  };
}

export default {
  async fetch(request, env, ctx) {
    if (!env.SOURCE) return reply({error:"SOURCE_NOT_BOUND"},503);
    const onWeek = label => {
      const ip=request.headers.get("CF-Connecting-IP");
      if (!ip || !env.STATS || !ctx || request.headers.has("X-NS-Internal") ||
          request.headers.get("DNT")==="1" || request.headers.get("Sec-GPC")==="1") return;
      ctx.waitUntil(Promise.resolve().then(()=>env.STATS.record({category:"teacher",label,ip}))
        .catch(()=>console.warn("STATS_UNAVAILABLE")));
    };
    try { return await serve(request,env.DB,Date.now(),source(env),env.PREVIEW_READ_ONLY==="1",onWeek); }
    catch (e) {
      console.error(e.message);
      return reply({error:"SOURCE_OR_DB_UNAVAILABLE"},503);
    }
  },
  async scheduled(event, env) {
    if (env.PREVIEW_READ_ONLY==="1") return;
    if (!env.SOURCE) throw Error("Bind SOURCE to arcotel-schedule");
    await sync(env.DB, event.scheduledTime,source(env));
  }
};
