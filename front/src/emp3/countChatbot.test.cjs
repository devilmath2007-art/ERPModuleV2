const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const flat=node=>Array.isArray(node)?node.flatMap(flat):node&&typeof node==='object'?[node,...flat(node.children)]:[];
const text=node=>Array.isArray(node)?node.map(text).join(''):node&&typeof node==='object'?text(node.children):node==null?'':String(node);

async function departmentChartFixture(){
 const {transformWithOxc}=await import('vite');
 const context=vm.createContext({ProgressBar:'ProgressBar',React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
 const source=fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext((await transformWithOxc(source,'DepartmentChart.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.chart=DepartmentComparisonChart;',context);return context.chart;
}
test('department headcount bars use exactly the eight API rows and keep their direct counts',async()=>{
 const chart=await departmentChartFixture();const counts=[6,5,4,1,1,1,1,1];
 const organizations=counts.map((headcount,i)=>({id:`D${i}`,name:`합성 부서 ${i}`,headcount}));
 const tree=chart({result:{status:'DEPT_COUNT_RESULT',asOf:'2025-12-31',organizations}});
 const rows=flat(tree).filter(n=>n.props.className==='emp-department-chart-row'),bars=flat(tree).filter(n=>n.type==='ProgressBar');
 assert.equal(rows.length,8);assert.equal(bars.length,8);assert.match(text(tree),/명 · 직접 주 소속 인원/);
 rows.forEach((row,i)=>{assert.equal(row.props['data-department-id'],organizations[i].id);assert.equal(row.props['data-value'],counts[i]);assert.match(text(row),new RegExp(`${counts[i]}명`));assert.equal(bars[i].props['aria-valuetext'],`${counts[i]}명`);assert.equal(bars[i].props.now,Number(BigInt(counts[i])*10000n/6n)/100);});
 assert.equal(flat(tree).find(n=>typeof n.type==='function'&&n.type.name==='ExpandableVisual').props.label,'부서별 직원 수 세로 막대그래프');
 rows.forEach((row,i)=>assert.equal(row.props.style['--emp-bar-height'],`${bars[i].props.now}%`));
});
test('salary bars preserve exact API money coverage and missing values without inventing zero',async()=>{
 const chart=await departmentChartFixture();const values=['58369637.23','54697026.95','79884957.43','54299234.61','57554806.37','54694925.99','53633983.87','54892527.82'];
 const organizations=values.map((average,i)=>({id:`D${i}`,name:`합성 부서 ${i}`,average,included:i+1,excluded:0}));
 let tree=chart({result:{status:'DEPT_SALARY_RESULT',asOf:'2024-12-31',organizations}});
 const rows=flat(tree).filter(n=>n.props.className==='emp-department-chart-row');assert.equal(rows.length,8);assert.match(text(tree),/2024-12-31/);assert.match(text(tree),/원\(KRW\) · 하위 팀 포함/);
 rows.forEach((row,i)=>{assert.equal(row.props['data-value'],values[i]);assert.ok(text(row).includes(values[i].replace(/\B(?=(\d{3})+\.)/g,',')+'원'));assert.ok(text(row).includes(`산정 ${i+1}명 · 제외 0명`));});
 tree=chart({result:{status:'DEPT_SALARY_RESULT',asOf:'2025-12-31',organizations:[{id:'D1',name:'한명',average:'999999999999999999.99',included:1,excluded:0},{id:'D2',name:'결측',average:null,included:0,excluded:2}]}});
 assert.match(text(tree),/999,999,999,999,999,999.99원/);assert.match(text(tree),/자료 없음/);assert.equal(flat(tree).filter(n=>n.type==='ProgressBar').length,1);assert.equal(flat(tree).find(n=>n.type==='ProgressBar').props.now,100);
});
test('empty malformed and zero comparison charts fail locally without removing the separate table',async()=>{
 const chart=await departmentChartFixture();assert.match(text(chart({result:{status:'DEPT_COUNT_RESULT',organizations:[]}})),/그래프 자료 없음/);
 assert.match(text(chart({result:{status:'DEPT_COUNT_RESULT',organizations:[{id:'D1',name:'부서',headcount:'invalid'}]}})),/아래 상세 표/);
 const zero=chart({result:{status:'DEPT_COUNT_RESULT',asOf:'2025-12-31',organizations:[{id:'D1',name:'부서',headcount:0}]}});assert.match(text(zero),/0명/);assert.equal(flat(zero).find(n=>n.type==='ProgressBar').props.now,0);
});
test('actual panel renders confirmation text and only server-provided count metadata',async()=>{
 const {transformWithOxc}=await import('vite'),{createConversation,initialConversation}=await import('./countConversation.js');
 const slots=[],effects=[],listeners=new Map();let cursor=0,lastBody;
 let response={status:'COUNT_RESULT',organization:'서버가 반환한 조직',asOf:'2025-12-31',headcount:77,countBasis:'서버 인원 정의',synthetic:true};
 const context=vm.createContext({createConversation,initialConversation,api:{reset:async()=>({data:{status:'RESET',revision:0}}),turn:async body=>{lastBody=body;return{data:{...response,revision:body.revision+1}};}},
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},Explanation:'Explanation',Alert:'Alert',Button:'Button',Form:Object.assign('Form',{Label:'Label',Control:'Control'}),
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
 response={status:'DEPT_COUNT_RESULT',dataset:'SYN-fixture',asOf:'2025-12-31',organizationScope:'AUTHORIZED',includeDescendants:false,complete:true,countBasis:'허용된 부서의 직접 주 소속 인원 · 전체 회사 합계 아님',synthetic:true,organizations:[{id:'D-A',name:'집계표 부서A',headcount:5},{id:'D-B',name:'집계표 부서B',headcount:0}]};
 await send('부서별 직원 수를 표로 보여줘');
 const departmentTable=flat(tree).find(n=>n.props['aria-label']==='부서별 직원 수 결과');assert.ok(departmentTable);
 assert.deepEqual(flat(departmentTable).find(n=>typeof n.type==='function'&&n.type.name==='DepartmentComparisonChart').props.result.organizations,response.organizations);
 assert.equal(flat(departmentTable).filter(n=>n.type==='tbody').length,1);assert.match(text(departmentTable),/집계표 부서A5명/);assert.match(text(departmentTable),/집계표 부서B0명/);
 assert.match(text(departmentTable),/전체 회사 합계 아님/);assert.match(text(tree),/77명/);
 response={status:'DEPT_SALARY_RESULT',dataset:'SYN-fixture',asOf:'2024-12-31',currency:'KRW',organizationScope:'AUTHORIZED',includeDescendants:true,complete:true,synthetic:true,salaryBasis:'계약 기본연봉 · 전사 평균 보장 아님',average:'60000000.00',included:1,excluded:1,ungrouped:0,organizations:[{id:'D1',name:'연봉부서',average:'60000000.00',included:1,excluded:0},{id:'D2',name:'결측부서',average:null,included:0,excluded:1}]};
 await send('전체 부서의 평균 연봉을 비교해줘');
 const salaryTable=flat(tree).find(n=>n.props['aria-label']==='부서별 평균 계약 기본연봉 결과');assert.ok(salaryTable);assert.match(text(salaryTable),/60,000,000.00원/);assert.match(text(salaryTable),/자료 없음/);assert.match(text(salaryTable),/2024-12-31/);assert.match(text(salaryTable),/하위 팀 포함/);assert.match(text(tree),/77명/);
 assert.deepEqual(flat(salaryTable).find(n=>typeof n.type==='function'&&n.type.name==='DepartmentComparisonChart').props.result.organizations,response.organizations);
 for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide']){
  listeners.get(event)();tree=render();assert.doesNotMatch(text(tree),/77명|88명|서버가 반환한 조직|영업부|SYN-E1/);assert.ok(!flat(tree).some(n=>typeof n.type==='function'&&['EmployeeReport','AnalysisResult','DepartmentComparisonChart'].includes(n.type.name)));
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
  Explanation:'Explanation',Alert:'Alert',Button:'Button',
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
 const context=vm.createContext({useState:initial=>[typeof initial==='function'?initial():initial,()=>{}],useRef:initial=>({current:initial}),React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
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

test('performance displays existing source values and separates details from synthetic value',async()=>{
 const {transformWithOxc}=await import('vite');const context=vm.createContext({ProgressBar:'ProgressBar',React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
 const source='const shown='+fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').split('const shown=')[1];
 vm.runInContext((await transformWithOxc(source,'Performance.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=PerformanceResult;',context);
 const a={organization:'SALES',asOf:'2025-12-31',start:'2025-01-01',end:'2026-01-01',amountBasis:'성과 금액 자료 없음',source:'기존 EMP3',frames:[{period:'Q1',start:'2025-01-01',end:'2025-04-01',groups:[{organizationId:'SALES',model:'S1',count:1,mean:'80'}],rows:[{preview:{metricDefinitions:[{CODE:'M1',NAME:'계약 목표',UNIT:'건'}],inputs:[{metric:'M1',target:'100',actual:'80',state:'ESTIMATED'}],calculation:{trace:[{metric:'M1',applied:'80',provenance:'estimated'}]}}}]}]};
 const tree=context.render({analysis:a}),output=text(tree);
 for(const expected of ['SALES','2025-01-01','계약 목표','100','80','추정값','확정 평가가 아닙니다','금액 자료 없음'])assert.ok(output.includes(expected),expected);
 const details=flat(tree).filter(n=>n.type==='details');assert.equal(details.length,2);assert.ok(!details.some(n=>n.props.open));
 a.economics={complete:true,value:'123',currency:'KRW',basis:'기존 계산'};
 assert.match(text(context.render({analysis:a})),/123.*실제 매출액이 아닙니다/);
});

test('performance graphs use observed comparable sources and put original table inside collapsed details',async()=>{
 const {transformWithOxc}=await import('vite');const context=vm.createContext({ProgressBar:'ProgressBar',React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
 const source='const shown='+fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').split('const shown=')[1];
 vm.runInContext((await transformWithOxc(source,'Performance.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=PerformanceResult;',context);
 const frame=(id,actual,state='OBSERVED')=>({period:id,start:id==='Q1'?'2025-01-01':'2025-04-01',end:id==='Q1'?'2025-04-01':'2025-07-01',groups:[],rows:[{employee:'E1',model:'MANAGER',preview:{modelDefinition:{CODE:'MANAGER',VERSION:1},metricDefinitions:[{CODE:'13.1',NAME:'부서 목표 달성',UNIT:'목표 대비',CALC_TYPE:'INCREASE',VERSION:1}],inputs:[{metric:'13.1',target:'100',actual,state}],calculation:{trace:[{metric:'13.1',applied:'105'}]}}}]});
 const a={organization:'SALES',start:'2025-01-01',end:'2026-01-01',asOf:'2025-12-31',economics:{complete:true,value:'9999999',currency:'KRW'},frames:[frame('Q1','80'),frame('Q2','110')]};
 let tree=context.render({analysis:a}),nodes=flat(tree);
 assert.equal(nodes.filter(n=>n.type==='ProgressBar').length,4);assert.equal(nodes.filter(n=>n.type==='circle').length,2);
 const svg=nodes.find(n=>n.type==='svg');assert.doesNotMatch(text(svg),/9,999,999/);assert.match(text(tree),/상회했습니다/);
 const detail=nodes.find(n=>n.type==='details');assert.ok(!detail.props.open);assert.equal(nodes.filter(n=>n.type==='table').length,flat(detail).filter(n=>n.type==='table').length+1);assert.equal(nodes.filter(n=>n.props.className==='table-responsive emp-performance-period-table').length,1);
 a.frames[1].rows[0].preview.modelDefinition.VERSION=2;tree=context.render({analysis:a});assert.equal(flat(tree).filter(n=>n.type==='svg').length,0);assert.match(text(tree),/자료 부족/);
 a.frames=[frame('Q1',null),frame('Q2','110','ESTIMATED')];tree=context.render({analysis:a});assert.equal(flat(tree).filter(n=>n.type==='ProgressBar'||n.type==='svg').length,0);assert.match(text(tree),/판단할 수 없습니다/);
 a.frames=[frame('Q1','0','OBSERVED_ZERO'),frame('Q2','110')];tree=context.render({analysis:a});assert.equal(flat(tree).filter(n=>n.type==='circle').length,2);
});

test('visual expansion reuses the same authorized children and closes back to preview',async()=>{
 const {transformWithOxc}=await import('vite');let expanded=false;
 const context=vm.createContext({useState:()=>[expanded,next=>expanded=next],Button:'Button',Modal:Object.assign('Modal',{Header:'Header',Title:'Title',Body:'Body',Footer:'Footer'}),React:{createElement:(type,props,...children)=>({type,props:props??{},children})}});
 const source='const shown='+fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').split('const shown=')[1];
 vm.runInContext((await transformWithOxc(source,'Expand.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=ExpandableVisual;',context);
 const content={type:'svg',props:{},children:['서버 값 314.37']},props={label:'실적 추세',children:content};
 let tree=context.render(props);assert.equal(flat(tree).filter(n=>n.type===context.Modal).length,0);
 let prevented=false;flat(tree).find(n=>n.props.role==='button').props.onKeyDown({key:'Enter',preventDefault:()=>prevented=true});assert.ok(prevented);
 tree=context.render(props);let modal=flat(tree).find(n=>n.type===context.Modal);assert.ok(modal.props.show);assert.equal(flat(modal).find(n=>n.type==='Body').children[1],content);
 modal.props.onHide();tree=context.render(props);assert.equal(flat(tree).filter(n=>n.type===context.Modal).length,0);assert.match(text(tree),/서버 값 314.37/);
 flat(tree).find(n=>n.props.className==='emp-visual-preview').props.onClick();tree=context.render(props);flat(tree).find(n=>n.type==='Button').props.onClick();assert.equal(expanded,false);
});


const employeeCardIds=['profile','quality','observations','stored','compensation','economics'];
const employeeCardKey='emp3.employee-report.card-order.v1';
const employeeCardFixture=overrides=>({
 employee:{id:'FIX-E1',name:'합성 직원',code:'SYN-FIX-E1',organization:'합성 부서'},
 asOf:'2025-12-31',start:'2025-01-01',end:'2026-01-01',synthetic:true,
 permissions:{APPRAISAL_READ:true,COMPENSATION_READ:true},evaluations:[],
 observations:[{METRIC_ID:'PRIVATE_OBSERVATION',PERIOD_ID:'Q1',TARGET:'100',ACTUAL:'91',STATE:'OBSERVED'}],
 storedEvaluations:[{EVALUATION_STATE:'FINAL',APPRAISAL_STATE:'RELEASED',SCORE:'PRIVATE_SCORE'}],
 compensation:[{AMOUNT:'PRIVATE_SALARY',CURRENCY:'KRW',FREQUENCY:'YEAR',STATE:'OBSERVED',VALID_FROM:'2025-01-01'}],
 economicAvailable:true,contribution:{economics:{start:'2025-01-01',end:'2026-01-01',currency:'KRW',costComplete:true,
 contributions:{DIRECT:'11',INDIRECT:'12',STRATEGIC:'13'},salaryAccrual:'14',totalCost:'15',economics:{salaryEfficiency:'1.2',costEfficiency:'1.1'}},
 trace:[{kind:'DIRECT',outcomeValue:'PRIVATE_OUTCOME',share:'.5',allocated:'5',currency:'KRW',formula:'server formula'}]},...overrides
});
async function employeeReportView({saved=null,storageMode='ok',storage}={}){
 const {transformWithOxc}=await import('vite');const slots=[],writes=[];let cursor=0;
 const memory=storage??{getItem:()=>saved,setItem:(key,value)=>{if(storageMode==='read-only')throw Error('blocked');saved=value;writes.push({key,value});}};
 const window={};Object.defineProperty(window,'localStorage',{get(){if(storageMode==='blocked')throw Error('blocked');return memory;}});
 const context=vm.createContext({...(storageMode==='missing-window'?{}:{window}),
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},
  useState(initial){const i=cursor++;if(!(i in slots))slots[i]=typeof initial==='function'?initial():initial;return[slots[i],next=>slots[i]=typeof next==='function'?next(slots[i]):next];},
  useRef(initial){const i=cursor++;if(!(i in slots))slots[i]={current:initial};return slots[i];}
 });
 const source='const shown='+fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').split('const shown=')[1];
 vm.runInContext((await transformWithOxc(source,'EmployeeCards.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=EmployeeReport;',context);
 return {writes,storage:memory,render(report=employeeCardFixture()){cursor=0;return context.render({report});}};
}
const employeeCards=tree=>flat(tree).filter(n=>typeof n.props['data-employee-card']==='string');
const employeeOrder=tree=>employeeCards(tree).map(n=>n.props['data-employee-card']);
const employeeButton=(tree,label)=>flat(tree).find(n=>n.type==='button'&&n.props['aria-label']===label);

test('employee report puts all six authorized cards in one unlimited result grid',async()=>{
 const view=await employeeReportView(),tree=view.render(),grids=flat(tree).filter(n=>n.props.className==='emp-result-grid');
 assert.equal(grids.length,1);assert.deepEqual(employeeOrder(grids[0]),employeeCardIds);
 for(const card of employeeCards(grids[0]))assert.equal(flat(card).filter(n=>typeof n.type==='function'&&n.type.name==='ExpandableVisual').length,1);
 assert.ok(employeeButton(tree,'직원 기본정보 위로 이동').props.disabled);
 assert.ok(employeeButton(tree,'기여도·보수 대비 효율 아래로 이동').props.disabled);
 assert.match(text(tree),/계약액 \(발생액과 구분\)/);assert.match(text(tree),/직접 기여 11 \/ 간접 기여 12 \/ 전략 기여 13/);
});

test('employee card buttons move cards and persist only fixed IDs',async()=>{
 const view=await employeeReportView();let tree=view.render();
 employeeButton(tree,'직원 기본정보 아래로 이동').props.onClick();tree=view.render();
 assert.deepEqual(employeeOrder(tree),['quality','profile','observations','stored','compensation','economics']);
 employeeButton(tree,'보수 위로 이동').props.onClick();tree=view.render();
 assert.deepEqual(employeeOrder(tree),['quality','profile','observations','compensation','stored','economics']);
 assert.equal(view.writes.length,2);
 for(const write of view.writes){assert.equal(write.key,employeeCardKey);assert.deepEqual([...JSON.parse(write.value)].sort(),[...employeeCardIds].sort());assert.doesNotMatch(write.value,/PRIVATE_|합성|SYN-|2025|salary|employee/);}
});

test('employee card order restores across fresh mounts and reset persists the default',async()=>{
 const saved=JSON.stringify([...employeeCardIds].reverse()),first=await employeeReportView({saved});let tree=first.render();
 assert.deepEqual(employeeOrder(tree),[...employeeCardIds].reverse());
 employeeButton(tree,'기여도·보수 대비 효율 아래로 이동').props.onClick();
 const second=await employeeReportView({storage:first.storage});tree=second.render();
 assert.deepEqual(employeeOrder(tree),['compensation','economics','stored','observations','quality','profile']);
 flat(tree).find(n=>n.type==='button'&&text(n)==='기본 순서 복원').props.onClick();tree=second.render();
 assert.deepEqual(employeeOrder(tree),employeeCardIds);
 const third=await employeeReportView({storage:first.storage});assert.deepEqual(employeeOrder(third.render()),employeeCardIds);
});

test('employee card missing malformed duplicate unknown and data-bearing preferences fall back safely',async()=>{
 for(const saved of [null,'not-json','null','{}','[]',JSON.stringify(['profile']),JSON.stringify(Array(6).fill('profile')),
  JSON.stringify([...employeeCardIds.slice(0,5),'unknown']),JSON.stringify({employee:'PRIVATE_NAME',order:employeeCardIds}),JSON.stringify([...employeeCardIds, 'PRIVATE_SALARY'])]){
  const view=await employeeReportView({saved});assert.deepEqual(employeeOrder(view.render()),employeeCardIds);assert.equal(view.writes.length,0);
 }
});

test('employee cards still move and reset when storage reads or writes are blocked',async()=>{
 for(const storageMode of ['blocked','read-only','missing-window']){
  const view=await employeeReportView({storageMode});let tree=view.render();
  employeeButton(tree,'직원 기본정보 아래로 이동').props.onClick();tree=view.render();assert.equal(employeeOrder(tree)[0],'quality');
  flat(tree).find(n=>n.type==='button'&&text(n)==='기본 순서 복원').props.onClick();assert.deepEqual(employeeOrder(view.render()),employeeCardIds);
 }
});

test('employee card reordering never exposes denied appraisal compensation or economics data',async()=>{
 const view=await employeeReportView(),report=employeeCardFixture({permissions:{APPRAISAL_READ:false,COMPENSATION_READ:false},economicAvailable:false});let tree=view.render(report);
 assert.deepEqual(employeeOrder(tree),['profile','quality','compensation','economics']);
 assert.doesNotMatch(text(tree),/PRIVATE_OBSERVATION|PRIVATE_SCORE|PRIVATE_SALARY|PRIVATE_OUTCOME/);
 assert.match(text(tree),/평가 조회 권한 없음/);assert.match(text(tree),/보수 조회 권한 없음/);
 employeeButton(tree,'평가·성과·자료 품질 아래로 이동').props.onClick();tree=view.render(report);
 assert.deepEqual(employeeOrder(tree),['profile','compensation','quality','economics']);
 assert.doesNotMatch(text(tree),/PRIVATE_OBSERVATION|PRIVATE_SCORE|PRIVATE_SALARY|PRIVATE_OUTCOME/);
 const allowed=view.render(employeeCardFixture());assert.equal(employeeCards(allowed).length,6);
 const empty=view.render(employeeCardFixture({storedEvaluations:[]}));assert.ok(!employeeOrder(empty).includes('stored'));
});

test('native card dragging uses IDs only and ignores external or cancelled drags',async()=>{
 const view=await employeeReportView();let tree=view.render(),transfers=[],stopped=0;
 const event={dataTransfer:{setData:(type,value)=>transfers.push([type,value])},preventDefault(){},stopPropagation(){stopped++;}};
 employeeCards(tree).at(-1).props.onDrop(event);assert.deepEqual(employeeOrder(view.render()),employeeCardIds);
 employeeButton(tree,'직원 기본정보 드래그하여 이동').props.onDragStart(event);
 employeeCards(tree).at(-1).props.onDragOver(event);assert.equal(event.dataTransfer.dropEffect,'move');
 employeeCards(tree).at(-1).props.onDrop(event);tree=view.render();
 assert.deepEqual(employeeOrder(tree),['quality','observations','stored','compensation','economics','profile']);
 assert.deepEqual(transfers,[['text/plain','profile']]);assert.ok(stopped>=2);
 employeeButton(tree,'보수 드래그하여 이동').props.onDragStart(event);
 employeeButton(tree,'보수 드래그하여 이동').props.onDragEnd();
 employeeCards(tree)[0].props.onDrop(event);assert.deepEqual(employeeOrder(view.render()),employeeOrder(tree));
});

test('reordering retains the original report content and expandable preview children',async()=>{
 const view=await employeeReportView(),report=employeeCardFixture(),snapshot=JSON.stringify(report);let tree=view.render(report);
 const originals=new Map(employeeCards(tree).map(card=>[card.props['data-employee-card'],text(card)]));
 employeeButton(tree,'보수 아래로 이동').props.onClick();tree=view.render(report);
 for(const card of employeeCards(tree)){
  assert.equal(text(card),originals.get(card.props['data-employee-card']));
  const visual=flat(card).find(n=>typeof n.type==='function'&&n.type.name==='ExpandableVisual');assert.ok(visual.props.label);assert.ok(visual.children.length);
 }
 assert.equal(JSON.stringify(report),snapshot);
});


async function standaloneChatView(initialProps={}){
 const {transformWithOxc}=await import('vite'),{createConversation,initialConversation}=await import('./countConversation.js');
 const slots=[],jobs=[],events=new Map(),resets=[],turns=[];let cursor=0,focusCount=0,props={dataset:'SYN-fixture',asOf:'2025-12-31',standalone:true,...initialProps};
 const pending=()=>{let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b;});return{promise,resolve,reject};};
 const context=vm.createContext({createConversation,initialConversation,
  api:{reset:signal=>{const p=pending();resets.push({...p,signal});return p.promise;},turn:(body,signal)=>{const p=pending();turns.push({...p,body,signal});return p.promise;}},
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},
  Explanation:'Explanation',Alert:'Alert',Button:'Button',Form:Object.assign('Form',{Label:'Label',Control:'Control'}),
  window:{addEventListener:(name,fn)=>events.set(name,fn),removeEventListener:name=>events.delete(name)},
  useState(initial){const i=cursor++;if(!(i in slots))slots[i]=typeof initial==='function'?initial():initial;return[slots[i],value=>slots[i]=typeof value==='function'?value(slots[i]):value];},
  useRef(initial){const i=cursor++;if(!(i in slots))slots[i]={current:initial};return slots[i];},
  useEffect(fn,deps){const i=cursor++,old=slots[i];if(!old||deps.some((v,j)=>v!==old.deps[j]))jobs.push(()=>{old?.cleanup?.();slots[i]={deps,cleanup:fn()};});}
 });
 const source=fs.readFileSync(__dirname+'/EmpCountChatbot.jsx','utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext((await transformWithOxc(source,'StandaloneChat.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=EmpCountChatbot;',context);
 const render=()=>{cursor=0;const tree=context.render(props),control=flat(tree).find(n=>n.props.id==='emp-count-input');if(control?.props.ref)control.props.ref.current={focus:()=>focusCount++};while(jobs.length)jobs.shift()();return tree;};
 const settle=async()=>{for(let i=0;i<6;i++){await Promise.resolve();render();}return render();};
 const input=()=>flat(render()).find(n=>n.props.id==='emp-count-input');
 render();
 return{render,settle,input,resets,turns,events,get focusCount(){return focusCount;},setProps(next){props={...props,...next};return render();},type(value){input().props.onChange({target:{value}});return render();},
  submit(){return flat(render()).find(n=>n.props.onSubmit).props.onSubmit({preventDefault(){}});},dispose(){for(const slot of slots)slot?.cleanup?.();}};
}

test('standalone chat initializes once automatically and focuses only after reset success',async()=>{
 const s=await standaloneChatView();assert.equal(s.resets.length,1);assert.equal(s.input().props.disabled,true);assert.equal(s.focusCount,0);
 s.resets[0].resolve({data:{status:'RESET',revision:0}});await s.settle();
 assert.equal(s.input().props.disabled,false);assert.equal(s.focusCount,1);
 await s.settle();assert.equal(s.resets.length,1);assert.equal(s.focusCount,1);
 assert.ok(flat(s.render()).some(n=>n.props.className==='emp-count-chat emp-count-standalone'));
 s.dispose();
});

test('standalone reset failure stays locked with an explicit retry and no automatic loop',async()=>{
 const s=await standaloneChatView();s.resets[0].reject({response:{status:503}});await s.settle();
 assert.equal(s.input().props.disabled,true);assert.equal(s.resets.length,1);assert.equal(s.focusCount,0);
 const retry=flat(s.render()).find(n=>n.type==='Button'&&text(n)==='초기화 다시 시도');assert.ok(retry);
 const task=retry.props.onClick();assert.equal(s.resets.length,2);
 s.resets[1].resolve({data:{status:'RESET',revision:0}});await task;await s.settle();
 assert.equal(s.input().props.disabled,false);assert.equal(s.focusCount,1);s.dispose();
});

test('standalone auth failures and invalidation events never auto-reset or revive the session',async()=>{
 for(const code of [401,403]){
  const s=await standaloneChatView();s.resets[0].reject({response:{status:code}});await s.settle();await s.settle();
  assert.equal(s.resets.length,1);assert.equal(s.input().props.disabled,true);assert.equal(s.focusCount,0);s.dispose();
 }
 for(const event of ['erp-emp3-invalidated','erp-auth-changed','pagehide']){
  const s=await standaloneChatView();s.resets[0].resolve({data:{status:'RESET',revision:0}});await s.settle();
  s.type('직원 수');const task=s.submit();assert.equal(s.turns.length,1);s.events.get(event)();await s.settle();
  assert.equal(s.turns[0].signal.aborted,true);
  s.turns[0].resolve({data:{status:'COUNT_RESULT',revision:1,organization:'LATE_PRIVATE',asOf:'2025-12-31',headcount:77,countBasis:'fixture',synthetic:true}});
  await task;await s.settle();assert.equal(s.resets.length,1);assert.equal(s.input().props.disabled,true);assert.doesNotMatch(text(s.render()),/LATE_PRIVATE/);s.dispose();
 }
});

test('standalone permission recheck disables input and clearing it does not auto-reset',async()=>{
 const s=await standaloneChatView();s.resets[0].resolve({data:{status:'RESET',revision:0}});await s.settle();s.type('직원 수');
 s.setProps({authChecking:true});await s.settle();assert.equal(s.input().props.disabled,true);
 const task=s.submit();await task;assert.equal(s.turns.length,0);
 s.setProps({authChecking:false});await s.settle();assert.equal(s.resets.length,1);assert.equal(s.input().props.disabled,true);s.dispose();
});

test('standalone Enter submits while Shift Enter IME composition and key repeat do not',async()=>{
 const s=await standaloneChatView();s.resets[0].resolve({data:{status:'RESET',revision:0}});await s.settle();s.type('직원 수');
 let requested=0,prevented=0;const press=extra=>s.input().props.onKeyDown({key:'Enter',preventDefault(){prevented++;},currentTarget:{form:{requestSubmit(){requested++;}}},...extra});
 press({});assert.equal(requested,1);assert.equal(prevented,1);
 for(const extra of [{shiftKey:true},{isComposing:true},{nativeEvent:{isComposing:true}},{keyCode:229},{nativeEvent:{keyCode:229}},{key:'a'}]){press(extra);assert.equal(requested,1);assert.equal(prevented,1);}
 press({repeat:true});press({nativeEvent:{repeat:true}});assert.equal(requested,1);assert.equal(prevented,3);
 s.events.get('erp-auth-changed')();await s.settle();press({});assert.equal(requested,1);s.dispose();
});

test('standalone submit button still sends once and rapid duplicate submits are rejected',async()=>{
 const s=await standaloneChatView();s.resets[0].resolve({data:{status:'RESET',revision:0}});await s.settle();s.type('직원 수');
 const form=flat(s.render()).find(n=>n.props.onSubmit),send=flat(form).find(n=>n.type==='Button'&&n.props.type==='submit');assert.ok(send);assert.equal(send.props.disabled,false);
 const first=form.props.onSubmit({preventDefault(){}}),second=form.props.onSubmit({preventDefault(){}});
 assert.equal(s.turns.length,1);s.turns[0].resolve({data:{status:'UNSUPPORTED',revision:1}});await Promise.all([first,second]);await s.settle();s.dispose();
});
