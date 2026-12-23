import {Miniflare,convertV4MiniflareOptions} from "miniflare";
import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
const mf=new Miniflare(convertV4MiniflareOptions({workers:[
 {name:"stats",modules:true,script:readFileSync("dist/index.js","utf8"),compatibilityDate:"2026-12-01",
  d1Databases:["STATS_DB"],bindings:{STATS_KEY:"x".repeat(32)}},
 {name:"caller",modules:true,compatibilityDate:"2026-12-01", serviceBindings:{STATS:"stats"},
  script:`export default {async fetch(r,env){await env.STATS.record({ip:"192.0.2.1",label:"ИСС-62",category:"group"});return new Response("OK")}}`}
]}));
try{
 const res=await mf.dispatchFetch('https://stats.invalid/');
 assert.equal(res.status,403);
 assert.equal((await mf.dispatchFetch('https://stats.invalid/record',{method:"POST"})).status,403);
 const caller=await mf.getWorker("caller");
 for(let i=0;i<2;i++)assert.equal((await caller.fetch("https://example.org")).status,200);
 const db=await mf.getD1Database("STATS_DB","stats");
 assert.equal(await db.prepare("SELECT hits FROM totals").first("hits"),2);
 assert.equal(await db.prepare("SELECT COUNT(*) AS n FROM visitors").first("n"),1);
 console.log('RPC, D1 and default HTTP deny OK');
}finally{await mf.dispose()}
