const test=require('node:test'),assert=require('node:assert/strict');
const modulePromise=import('./countConversation.js');
const deferred=()=>{let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b;});return{promise,resolve,reject};};
async function fixture(){const {createConversation}=await modulePromise;const calls=[],resets=[];let view;
 const client=createConversation({turn:(body,signal)=>{const d=deferred();calls.push({body,signal,...d});return d.promise;},reset:signal=>{const d=deferred();resets.push({signal,...d});return d.promise;}},s=>view=s);
 const start=async()=>{const p=client.reset();resets.at(-1).resolve({data:{status:'RESET',revision:0}});await p;};
 return{client,calls,resets,start,get view(){return view;}};
}
const body={dataset:'SYN-fixture',asOf:'2025-12-31',message:'직원 수'};
const result={status:'COUNT_RESULT',revision:2,organization:'서버 조직',asOf:'2025-12-31',headcount:77,countBasis:'서버 인원 정의',synthetic:true};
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
