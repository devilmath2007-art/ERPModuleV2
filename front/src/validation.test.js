import test from 'node:test';
import assert from 'node:assert/strict';
import { employeeErrors, scoreErrors, queryErrors, validDate, displayScoreDate, formatThreshold, belowScoreGroups, formattedNumberCaret, deleteNumberSeparator } from './validation.js';

test('employee rules retain byte, optional, money, date and department validation', () => {
  const valid={empno:'9999',ename:'TEST',job:'',mgr:'',hiredate:'',sal:'',comm:'',deptno:'10'};
  assert.deepEqual(employeeErrors(valid),{});
  for(const [field,value] of [['empno','1.5'],['empno','10000'],['ename','가나다라'],['ename',''],['job','가나다라'],['mgr','0'],['sal','-1'],['comm','1.001'],['hiredate','2026-02-30T12:00'],['deptno','']])
    assert.ok(employeeErrors({...valid,[field]:value})[field],`${field}: ${value}`);
  assert.deepEqual(employeeErrors({...valid,sal:'99999.99',comm:'1.000',hiredate:'0001-01-01T00:00:00'}),{});
});
test('scores accept integer boundaries and retain name/date rules',()=>{
  const valid={name:'A',point:'0',scoreDate:'2026-11-04T12:00:00'};
  assert.deepEqual(scoreErrors(valid),{});
  assert.deepEqual(scoreErrors({...valid,point:'1000000000'}),{});
  for(const point of ['1.5','-1','1000000001','abc','1e3','']) assert.ok(scoreErrors({...valid,point}).point);
  assert.ok(scoreErrors({...valid,name:'가'.repeat(17)}).name);
  assert.ok(scoreErrors({...valid,scoreDate:'2026-02-30T12:00:00'}).scoreDate);
  assert.ok(scoreErrors({...valid,scoreDate:''}).scoreDate);
});
test('calendar checks handle leap years, year limits and inverted searches',()=>{
  assert.equal(validDate('2024-02-29'),true);assert.equal(validDate('2026-02-29'),false);
  assert.equal(validDate('0000-01-01'),false);assert.equal(validDate('9999-12-31T23:59:59',true),true);
  assert.equal(validDate('2026-11-04T24:00',true),false);
  assert.ok(queryErrors({start:'2026-11-05',end:'2026-11-04'}).start);
  assert.ok(queryErrors({threshold:'-1'}).threshold);
  assert.deepEqual(queryErrors({start:'2026-11-04',end:'2026-11-04',threshold:'0'}),{});
});
test('score date display hides seconds without altering the original value',()=>{
  const original='2026-10-30T14:25:37';
  assert.equal(displayScoreDate(original),'2026-10-30 14:25');assert.equal(original,'2026-10-30T14:25:37');
  assert.equal(displayScoreDate(null),'');
});
test('threshold separators preserve decimals and invalid values still fail validation',()=>{
  assert.equal(formatThreshold('1234567.25'),'1,234,567.25');
  assert.equal(formatThreshold('1,234.50'),'1,234.50');assert.equal(formatThreshold('0'),'0');
  assert.equal(formatThreshold(''),'');assert.ok(queryErrors({threshold:formatThreshold('12a')}).threshold);
});
test('individual below records are grouped by exact name and sorted without changing source rows',()=>{
  const rows=[{no:3,name:'B',point:2,scoreDate:'2026-11-03T14:00:00'},
    {no:2,name:'A',point:8,scoreDate:'2026-11-02T14:00:00'},
    {no:1,name:'A',point:1,scoreDate:'2026-11-01T14:00:00'},
    {no:4,name:'A',point:10,scoreDate:'2026-11-04T14:00:00'},
    {no:5,name:'C',point:null,scoreDate:null}];
  const groups=belowScoreGroups(rows,null,{basis:'point',threshold:'10'});
  assert.deepEqual(groups.map(g=>g.name),['A','B']);assert.deepEqual(groups[0].records.map(r=>r.no),[1,2]);
  assert.equal(groups.reduce((count,g)=>count+g.records.length,0),3);assert.deepEqual(rows.map(r=>r.no),[3,2,1,4,5]);
  assert.deepEqual(belowScoreGroups(rows,null,{basis:'point',threshold:'0'}),[]);
  assert.deepEqual(belowScoreGroups(rows,null,{basis:'point',threshold:''}),[]);
  assert.equal(belowScoreGroups([{no:1,name:'A',point:1}],null,{basis:'point',threshold:'1.0000000000000001'}).length,1);
});
test('sum and average modes keep the server-selected names and count their period records',()=>{
  const rows=[{no:1,name:'A',point:3},{no:2,name:'A',point:null},{no:3,name:'B',point:1}];
  for(const basis of ['sum','average']) {
    const groups=belowScoreGroups(rows,{people:[{name:'A'}]},{basis,threshold:'10'});
    assert.equal(groups.length,1);assert.equal(groups[0].name,'A');assert.equal(groups[0].records.length,2);
  }
});
test('shared formatter covers all score examples, totals and two-decimal averages without changing values',()=>{
  for(const [value,expected] of [[85000000,'85,000,000'],[120000000,'120,000,000'],[9500000,'9,500,000'],
    [3000000000,'3,000,000,000'],['12731301.80','12,731,301.80'],[0,'0'],[null,'']]) assert.equal(formatThreshold(value),expected);
  assert.equal(formatThreshold('9007199254740993.25'),'9,007,199,254,740,993.25');
});
test('formatted number caret follows inserted digits and selected replacements instead of jumping to the end',()=>{
  assert.equal(formattedNumberCaret('129,000',3),3);
  assert.equal(formattedNumberCaret('12,9345',4),3);
  assert.equal(formattedNumberCaret('1,00',4),3);
  assert.equal(formattedNumberCaret('9,000,000',1),1);
  assert.equal(formattedNumberCaret('',0),0);
  assert.equal(formattedNumberCaret('12,345.97',8),8);
});
test('backspace and delete next to separators remove adjacent digits while arrows and selections stay native',()=>{
  const back=deleteNumberSeparator('1,234',2,2,'Backspace');
  assert.deepEqual(back,{value:',234',caret:0});assert.equal(formatThreshold(back.value),'234');
  const forward=deleteNumberSeparator('1,234',1,1,'Delete');
  assert.deepEqual(forward,{value:'1,34',caret:1});assert.equal(formatThreshold(forward.value),'134');
  assert.equal(deleteNumberSeparator('1,234',0,3,'Backspace'),null);
  assert.equal(deleteNumberSeparator('1,234',2,2,'ArrowLeft'),null);
});
