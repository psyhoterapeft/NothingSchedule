// Exercise the generated Scriptable bundle with in-memory iOS adapters.
const assert=require('node:assert/strict');
const fs=require('node:fs');
const code=fs.readFileSync(__dirname+'/widgets/NothingSchedule.js','utf8');
const AsyncFunction=Object.getPrototypeOf(async()=>{}).constructor;
const C=require('./core.js');
const cache=new Map();
const local={
 documentsDirectory:()=>'/',
 joinPath:(a,b)=>a+'/'+b,
 fileExists:()=>true,
 readString:k=>cache.get(k),
 writeString:(k,v)=>cache.set(k,v)
};
async function run(widgetFamily,teacher,offline){
 const strings=[];
 const args={
  FileManager:{local:()=>local},config:{runsInWidget:true,widgetFamily},
  args:{widgetParameter:teacher?'':'56999:1'},
  Script:{setWidget(){},complete(){}},
  ListWidget:class{setPadding(){} addSpacer(){} addText(t){strings.push(t);return {}}},
  Color:class{},Font:{systemFont(){},boldSystemFont(){}},
  Request:class{
   constructor(url){this.url=new URL(url);this.response={statusCode:200,headers:{}}}
   async loadJSON(){
    if(offline)throw Error('offline');
    const week=this.url.searchParams.get('date');
    const lessons=[{date:C.add(week,6),subject:'Тест',start:'21:00',end:'22:35',room:'305'}];
    if(!teacher)return lessons;
    return {weekStart:week,id:'тест',coverage:{complete:true},lessons:lessons.map(l=>({...l,groups:['ИСС-62']}))};
   }
  }
 };
 await new AsyncFunction(...Object.keys(args),code)(...Object.values(args));
 assert.ok(strings.some(s=>s.includes('305')));
 assert.equal(strings.some(s=>s.includes('ИСС-62')),teacher);
 if(offline)assert.ok(strings.some(s=>s.includes('Кэш')));
}
(async()=>{
 local.writeString('//nothing-schedule-v1/settings.json',JSON.stringify({name:'Тест',id:'teacher:тест',sub:''}));
 for(const family of ['small','medium','large']){
  for(const teacher of [true,false]){
   await run(family,teacher,false);
   await run(family,teacher,true);
  }
 }
 console.log('12 Scriptable profile/cache checks passed');
})().catch(error=>{console.error(error);process.exitCode=1});
