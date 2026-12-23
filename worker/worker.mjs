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
  await db.prepare(`INSERT INTO snapshots(week,gid,attempted,fetched,failed,lessons,unnamed)
    VALUES(?,?,?,?,?,?,?) ON CONFLICT(week,gid) DO UPDATE SET
    attempted=excluded.attempted,failed=excluded.failed,fetched=excluded.fetched,
    lessons=excluded.lessons,unnamed=excluded.unnamed
    WHERE attempted < excluded.attempted AND (fetched IS NULL OR fetched <= excluded.fetched)`)
    .bind(week, gid, now, data.fetched, data.failed, JSON.stringify(data.lessons), data.unnamed).run();
}

async function sync(db, now, get = fetch) {
  await db.prepare(schema).run();
  const current = monday(dayAt(now));
  const minute = Math.floor(now / 60000);
  if (minute % 60 === 0) await db.prepare("DELETE FROM snapshots WHERE week < ?").bind(current).run();
  const week = minute % 4 === 3 ? shift(current, 7) : current;
  const {results} = await db.prepare("SELECT gid,attempted FROM snapshots WHERE week=?").bind(week).all();
  const attempts = new Map(results.map(r => [r.gid, r.attempted]));
  const batch = [...groups.keys()].sort((a,b) => (attempts.get(a) || 0) - (attempts.get(b) || 0)).slice(0,2);
  await Promise.all(batch.map(gid => refresh(db, week, gid, now, get)));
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

async function serve(request, db, now = Date.now(), get = fetch) {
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
  if (![monday(today), future].includes(week)) return reply({error:"WEEK_OUT_OF_RANGE"},400);
  const end = next ? future : week;
  const id = key(u.searchParams.get("id") ?? "");
  if (path.startsWith("/teacher/") && !id) return reply({error:"ID_REQUIRED"},400);
  const catalog = path === "/teachers";
  const status = path === "/sync/status";
  const queries = [db.prepare("SELECT week,gid,fetched,failed,unnamed FROM snapshots WHERE week BETWEEN ? AND ?")
    .bind(week,end)];
  if (!status) {
    const select = catalog
      ? "SELECT DISTINCT s.gid, json_extract(j.value,'$.id') AS id, json_extract(j.value,'$.teacher') AS name"
      : "SELECT s.gid, j.value";
    const sql = select + " FROM snapshots s, json_each(s.lessons) j WHERE s.week BETWEEN ? AND ? AND s.fetched >= ?";
    const args = [week,end,now - 24 * HOUR];
    queries.push(catalog ? db.prepare(sql).bind(...args)
      : db.prepare(sql + " AND json_extract(j.value,'$.id')=?").bind(...args,id));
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
  let unnamed = 0;
  for (const start of new Set([week,end])) {
    for (const [gid, name] of groups) {
      const row = state.get(start + gid);
      if (!row?.fetched || now - row.fetched > 24 * HOUR) {
        missing.push({week:start,group:name});
        continue;
      }
      times.push(row.fetched);
      unnamed += row.unnamed;
      if (row.failed || now - row.fetched > (start === future ? 3 : 1) * HOUR)
        stale.push({week:start,group:name});
    }
  }
  const coverage = {complete: !missing.length && !stale.length, available: times.length,
    expected: times.length + missing.length, missing, stale, unnamed,
    oldest: times.length ? new Date(Math.min(...times)).toISOString() : null};
  const base = {weekStart:week, coverage};
  if (status) return reply({...base,version:"4.0.0-dev.2",source:"SOURCE"});
  if (!times.length) return reply({...base,error:"SYNC_PENDING"},503);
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
  return reply({...base,id,lessons});
}

function source(env) {
  return (url, init) => env.SOURCE.fetch(new Request(url, init));
}

export default {
  async fetch(request, env) {
    if (!env.SOURCE) return reply({error:"SOURCE_NOT_BOUND"},503);
    try { return await serve(request,env.DB,Date.now(),source(env)); }
    catch (e) {
      console.error(e.message);
      return reply({error:"SOURCE_OR_DB_UNAVAILABLE"},503);
    }
  },
  async scheduled(event, env) {
    if (!env.SOURCE) throw Error("Bind SOURCE to arcotel-schedule");
    await sync(env.DB, event.scheduledTime,source(env));
  }
};
