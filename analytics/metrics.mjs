const DAY=86400000;
export const dateAt=ms=>new Date(ms+10800000).toISOString().slice(0,10);
const schema=[
  'CREATE TABLE IF NOT EXISTS visitors(day TEXT NOT NULL, token TEXT NOT NULL, PRIMARY KEY(day,token))',
  'CREATE TABLE IF NOT EXISTS totals(day TEXT NOT NULL, category TEXT NOT NULL, label TEXT NOT NULL, hits INTEGER NOT NULL, PRIMARY KEY(day,category,label))'
];
let ready;
async function setup(db){
  if(ready===db) return;
  await db.batch(schema.map(sql=>db.prepare(sql)));
  ready=db;
}
export async function collect(env,{ip,category,label},now=Date.now()){
  const db=env.STATS_DB;
  if(!db || !env.STATS_KEY || env.STATS_KEY.length<32 || !['group','teacher'].includes(category)) return;
  if(typeof label!=='string'|| !label.trim() || label.length>120 || typeof ip!=='string'|| !/^[a-f0-9:.]{3,45}$/i.test(ip)) return;
  const enc=new TextEncoder();
  const key=await crypto.subtle.importKey('raw',enc.encode(env.STATS_KEY),{name:'HMAC',hash:'SHA-256'},false,['sign']);
  const digest=await crypto.subtle.sign('HMAC',key,enc.encode(ip));
  const token=btoa(String.fromCharCode(...new Uint8Array(digest,0,16)));
  const day=dateAt(now);
  await setup(db);
  await db.batch([
    db.prepare('INSERT OR IGNORE INTO visitors(day,token) VALUES (?,?)').bind(day,token),
    db.prepare('INSERT INTO totals(day,category,label,hits) VALUES (?,?,?,1) ON CONFLICT(day,category,label) DO UPDATE SET hits=hits+1').bind(day,category,label.trim())
  ]);
}
export async function cleanup(db,now=Date.now()){
  await setup(db);
  const cutoff=dateAt(now-29*DAY);
  await db.batch(['visitors','totals'].map(t=>db.prepare('DELETE FROM '+t+' WHERE day < ?').bind(cutoff)));
}
export async function report(db,now=Date.now()){
  await setup(db);
  const dates=Array.from({length:30},(_,i)=>dateAt(now-(29-i)*DAY));
  const [daily,unique,...ranks]=await db.batch([
    db.prepare('SELECT day,count(*) n FROM visitors WHERE day BETWEEN ? AND ? GROUP BY day').bind(dates[0],dates[29]),
    db.prepare('SELECT count(DISTINCT token) month,count(DISTINCT CASE WHEN day>=? THEN token END) week FROM visitors WHERE day BETWEEN ? AND ?').bind(dates[23],dates[0],dates[29]),
    ...[1,7,30].map(days=>db.prepare('SELECT category,label,sum(hits) n FROM totals WHERE day BETWEEN ? AND ? GROUP BY category,label ORDER BY n DESC,label').bind(dates[30-days],dates[29]))
  ]);
  const series=dates.map(day=>({day,n:daily.results.find(row=>row.day===day)?.n??0}));
  return {series,unique:[series[29].n,unique.results[0].week,unique.results[0].month],ranks:ranks.map(r=>r.results)};
}
