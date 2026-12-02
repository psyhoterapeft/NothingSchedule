const assert=require('node:assert/strict'), fs=require('node:fs'), C=require('./core.js');
const aliases=require('./subject-aliases.json');
for(const [full,short,compact] of aliases){
 assert.equal(C.subjectName(full),short);
 assert.equal(C.subjectName(full,true),compact);
 assert.equal(C.subjectName(full.toUpperCase()+' . (1,2)',true),compact+' (1,2)');
}
assert.equal(C.subjectName('Математика',true),'Математика');
assert.equal(C.subjectName('Неизвестный предмет (2)',true),'Неизвестный предмет (2)');
assert.equal(C.subjectName('ФИЗИЧЕСКАЯ  КУЛЬТУРА. (1 / 2)',true),'Физкультура (1 / 2)');
assert.equal(C.subjectName('Иностранный язык (1) (2)',true),'Ин. язык (1) (2)');
assert.ok(fs.readFileSync(__dirname+'/widgets/NothingSchedule.js','utf8').includes('const subjectAliases'));
console.log(aliases.length+' aliases verified across display styles, casing and subgroup suffixes');
