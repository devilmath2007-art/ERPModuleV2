const test=require('node:test'),assert=require('node:assert/strict');
const modulePromise=import('./countConversation.js');
const deferred=()=>{let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b;});return{promise,resolve,reject};};
async function fixture(){const {createConversation}=await modulePromise;const calls=[],resets=[];let view;
 const client=createConversation({turn:(body,signal)=>{const d=deferred();calls.push({body,signal,...d});return d.promise;},reset:signal=>{const d=deferred();resets.push({signal,...d});return d.promise;}},s=>view=s);
 const start=async()=>{const p=client.reset();resets.at(-1).resolve({data:{status:'RESET',revision:0}});await p;};
 return{client,calls,resets,start,get view(){return view;}};
}
const body={dataset:'SYN-fixture',asOf:'2025-12-31',message:'직원 수'};
const salary={status:'DEPT_SALARY_RESULT',dataset:'SYN-fixture',asOf:'2024-12-31',currency:'KRW',organizationScope:'AUTHORIZED',includeDescendants:true,complete:true,synthetic:true,salaryBasis:'기준일 계약 기본연봉 · 허용 범위',average:'60000000.00',included:1,excluded:1,ungrouped:0,organizations:[{id:'D1',name:'합성부서',average:'60000000.00',included:1,excluded:1},{id:'D2',name:'자료없는 부서',average:null,included:0,excluded:0}]};
test('contract salary retains one-person and missing rows, history and security invalidation',async()=>{
 const s=await fixture();await s.start();await complete(s,result);await complete(s,salary);
 assert.equal(s.view.messages[1].result.headcount,77);assert.deepEqual(s.view.messages[3].result.organizations,salary.organizations);
 s.client.invalidate();assert.equal(s.view.messages.length,0);assert.equal(s.view.needsReset,true);
});
test('contract salary rejects malformed currency money coverage and dataset',async()=>{
 for(const patch of [{currency:'USD'},{average:60000000},{included:2},{dataset:'other'},{organizations:[{...salary.organizations[0],average:null}]}]){
  const s=await fixture();await s.start();const p=s.client.send(body);s.calls.at(-1).resolve({data:{...salary,...patch,revision:1}});assert.equal(await p,false);assert.equal(s.view.result,null);
 }
});
const result={status:'COUNT_RESULT',revision:2,organization:'서버 조직',asOf:'2025-12-31',headcount:77,countBasis:'서버 인원 정의',synthetic:true};
const departmentResult={status:'DEPT_LIST_RESULT',dataset:'SYN-fixture',asOf:'2025-12-31',organizationScope:'AUTHORIZED',includeDescendants:false,complete:true,organizations:[{id:'D01',name:'영업부'}]};
async function complete(s,data){const turn=s.client.send(body);s.calls.at(-1).resolve({data:{...data,revision:s.calls.at(-1).body.revision+1}});assert.equal(await turn,true);}
for(const next of [{...result,headcount:88},departmentResult,{status:'CLARIFICATION_REQUIRED',message:'기준일 확인'},{status:'UNSUPPORTED'}]){
 test(`COUNT -> ${next.status} preserves the original result`,async()=>{
  const s=await fixture();await s.start();await complete(s,result);const first=s.view.messages[1];
  await complete(s,next);assert.equal(s.view.messages[1],first);assert.equal(first.result.headcount,77);
  assert.equal(s.view.messages.length,4);
  assert.equal(s.view.messages[3].result?.status??null,['COUNT_RESULT','DEPT_LIST_RESULT'].includes(next.status)?next.status:null);
 });
}
test('successful cards remain attached to their replies through counts, lists and non-result replies',async()=>{
 const s=await fixture();await s.start();
 await complete(s,{...result,headcount:77});
 const first=s.view.messages[1];
 const pending=s.client.send(body);
 assert.equal(s.view.messages[1],first);assert.equal(first.result.headcount,77);
 s.calls.at(-1).resolve({data:{...result,headcount:88,revision:2}});await pending;
 await complete(s,departmentResult);
 await complete(s,{status:'CLARIFICATION_REQUIRED',message:'기준일 확인'});
 await complete(s,{status:'UNSUPPORTED'});
 assert.deepEqual(s.view.messages.filter(m=>m.result).map(m=>m.result.status),['COUNT_RESULT','COUNT_RESULT','DEPT_LIST_RESULT']);
 assert.deepEqual(s.view.messages.filter(m=>m.result?.status==='COUNT_RESULT').map(m=>m.result.headcount),[77,88]);
 assert.deepEqual(s.view.messages.map(m=>m.role),Array.from({length:5},()=>['user','assistant']).flat());
 assert.equal(s.view.messages[1],first);assert.equal(s.view.messages[5].result.organizations[0].name,'영업부');
 assert.equal(s.view.messages[7].result,null);assert.equal(s.view.messages[9].result,null);
});
test('reset, invalidation and authorization failures remove all accumulated result cards',async()=>{
 for(const action of ['reset','invalidate',401,403]){
  const s=await fixture();await s.start();await complete(s,result);await complete(s,departmentResult);
  assert.equal(s.view.messages.filter(m=>m.result).length,2);
  if(action==='reset')await s.start();
  else if(action==='invalidate')s.client.invalidate();
  else{const turn=s.client.send(body);s.calls.at(-1).reject({response:{status:action}});await turn;}
  assert.deepEqual(s.view.messages,[]);assert.equal(s.view.result,null);
  assert.equal(s.view.needsReset,action!=='reset');
 }
});
test('permission revision conflict or unavailable authority clears history even if SSE was missed',async()=>{
 for(const status of [409,503]){
  const s=await fixture();await s.start();await complete(s,result);const turn=s.client.send(body);
  s.calls.at(-1).reject({response:{status,data:{code:'CHATBOT_ACCESS_INVALIDATED'}}});await turn;
  assert.deepEqual(s.view.messages,[]);assert.equal(s.view.needsReset,true);assert.equal(s.view.result,null);
 }
});
test('clarification, server revision and count response; duplicate submission suppressed',async()=>{
 const s=await fixture();await s.start();const first=s.client.send(body);assert.equal(await s.client.send(body),false);assert.equal(s.calls.length,1);
 s.calls[0].resolve({data:{status:'CLARIFICATION_REQUIRED',revision:1,message:'계산 기준 확인',budget_used:1,max_clarifications:3}});await first;
 assert.equal(s.view.messages[1].text,'계산 기준 확인');assert.equal(s.view.budget,1);
 const second=s.client.send({...body,message:'실제 직원 수'});assert.equal(s.calls[1].body.revision,1);s.calls[1].resolve({data:result});await second;
 assert.equal(s.view.result.headcount,77);assert.equal(s.view.revision,2);assert.equal(s.view.busy,false);
 const third=s.client.send(body);assert.equal(s.view.result,null);s.calls[2].reject({response:{status:503}});await third;assert.equal(s.view.result,null);assert.match(s.view.error,/다시/);
});
test('reset interrupts an in-flight turn and ignores its late success',async()=>{
 const s=await fixture();await s.start();const turn=s.client.send(body);const reset=s.client.reset();assert.equal(s.calls[0].signal.aborted,true);
 assert.equal(await s.client.reset(),false);s.resets[1].resolve({data:{status:'RESET',revision:0}});await reset;
 s.calls[0].resolve({data:{...result,revision:1}});await turn;assert.equal(s.view.result,null);assert.equal(s.view.messages.length,0);assert.equal(s.view.revision,0);
});
test('401 and 403 clear sensitive history and require a new conversation',async()=>{
 for(const status of [401,403]){const s=await fixture();await s.start();const turn=s.client.send(body);s.calls[0].reject({response:{status}});await turn;
 assert.equal(s.view.messages.length,0);assert.equal(s.view.result,null);assert.equal(s.view.needsReset,true);assert.equal(s.view.busy,false);}
});
test('permission invalidation and unmount ignore late responses',async()=>{
 for(const action of ['invalidate','dispose']){const s=await fixture();await s.start();const turn=s.client.send(body);s.client[action]();const before=s.view;
 s.calls[0].resolve({data:{...result,revision:1}});await turn;assert.equal(s.view,before);assert.equal(s.view.result,null);}
});
test('stale revision, malformed count and failed reset cannot enable execution',async()=>{
 const s=await fixture();await s.start();let turn=s.client.send(body);s.calls[0].resolve({data:result});await turn;assert.equal(s.view.result,null);assert.equal(s.view.needsReset,true);
 await s.start();turn=s.client.send(body);s.calls[1].reject({response:{status:409}});await turn;assert.equal(s.view.needsReset,true);
 const reset=s.client.reset();s.resets.at(-1).reject({response:{status:503}});await reset;assert.equal(s.view.needsReset,true);
});

test('department list response, empty list, and invalid response',async()=>{
 const s=await fixture();
 await s.start();

 const list={
  status:'DEPT_LIST_RESULT',
  revision:1,
  dataset:'SYN-fixture',
  asOf:'2025-12-31',
  organizationScope:'AUTHORIZED',
  includeDescendants:false,
  complete:true,
  organizations:[
   {id:'D01',name:'영업부'},
   {id:'D02',name:'인사부'}
  ]
 };

 let turn=s.client.send({...body,message:'부서 목록 보여줘'});
 s.calls[0].resolve({data:list});
 await turn;

 assert.equal(s.view.result.status,'DEPT_LIST_RESULT');
 assert.equal(s.view.result.organizations.length,2);
 assert.equal(s.view.revision,1);

 turn=s.client.send({...body,message:'부서 목록'});
 s.calls[1].resolve({data:{...list,revision:2,organizations:[]}});
 await turn;
 assert.equal(s.view.result.organizations.length,0);

 turn=s.client.send(body);
 s.calls[2].resolve({data:{...list,revision:3,organizations:[{id:'D01'}]}});
 await turn;
 assert.equal(s.view.result,null);
 assert.match(s.view.error,/요청을 완료하지/);

 s.client.invalidate();
 assert.equal(s.view.result,null);
 assert.equal(s.view.needsReset,true);
});

test('employee results append to count history and are cleared on authorization failure',async()=>{
 const s=await fixture();await s.start();await complete(s,result);
 const employee={id:'E1',name:'김철수',code:'SYN-E1'};
 await complete(s,{status:'EMPLOYEE_LIST_RESULT',employees:[employee],complete:true});
 await complete(s,{status:'EMPLOYEE_REPORT_RESULT',report:{employee,evaluations:[],observations:[],compensation:[],permissions:{}}});
 assert.deepEqual(s.view.messages.filter(m=>m.result).map(m=>m.result.status),['COUNT_RESULT','EMPLOYEE_LIST_RESULT','EMPLOYEE_REPORT_RESULT']);
 const turn=s.client.send(body);s.calls.at(-1).reject({response:{status:403}});await turn;assert.deepEqual(s.view.messages,[]);
});

const analysisResult={status:'EMP3_ANALYSIS_RESULT',analysis:{dataset:'SYN-fixture',asOf:'2025-12-31',start:'2025-01-01',end:'2026-01-01',employee:'E1',organization:'',complete:true,researchOnly:true,frames:[{period:'Q1',start:'2025-01-01',end:'2025-04-01',rows:[],groups:[]}]}};
test('analysis contract appends history and all results clear on auth failure',async()=>{
 for(const code of [401,403]){const s=await fixture();await s.start();await complete(s,result);await complete(s,analysisResult);assert.equal(s.view.messages[1].result.headcount,77);assert.equal(s.view.messages[3].result.analysis.frames[0].period,'Q1');const turn=s.client.send(body);s.calls.at(-1).reject({response:{status:code}});await turn;assert.deepEqual(s.view.messages,[]);}
});
test('malformed or partial analysis is never accepted as complete',async()=>{
 const s=await fixture();await s.start();const turn=s.client.send(body);s.calls.at(-1).resolve({data:{...analysisResult,revision:1,analysis:{...analysisResult.analysis,complete:false}}});assert.equal(await turn,false);assert.equal(s.view.messages.some(m=>m.result),false);
});


test('an invalidated initial reset cannot unlock input through a late response',async()=>{
 const s=await fixture(),reset=s.client.reset();assert.equal(s.resets.length,1);assert.equal(s.view.resetting,true);
 s.client.invalidate();assert.equal(s.resets[0].signal.aborted,true);
 s.resets[0].resolve({data:{status:'RESET',revision:0}});assert.equal(await reset,false);
 assert.equal(s.view.needsReset,true);assert.equal(s.view.busy,false);assert.deepEqual(s.view.messages,[]);
 assert.equal(await s.client.send(body),false);assert.equal(s.calls.length,0);assert.equal(s.resets.length,1);
});

const departmentCounts={status:'DEPT_COUNT_RESULT',dataset:'SYN-fixture',asOf:'2025-12-31',organizationScope:'AUTHORIZED',includeDescendants:false,complete:true,countBasis:'허용된 부서의 직접 주 소속 인원',synthetic:true,organizations:[{id:'D1',name:'합성부서',headcount:3}]};
test('department counts append to history and clear after revocation',async()=>{
 const s=await fixture();await s.start();await complete(s,result);await complete(s,departmentCounts);
 assert.equal(s.view.messages[1].result.status,'COUNT_RESULT');assert.equal(s.view.messages[3].result.organizations[0].headcount,3);
 const task=s.client.send(body);s.calls.at(-1).reject({response:{status:403}});await task;
 assert.deepEqual(s.view.messages,[]);assert.equal(s.view.needsReset,true);
});
test('department count response rejects invalid counts duplicate IDs and dataset changes',async()=>{
 for(const broken of [{...departmentCounts,dataset:'OTHER'},
  {...departmentCounts,organizations:[{id:'D1',name:'X',headcount:-1}]},
  {...departmentCounts,organizations:[{id:'D1',name:'X',headcount:1.5}]},
  {...departmentCounts,organizations:[departmentCounts.organizations[0],departmentCounts.organizations[0]]}]){
  const s=await fixture();await s.start();const task=s.client.send(body);s.calls.at(-1).resolve({data:{...broken,revision:1}});
  assert.equal(await task,false);assert.equal(s.view.messages.some(m=>m.result),false);
 }
});

test('department rank results accept four supported extrema',async()=>{
  for(const metric of ['HEADCOUNT','ANNUAL_BASE']){
    for(const operation of ['MAX','MIN']){
      const s=await fixture();await s.start();
      const headcount=metric==='HEADCOUNT';
      const response={
        status:'DEPT_RANK_RESULT',
        dataset:body.dataset,
        asOf:body.asOf,
        metric,
        operation,
        organizationScope:'AUTHORIZED',
        includeDescendants:!headcount,
        complete:true,
        synthetic:true,
        ...(headcount?{countBasis:'DIRECT_PRIMARY'}:{currency:'KRW',salaryBasis:'ANNUAL_BASE'}),
        organizations:[{id:'D01',name:'Test Department',...(headcount?{headcount:10}:{average:'60000000.00'})}]
      };
      await complete(s,response);
      assert.equal(s.view.result.status,'DEPT_RANK_RESULT');
      assert.equal(s.view.result.metric,metric);
      assert.equal(s.view.result.operation,operation);
      assert.equal(s.view.messages.at(-1).result.organizations[0].id,'D01');
    }
  }
});

test('department rank rejects invalid response contracts',async()=>{
  const base={
    status:'DEPT_RANK_RESULT',
    dataset:body.dataset,
    asOf:body.asOf,
    metric:'HEADCOUNT',
    operation:'MAX',
    organizationScope:'AUTHORIZED',
    includeDescendants:false,
    complete:true,
    synthetic:true,
    countBasis:'DIRECT_PRIMARY',
    organizations:[{id:'D01',name:'Test Department',headcount:10}]
  };
  const invalid=[
    {dataset:'other'},
    {metric:'UNKNOWN'},
    {operation:'TOP_N'},
    {organizationScope:'ALL'},
    {includeDescendants:true},
    {complete:false},
    {organizations:[{id:'D01',name:'Test Department',headcount:-1}]},
    {organizations:[{id:'D01',name:'Test Department',headcount:1.5}]},
    {organizations:[base.organizations[0],base.organizations[0]]},
    {metric:'ANNUAL_BASE',includeDescendants:true,currency:'KRW',salaryBasis:'ANNUAL_BASE',organizations:[{id:'D01',name:'Test Department',average:'invalid'}]}
  ];
  for(const patch of invalid){
    const s=await fixture();await s.start();
    const p=s.client.send(body);
    s.calls.at(-1).resolve({data:{...base,...patch,revision:1}});
    assert.equal(await p,false);
    assert.equal(s.view.result,null);
  }
});

test('minimum rank accepts five distinct tied departments and keeps invalidation',async()=>{
 const s=await fixture();await s.start();
 const organizations=['D1','D2','D3','D4','D5'].map(id=>({id,name:`합성 ${id}`,headcount:1}));
 await complete(s,{status:'DEPT_RANK_RESULT',dataset:body.dataset,asOf:body.asOf,metric:'HEADCOUNT',operation:'MIN',organizationScope:'AUTHORIZED',includeDescendants:false,complete:true,synthetic:true,countBasis:'DIRECT_PRIMARY',organizations});
 assert.equal(s.view.result.organizations.length,5);assert.match(s.view.messages.at(-1).text,/동률 부서 5개/);
 s.client.invalidate();assert.equal(s.view.messages.length,0);
});
test('rank ties reject distinct IDs with unequal values',async()=>{
 for(const metric of ['HEADCOUNT','ANNUAL_BASE']){
  const s=await fixture();await s.start();const headcount=metric==='HEADCOUNT';
  const organizations=[{id:'D1',name:'합성1',...(headcount?{headcount:1}:{average:'100.00'})},{id:'D2',name:'합성2',...(headcount?{headcount:2}:{average:'100.01'})}];
  const p=s.client.send(body);s.calls.at(-1).resolve({data:{status:'DEPT_RANK_RESULT',revision:1,dataset:body.dataset,asOf:body.asOf,metric,operation:'MIN',organizationScope:'AUTHORIZED',includeDescendants:!headcount,complete:true,synthetic:true,...(headcount?{countBasis:'DIRECT_PRIMARY'}:{currency:'KRW',salaryBasis:'ANNUAL_BASE'}),organizations}});
  assert.equal(await p,false);assert.equal(s.view.result,null);
 }
});
