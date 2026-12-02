const fs=require('node:fs'),path=require('node:path');
const root=path.join(__dirname,'..'), aliases=JSON.parse(fs.readFileSync(path.join(__dirname,'subject-aliases.json'),'utf8'));
const quote=JSON.stringify;
const kotlin=`// Generated from docs/subject-aliases.json by docs/generate-subjects.cjs.
package ru.romas.nothingschedule

object SubjectNames {
    private val aliases = mapOf(
`+aliases.map(([full,short,compact])=>'        '+quote(full.toLowerCase())+' to ('+quote(short)+' to '+quote(compact)+')').join(',\n')+`
    )
    private val suffix = Regex("((?:\\\\s*\\\\(\\\\s*\\\\d+(?:\\\\s*[,/]\\\\s*\\\\d+)*\\\\s*\\\\))+)$")
    private val whitespace = Regex("\\\\s+")
    @JvmStatic fun display(subject: String, compact: Boolean = false): String {
        val clean = subject.trim()
        val ending = suffix.find(clean)
        val base = (if (ending == null) clean else clean.substring(0, ending.range.first))
            .trim().trimEnd('.').trim().replace(whitespace, " ").lowercase(Schedule.RU).replace('ё', 'е')
        val alias = aliases[base] ?: return subject
        val label = if (compact) alias.second else alias.first
        return label + if (ending == null) "" else " " + ending.value.trim()
    }
}
`;
const kotlinPath=path.join(root,'app/src/main/java/ru/romas/nothingschedule/SubjectNames.kt');
fs.writeFileSync(kotlinPath,kotlin.replace(/ё(?=[^\n]* to \()/g,'е'),'utf8');
const corePath=path.join(__dirname,'core.js');
let core=fs.readFileSync(corePath,'utf8');
const js=' // BEGIN GENERATED SUBJECTS\n const subjectAliases = new Map('+JSON.stringify(aliases.map(([f,s,c])=>[f.toLowerCase().replace(/ё/g,'е'),[s,c]]))+');\n'+String.raw` const subjectSuffix = /((?:\s*\(\s*\d+(?:\s*[,/]\s*\d+)*\s*\))+)$/
 function subjectName(subject,compact=false) {
  const clean=subject.trim(), ending=clean.match(subjectSuffix);
  const base=(ending?clean.slice(0,ending.index):clean).trim().replace(/\.+$/,'').trim().replace(/\s+/g,' ').toLowerCase().replace(/ё/g,'е');
  const alias=subjectAliases.get(base);
  return alias?alias[compact?1:0]+(ending?' '+ending[0].trim():''):subject;
 }
`+' // END GENERATED SUBJECTS\n';
if(core.includes('// BEGIN GENERATED SUBJECTS'))core=core.replace(/ \/\/ BEGIN GENERATED SUBJECTS[\s\S]*? \/\/ END GENERATED SUBJECTS\n/,()=>js);
else core=core.replace(' return {API,',js+' return {subjectName,API,');
fs.writeFileSync(corePath,core,'utf8');
