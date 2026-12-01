const fs=require('node:fs'),path=require('node:path');
const core=fs.readFileSync(path.join(__dirname,'core.js'),'utf8').replace(/^if\(typeof module!==.*$/m,'');
const widget=fs.readFileSync(path.join(__dirname,'widget-source.js'),'utf8').replace('(async()=>{','await (async()=>{');
fs.writeFileSync(path.join(__dirname,'widgets','NothingSchedule.js'),core+'\n'+widget,'utf8');
