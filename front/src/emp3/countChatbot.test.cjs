const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const flat=node=>Array.isArray(node)?node.flatMap(flat):node&&typeof node==='object'?[node,...flat(node.children)]:[];
const text=node=>Array.isArray(node)?node.map(text).join(''):node&&typeof node==='object'?text(node.children):node==null?'':String(node);
test('actual panel renders confirmation text and only server-provided count metadata',async()=>{
 const {transformWithOxc}=await import('vite'),{createConversation,initialConversation}=await import('./countConversation.js');
 const slots=[],effects=[],listeners=new Map();let cursor=0,lastBody;
 let response={status:'COUNT_RESULT',organization:'서버가 반환한 조직',asOf:'2025-12-31',headcount:77,countBasis:'서버 인원 정의',synthetic:true};
 const context=vm.createContext({createConversation,initialConversation,api:{reset:async()=>({data:{status:'RESET',revision:0}}),turn:async body=>{lastBody=body;return{data:{...response,revision:body.revision+1}};}},
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},Alert:'Alert',Button:'Button',Form:Object.assign('Form',{Label:'Label',Control:'Control'}),
  window:{addEventListener:(name,fn)=>listeners.set(name,fn),removeEventListener:name=>listeners.delete(name)},
  useState(value){const i=cursor++;if(!(i in slots))slots[i]=typeof value==='function'?value():value;return[slots[i],next=>slots[i]=typeof next==='function'?next(slots[i]):next];},
  useRef(value){const i=cursor++;if(!(i in slots))slots[i]={current:value};return slots[i];},useEffect(fn){effects.push(fn);}});
 const source=fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext((await transformWithOxc(source,'EmpCountChatbot.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=EmpCountChatbot;',context);
 const render=()=>{cursor=0;return context.render({dataset:'SYN-fixture',asOf:'2025-12-31'});};
 let tree=render();const cleanup=effects[0]();flat(tree).find(n=>n.type==='Button').props.onClick();await Promise.resolve();await Promise.resolve();
 tree=render();flat(tree).find(n=>n.props.id==='emp-count-input').props.onChange({target:{value:'직원 수'}});tree=render();
 await flat(tree).find(n=>n.props.onSubmit).props.onSubmit({preventDefault(){}});tree=render();
 assert.match(text(tree),/서버가 반환한 조직/);assert.match(text(tree),/77명/);assert.match(text(tree),/서버 인원 정의/);assert.match(text(tree),/합성 자료/);
 assert.equal(flat(tree).filter(n=>n.type==='Button'&&/HEADCOUNT|FTE|예|아니오/.test(text(n))).length,0);
 const send=async message=>{flat(tree).find(n=>n.props.id==='emp-count-input').props.onChange({target:{value:message}});tree=render();await flat(tree).find(n=>n.props.onSubmit).props.onSubmit({preventDefault(){}});tree=render();};
 response={...response,organization:'두 번째 조직',headcount:88};await send('다른 직원 수');
 response={status:'DEPT_LIST_RESULT',dataset:'SYN-fixture',asOf:'2025-12-31',organizationScope:'AUTHORIZED',includeDescendants:false,complete:true,organizations:[{id:'D01',name:'영업부'}]};await send('부서 목록');
 response={status:'CLARIFICATION_REQUIRED',message:'기준일 확인'};await send('조회 조건');
 response={status:'UNSUPPORTED',message:'지원하지 않는 질문'};await send('미지원 질문');
 const cards=flat(tree).filter(n=>n.props.className==='emp-count-result');
 assert.equal(cards.length,3);assert.match(text(cards[0]),/77명/);assert.match(text(cards[1]),/88명/);assert.match(text(cards[2]),/영업부/);
 assert.match(text(tree),/기준일 확인/);assert.match(text(tree),/지원하지 않는 질문/);
 const employee={id:'E1',name:'김철수',code:'SYN-E1',organization:'영업 가상 팀1'};
 response={status:'EMPLOYEE_LIST_RESULT',dataset:'SYN-fixture',asOf:'2025-01-01',complete:true,employees:[employee]};
 await send('영업 가상 팀1 인원 정보, 2025-01-01');
 assert.match(text(tree),/2025-01-01/);assert.match(text(tree),/SYN-E1/);assert.doesNotMatch(text(tree),/계산 기준.*FTE/);
 response={status:'EMPLOYEE_REPORT_RESULT',report:{employee,asOf:'2025-01-01',evaluations:[],observations:[],compensation:[],permissions:{}}};
 await flat(tree).find(n=>n.type==='Button'&&text(n).includes('SYN-E1')).props.onClick();tree=render();
 assert.equal(lastBody.employeeId,'E1');assert.equal(lastBody.asOf,'2025-12-31');
 assert.equal(flat(tree).find(n=>typeof n.type==='function'&&n.type.name==='EmployeeReport').props.report.asOf,'2025-01-01');
 assert.match(text(tree),/77명/);
 response={status:'EMP3_ANALYSIS_RESULT',analysis:{dataset:'SYN-fixture',asOf:'2025-01-01',employee:'E1',start:'2025-01-01',end:'2025-01-02',complete:true,researchOnly:true,frames:[]}};
 await send('이 직원의 평가 추세를 보여줘');
 assert.equal(flat(tree).find(n=>typeof n.type==='function'&&n.type.name==='AnalysisResult').props.analysis.employee,'E1');assert.match(text(tree),/77명/);
 for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide']){
  listeners.get(event)();tree=render();assert.doesNotMatch(text(tree),/77명|88명|서버가 반환한 조직|영업부|SYN-E1/);assert.ok(!flat(tree).some(n=>typeof n.type==='function'&&['EmployeeReport','AnalysisResult'].includes(n.type.name)));
  // Refill the conversation so every event is checked against an actual sensitive card.
  await flat(tree).find(n=>n.type==='Button'&&text(n)==='새 대화').props.onClick();tree=render();
  response={status:'COUNT_RESULT',organization:'서버가 반환한 조직',asOf:'2025-12-31',headcount:77,countBasis:'서버 인원 정의',synthetic:true};await send('직원 수');
  assert.match(text(tree),/77명/);
 }
 await flat(tree).find(n=>n.type==='Button'&&text(n)==='새 대화').props.onClick();tree=render();assert.doesNotMatch(text(tree),/77명|서버가 반환한 조직/);
 cleanup();assert.equal(listeners.size,0);
});

test('department list panel renders server data and clears on invalidation',async()=>{
 const {transformWithOxc}=await import('vite');
 const {createConversation,initialConversation}=await import('./countConversation.js');
 const slots=[],effects=[],listeners=new Map();
 let cursor=0;
 const response={
  status:'DEPT_LIST_RESULT',revision:1,
  dataset:'SYN-fixture',asOf:'2025-12-31',
  organizationScope:'AUTHORIZED',
  includeDescendants:false,complete:true,
  organizations:[{id:'D01',name:'영업부'},{id:'D02',name:'인사부'}]
 };
 const context=vm.createContext({
  createConversation,initialConversation,
  api:{
   reset:async()=>({data:{status:'RESET',revision:0}}),
   turn:async()=>({data:response})
  },
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},
  Alert:'Alert',Button:'Button',
  Form:Object.assign('Form',{Label:'Label',Control:'Control'}),
  window:{
   addEventListener:(name,fn)=>listeners.set(name,fn),
   removeEventListener:name=>listeners.delete(name)
  },
  useState(value){
   const i=cursor++;
   if(!(i in slots))slots[i]=typeof value==='function'?value():value;
   return[slots[i],next=>slots[i]=typeof next==='function'?next(slots[i]):next];
  },
  useRef(value){
   const i=cursor++;
   if(!(i in slots))slots[i]={current:value};
   return slots[i];
  },
  useEffect(fn){effects.push(fn);}
 });
 const source=fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8')
  .replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext(
  (await transformWithOxc(source,'EmpCountChatbot.jsx',{jsx:{runtime:'classic'}})).code+
  '\nglobalThis.render=EmpCountChatbot;',context
 );
 const render=()=>{
  cursor=0;
  return context.render({dataset:'SYN-fixture',asOf:'2025-12-31'});
 };
 let tree=render();
 const cleanup=effects[0]();
 flat(tree).find(n=>n.type==='Button').props.onClick();
 await Promise.resolve();await Promise.resolve();

 tree=render();
 flat(tree).find(n=>n.props.id==='emp-count-input')
  .props.onChange({target:{value:'부서 목록 보여줘'}});
 tree=render();
 await flat(tree).find(n=>n.props.onSubmit)
  .props.onSubmit({preventDefault(){}});
 tree=render();

 assert.match(text(tree),/영업부/);
 assert.match(text(tree),/인사부/);
 assert.match(text(tree),/D01/);
 assert.match(text(tree),/D02/);
 assert.match(text(tree),/조회 권한이 있는 조직/);
 assert.match(text(tree),/조회 상태: 완료/);
 assert.doesNotMatch(text(tree),/77명/);

 listeners.get('erp-emp3-invalidated')();
 tree=render();
 assert.doesNotMatch(text(tree),/영업부|인사부|D01|D02/);
 cleanup();
 assert.equal(listeners.size,0);
});

test('employee report distinguishes estimated, missing, default and temporary values',async()=>{
 const {transformWithOxc}=await import('vite');
 const context=vm.createContext({React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
 const source='const shown='+fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').split('const shown=')[1];
 vm.runInContext((await transformWithOxc(source,'Report.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=EmployeeReport;',context);
 const r={employee:{id:'E1',name:'김철수',code:'SYN-E1',organization:'연구개발'},asOf:'2025-12-31',start:'2025-01-01',end:'2026-01-01',synthetic:true,permissions:{APPRAISAL_READ:true,COMPENSATION_READ:false},compensation:[],evaluations:[{modelDefinition:{CODE:'RD',VERSION:'1'},workflowState:'REVIEW',calculation:{provisionalScore:'80',score:null,trace:[{metric:'M1',applied:'60',provenance:'default'}]},inputs:[{metric:'M1',state:'MISSING',target:'100',actual:null},{metric:'M2',state:'ESTIMATED',target:'10',actual:'8'}]}]};
 const output=text(context.render({report:r}));
 for(const expected of ['김철수','SYN-E1','추정값','기본값','자료 없음','임시 계산','확정 검토 대기','보수 조회 권한 없음'])assert.ok(output.includes(expected),expected);
 assert.ok(!output.includes('undefined'));assert.ok(!output.includes('[object Object]'));
 r.permissions.APPRAISAL_READ=false;assert.match(text(context.render({report:r})),/평가 조회 권한 없음/);
});

test('analysis renderer labels research statistics and keeps missing scores distinct from zero',async()=>{
 const {transformWithOxc}=await import('vite');const context=vm.createContext({React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
 const source='const shown='+fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').split('const shown=')[1];
 vm.runInContext((await transformWithOxc(source,'Analysis.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=AnalysisResult;',context);
 const a={asOf:'2025-12-31',start:'2025-01-01',end:'2026-01-01',employee:'E1',frames:[{period:'Q1',start:'2025-01-01',end:'2025-04-01',rows:[{model:'RD',workflowState:'REVIEW',preview:{modelDefinition:{CODE:'RD',VERSION:'2'},calculation:{provisionalScore:null}}}],groups:[]}]};
 let output=text(context.render({analysis:a}));for(const phrase of ['연구용','임시','확정 평가를 대체하지','E1','v2','자료 없음'])assert.ok(output.includes(phrase),phrase);
 a.employee='';a.organization='PLAN';a.frames[0].groups=[{organization:'기획실',model:'RD',count:'3',scoredCount:'2',mean:'80'}];output=text(context.render({analysis:a}));assert.match(output,/기획실/);assert.match(output,/80/);
});
