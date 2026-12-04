const test=require('node:test'), assert=require('node:assert/strict'), fs=require('node:fs'), path=require('node:path'), vm=require('node:vm');
function screen(type, permission = true, canReadDepartments = true) {
  const access=typeof permission==='boolean'?{read:true,create:permission,update:permission,delete:permission}:permission;
  const calls=[],state=[];let index=0,failure,confirmed=true,resultEffect;
  const entity=type==='Emp'?{empno:9999,ename:'TEST',job:null,mgr:null,hiredate:null,sal:null,comm:null,deptno:10}:{no:42,name:'A',point:100,scoreDate:'2026-11-04T12:00:00'};
  const api=name=>async(...args)=>{
    calls.push({name,args});if(failure)throw failure;
    let data=entity;
    if(name==='checkEmpNumber')data={exists:false};
    if(name==='getAllDepts')data=[{deptno:10,dname:'TEST'}];
    if(name==='getAllEmps'||name==='getAllScores')data=[entity];
    if(name==='getStatistics')data={people:[],recordCount:0,total:0,average:null};
    if(name==='uploadScores')data={successCount:1,failureCount:0,errors:[]};
    return {data};
  };
  const context=vm.createContext({TextEncoder,Date,console,window:{confirm:()=>confirmed},
    useState(initial){const i=index++;if(!(i in state))state[i]=initial;return[state[i],value=>state[i]=typeof value==='function'?value(state[i]):value];},
    useRef(initial){const i=index++;if(!(i in state))state[i]={current:initial};return state[i];},useEffect(callback,deps){if(deps.length===1)resultEffect=callback;},
    ...Object.fromEntries(['getAllEmps','getEmpById','checkEmpNumber','createEmp','updateEmp','deleteEmp','getAllDepts',
      'getAllScores','getScoreById','getStatistics','createScore','updateScore','deleteScore','uploadScores'].map(name=>[name,api(name)]))});
  let source=fs.readFileSync(path.join(__dirname,type.toLowerCase(),`${type}.jsx`),'utf8').replace(/^import .*;\r?\n/gm,'').replace('export default function','function');
  source=source.slice(0,source.lastIndexOf('  return <section'))+
    'return {open,change,blur,save,remove,load,form,errors,mode,busy,serverError,rows'+(type==='Emp2'?',upload,setFile,selectFile,file,uploadResult,dateMode,uploadDate,changeUploadMode,changeUploadDate,query,changeQuery,belowGroups,belowRecords,resultRef,resultRevision':',check,duplicate')+'};};globalThis.render='+type+';';
  const validation=fs.readFileSync(path.join(__dirname,'validation.js'),'utf8').replace(/export /g,'');
  vm.runInContext(validation+'\n'+source,context);
  return {calls,entity,render(){index=0;return context.render({access,canReadDepartments});},fail(value){failure=value;},cancel(){confirmed=false;},override(name,fn){context[name]=fn;},flushResultEffect(){resultEffect?.();}};
}
const event={preventDefault(){}};
test('employee and score create-only permissions do not issue protected reads',async()=>{
  const emp=screen('Emp',{create:true},false);
  await emp.render().load(); assert.equal(emp.calls.length,0);
  await fill(emp,{empno:'9999',ename:'TEST',deptno:'10'}); await emp.render().save(event);
  assert.deepEqual(emp.calls.map(call=>call.name),['createEmp']);
  const score=screen('Emp2',{create:true});
  await fill(score,{name:'A',point:'100',scoreDate:'2026-11-04T12:00:00'}); await score.render().save(event);
  score.render().setFile({name:'mock.csv'}); await score.render().upload(event);
  assert.deepEqual(score.calls.map(call=>call.name),['createScore','uploadScores']);
});
test('write-only update and delete use explicit identifiers without loading details',async()=>{
  for(const type of ['Emp','Emp2']) {
    const update=screen(type,{update:true},false);
    await update.render().open('edit');
    const values=type==='Emp'?{empno:'9999',ename:'TEST',deptno:'10'}:{no:'42',name:'A',point:'100',scoreDate:'2026-11-04T12:00:00'};
    for(const[name,value]of Object.entries(values))update.render().change({target:{name,value}});
    await update.render().save(event);
    assert.deepEqual(update.calls.map(call=>call.name),[type==='Emp'?'updateEmp':'updateScore']);
    const deletion=screen(type,{delete:true},false);
    await deletion.render().open('delete');
    deletion.render().change({target:{name:type==='Emp'?'empno':'no',value:type==='Emp'?'9999':'42'}});
    await deletion.render().save(event);
    assert.deepEqual(deletion.calls.map(call=>call.name),[type==='Emp'?'deleteEmp':'deleteScore']);
  }
});
test('employee read permission does not require department read permission',async()=>{
  const s=screen('Emp',{read:true},false); await s.render().load();
  assert.deepEqual(s.calls.map(call=>call.name),['getAllEmps']);
});
test('read-only employees and scores block write handlers including CSV while keeping details',async()=>{
  for (const type of ['Emp','Emp2']) {
    const s=screen(type,false);
    await s.render().open('create'); assert.equal(s.render().mode,null);
    await s.render().open('edit',s.entity); assert.equal(s.render().mode,null);
    await s.render().save(event); await s.render().remove(s.entity);
    if(type==='Emp2') { s.render().setFile({name:'mock.csv'}); await s.render().upload(event); }
    assert.equal(s.calls.length,0);
    await s.render().open('detail',s.entity); assert.equal(s.render().mode,'detail');
    assert.equal(s.calls.length,1);
  }
});
async function fill(s,values){await s.render().open('create');for(const[name,value]of Object.entries(values))s.render().change({target:{name,value}});}
test('employee save, update and delete call mock APIs and preserve optional nulls',async()=>{
  const s=screen('Emp');await s.render().load();await fill(s,{empno:'9999',ename:'TEST',deptno:'10'});await s.render().save(event);
  const call=s.calls.find(c=>c.name==='createEmp');assert.equal(call.args[0].empno,9999);assert.equal(call.args[0].sal,null);assert.equal(call.args[0].mgr,null);
  await s.render().open('edit',s.entity);await s.render().save(event);assert.ok(s.calls.some(c=>c.name==='updateEmp'));
  s.cancel();await s.render().remove(s.entity);assert.ok(!s.calls.some(c=>c.name==='deleteEmp'));
  const deletion=screen('Emp');await deletion.render().remove(deletion.entity);assert.ok(deletion.calls.some(c=>c.name==='deleteEmp'));
});
test('employee blur validation and server failures stay visible without writes on invalid input',async()=>{
  const s=screen('Emp');await fill(s,{empno:'1.5',ename:'가나다라'});s.render().blur({target:{name:'ename'}});await s.render().save(event);
  assert.ok(s.render().errors.ename);assert.equal(s.calls.length,0);
  await s.render().load();await fill(s,{empno:'9999',ename:'TEST',deptno:'10'});s.fail({response:{data:{message:'중복 번호'}}});await s.render().save(event);
  assert.ok(s.render().errors.empno || s.render().serverError);assert.equal(s.render().busy,false);
});
test('score writes and CSV use mock APIs and refresh existing server statistics',async()=>{
  const s=screen('Emp2');await fill(s,{name:'A',point:'100',scoreDate:'2026-11-04T12:00:00'});await s.render().save(event);
  assert.equal(s.calls.find(c=>c.name==='createScore').args[0].point,100);
  await s.render().open('edit',s.entity);await s.render().save(event);assert.ok(s.calls.some(c=>c.name==='updateScore'));
  await s.render().remove(s.entity);assert.ok(s.calls.some(c=>c.name==='deleteScore'));
  s.render().setFile({name:'mock.csv'});await s.render().upload(event);assert.equal(s.render().uploadResult.successCount,1);
  assert.ok(s.calls.some(c=>c.name==='getStatistics'));
});
test('score decimals and dates block save; CSV errors retain row errors and zero successes',async()=>{
  const s=screen('Emp2');await fill(s,{name:'A',point:'1.5',scoreDate:'2026-02-30T12:00:00'});await s.render().save(event);
  assert.ok(s.render().errors.point);assert.ok(s.render().errors.scoreDate);assert.equal(s.calls.length,0);
  s.render().setFile({name:'mock.csv'});s.fail({response:{data:{successCount:0,failureCount:2,errors:['3행: 점수 오류']}}});await s.render().upload(event);
  assert.equal(s.render().uploadResult.successCount,0);assert.equal(s.render().uploadResult.errors[0],'3행: 점수 오류');
});
test('employee duplicate checks block saves while pending and ignore stale responses',async()=>{
  const s=screen('Emp');await s.render().load();await fill(s,{empno:'9999',ename:'TEST',deptno:'10'});
  let resolve;s.override('checkEmpNumber',()=>new Promise(done=>{resolve=done;}));
  const pending=s.render().check();assert.equal(s.render().duplicate.checking,true);
  await s.render().save(event);assert.ok(!s.calls.some(c=>c.name==='createEmp'));
  s.render().change({target:{name:'empno',value:'9998'}});resolve({data:{exists:true}});await pending;
  assert.equal(s.render().duplicate.value,null);assert.ok(!s.render().errors.empno);
  s.override('checkEmpNumber',async()=>({data:{exists:true}}));await s.render().check();assert.ok(s.render().errors.empno);
});
test('CSV requires file selection and sends the chosen file before refreshing list and statistics',async()=>{
  const s=screen('Emp2');await s.render().upload(event);
  assert.equal(s.calls.length,0);assert.equal(s.render().uploadResult.errors[0],'CSV 파일을 선택하세요.');
  const file={name:'selected-scores.csv'};s.render().selectFile({target:{files:[file]}});
  assert.equal(s.render().file.name,'selected-scores.csv');assert.equal(s.render().uploadResult,null);
  await s.render().upload(event);
  assert.equal(s.calls[0].name,'uploadScores');assert.equal(s.calls[0].args[0],file);
  assert.deepEqual(s.calls.slice(1).map(c=>c.name),['getAllScores','getStatistics']);
  assert.equal(s.render().uploadResult.successCount,1);assert.equal(s.render().uploadResult.failureCount,0);
  s.render().selectFile({target:{files:[]}});assert.equal(s.render().file,null);
});
test('CSV cancellation and server failures preserve results without refreshing on failure',async()=>{
  const cancelled=screen('Emp2');cancelled.render().selectFile({target:{files:[{name:'cancel.csv'}]}});cancelled.cancel();
  await cancelled.render().upload(event);assert.equal(cancelled.calls.length,0);
  const s=screen('Emp2');s.render().selectFile({target:{files:[{name:'bad.csv'}]}});
  s.fail({response:{data:{message:'업로드 요청에 실패했습니다.'}}});await s.render().upload(event);
  assert.equal(s.render().uploadResult.errors[0],'업로드 요청에 실패했습니다.');
  assert.deepEqual(s.calls.map(c=>c.name),['uploadScores']);assert.equal(s.render().busy,false);
});
test('CSV API builds the existing multipart request using a mocked Axios transport',async()=>{
  const calls=[];const context=vm.createContext({FormData,axios:{post:async(...args)=>{calls.push(args);return{data:{successCount:1}};}}});
  const source=fs.readFileSync(path.join(__dirname,'api','emp2Api.js'),'utf8').replace(/^import .*;\r?\n/gm,'').replace(/^export /gm,'');
  vm.runInContext(source+'\nglobalThis.upload=uploadScores;',context);
  const file=new File(['NAME,POINT,SCORE_DATE\nA,1,2026-11-04'],'selected.csv',{type:'text/csv'});
  await context.upload(file);assert.equal(calls[0][0],'/api/emp2/upload');
  assert.equal(calls[0][1].get('dateMode'),'auto');assert.equal(calls[0][1].has('uploadDate'),false);
  assert.equal(calls[0][1].get('file').name,'selected.csv');
  assert.equal(await calls[0][1].get('file').text(),await file.text());
  await context.upload(file,'manual','2026-10-30T14:25');
  assert.equal(calls[1][1].get('dateMode'),'manual');assert.equal(calls[1][1].get('uploadDate'),'2026-10-30T14:25');
});
test('CSV defaults to automatic time and blocks missing or invalid manual dates before any request',async()=>{
  const s=screen('Emp2');assert.equal(s.render().dateMode,'auto');s.render().setFile({name:'mock.csv'});
  s.render().changeUploadMode({target:{value:'manual'}});
  for(const value of ['', '2026-02-30T14:25', '2026-10-30T25:00', '2026-10-30T14:25:37']) {
    s.render().changeUploadDate({target:{value}});await s.render().upload(event);
    assert.ok(s.render().uploadResult.errors[0].includes('수동 날짜'));assert.equal(s.calls.length,0);
  }
  s.render().changeUploadDate({target:{value:'2026-10-30T14:25'}});await s.render().upload(event);
  assert.equal(s.calls[0].name,'uploadScores');assert.deepEqual(s.calls[0].args.slice(1),['manual','2026-10-30T14:25']);
});
test('editing another field or reselecting the same minute preserves the original seconds in the API payload',async()=>{
  const s=screen('Emp2');s.entity.scoreDate='2026-10-30T14:25:37';await s.render().open('edit',s.entity);
  s.render().change({target:{name:'scoreDate',value:'2026-10-30T14:25'}});
  s.render().change({target:{name:'name',value:'B'}});await s.render().save(event);
  assert.equal(s.calls.find(c=>c.name==='updateScore').args[1].scoreDate,'2026-10-30T14:25:37');
});
test('search defaults to individual scores, strips commas for requests, and scrolls after nonempty and zero results',async()=>{
  const s=screen('Emp2');assert.equal(s.render().query.basis,'point');let scrolls=0;
  s.render().resultRef.current={scrollIntoView(options){assert.equal(options.block,'start');scrolls++;}};
  s.flushResultEffect();assert.equal(scrolls,0);
  s.override('getAllScores',async()=>({data:[{no:2,name:'A',point:2,scoreDate:'2026-11-02'},
    {no:1,name:'A',point:1,scoreDate:'2026-11-01'},{no:3,name:'B',point:3,scoreDate:'2026-11-01'},
    {no:4,name:'C',point:1000,scoreDate:'2026-11-01'}]}));
  s.render().changeQuery({target:{name:'threshold',value:'1,000'}});assert.equal(s.render().query.threshold,'1000');
  await s.render().load(s.render().query,true);let view=s.render();s.flushResultEffect();
  assert.equal(view.belowGroups.length,2);assert.equal(view.belowRecords,3);assert.equal(scrolls,1);
  const stats=s.calls.find(c=>c.name==='getStatistics');assert.equal(stats.args[0].basis,'sum');assert.ok(!('threshold' in stats.args[0]));
  s.render().changeQuery({target:{name:'threshold',value:'0'}});assert.equal(s.render().belowRecords,3);
  await s.render().load(s.render().query,true);view=s.render();s.flushResultEffect();
  assert.equal(view.belowGroups.length,0);assert.equal(view.belowRecords,0);assert.equal(scrolls,2);
});
test('formatted score create and edit inputs send numeric unformatted points and retain original dates',async()=>{
  const s=screen('Emp2');await fill(s,{name:'A',point:'85,000,000',scoreDate:'2026-10-30T14:25:37'});
  assert.equal(s.render().form.point,'85000000');await s.render().save(event);
  assert.equal(s.calls.find(c=>c.name==='createScore').args[0].point,85000000);
  s.entity.point=9500000;s.entity.scoreDate='2026-10-30T14:25:37';await s.render().open('edit',s.entity);
  s.render().change({target:{name:'point',value:'120,000,000'}});await s.render().save(event);
  const payload=s.calls.find(c=>c.name==='updateScore').args[1];
  assert.equal(payload.point,120000000);assert.equal(typeof payload.point,'number');assert.equal(payload.scoreDate,'2026-10-30T14:25:37');
});
test('comma formatting does not turn decimals or out-of-range scores into valid integers',async()=>{
  for(const point of ['1,000.5','1,000,000,001','-1,000']){
    const s=screen('Emp2');await fill(s,{name:'A',point,scoreDate:'2026-10-30T14:25:37'});await s.render().save(event);
    assert.ok(s.render().errors.point);assert.equal(s.calls.length,0);
  }
});
