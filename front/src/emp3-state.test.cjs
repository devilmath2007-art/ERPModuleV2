const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const flat=n=>Array.isArray(n)?n.flatMap(flat):n&&typeof n==='object'?[n,...flat(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
async function screen(initialDenied=false,popupWindow={}){
 const {transformWithOxc}=await import('vite');const slots=[],jobs=[],events=new Map(),timers=new Map();let cursor=0,now=100000,deny=initialDenied,held,hold=false,calls=0,props={};
 let metadata={dataset:'SYN-full-009a46312bca',latestAsOf:'2025-12-31',version:0,accessRevision:'scope-A',capabilities:['HR_PROFILE_READ','APPRAISAL_READ'],resources:{period:{read:true},metric:{read:true},model:{read:true},model_item:{read:true},job:{read:true},project:{read:true},appraisal:{read:true,inspect:false}}};
 const context=vm.createContext({AbortController,URLSearchParams,Date:{now:()=>now},accessStamp:(await import('./emp3/accessState.js')).accessStamp,
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},Alert:'Alert',Badge:'Badge',Button:'Button',Nav:{Item:'Item',Link:'Link'},Form:{Group:'Group',Label:'Label',Control:'Control',Select:'Select'},EvaluationPanel:'EvaluationPanel',OrganizationChart:'OrganizationChart',BusinessTable:'BusinessTable',ManpowerPanel:'ManpowerPanel',RecordEditor:'RecordEditor',ManagementDialog:'ManagementDialog',sections:[],
  localStorage:{getItem:()=>null,setItem(){}},document:{visibilityState:'visible',documentElement:{getAttribute(){return null},setAttribute(){},removeAttribute(){}},addEventListener:(n,f)=>events.set(n,f),removeEventListener:n=>events.delete(n)},window:{matchMedia:()=>({matches:false,addEventListener(){},removeEventListener(){}}),addEventListener:(n,f)=>events.set(n,f),removeEventListener:n=>events.delete(n),...popupWindow},setInterval:(f,ms)=>{timers.set(ms,f);return ms},clearInterval:id=>timers.delete(id),
  useState(initial){const i=cursor++;if(!(i in slots))slots[i]=typeof initial==='function'?initial():initial;return[slots[i],v=>slots[i]=typeof v==='function'?v(slots[i]):v]},useRef(initial){const i=cursor++;if(!(i in slots))slots[i]={current:initial};return slots[i]},
  useEffect(fn,deps){const i=cursor++,old=slots[i];if(!old||deps.some((d,j)=>d!==old.deps[j]))jobs.push(()=>{old?.cleanup?.();slots[i]={deps,cleanup:fn()}})},
  api:{context:async(d,p,signal)=>{calls++;if(deny)throw{response:{status:403}};if(hold){hold=false;return new Promise(resolve=>held={resolve,signal})}return{data:structuredClone(metadata)}},chart:async()=>({data:{organizations:[{id:'A'}],employees:[]}}),records:async()=>({data:{rows:[],next:''}})}
 });
 const src=fs.readFileSync(__dirname+'/emp3/Emp3.jsx','utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');vm.runInContext((await transformWithOxc(src,'Emp3.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=Emp3',context);
 context.EmpCountChatbot='EmpCountChatbot';
 const render=()=>{cursor=0;const node=context.view(props);while(jobs.length)jobs.shift()();return node};
 const settle=async()=>{for(let i=0;i<8;i++){await new Promise(r=>setImmediate(r));render()}return render()};
 render();await settle();return{render,settle,events,timers,setProps(value){props=value;},get calls(){return calls},get held(){return held},metadata,deny(){deny=true},allow(){deny=false},hold(){hold=true},tick(){now+=60001;timers.get(60000)()},async analysis(){flat(render()).find(n=>n.type==='Link'&&text(n)==='평가·통계 분석').props.onClick();await settle()},child(){return flat(render()).find(n=>n.type==='EvaluationPanel')},async probe(){events.get('erp-emp3-check')();await settle()}};
}
test('chatbot grant revoke controls popup launcher while preserving EMP3 analysis graph and references',async()=>{
  const s=await screen();await s.analysis();const before=s.child(),calls=s.calls;
  const launcher=()=>flat(s.render()).find(n=>n.type==='Button'&&text(n)==='ERP AI 챗봇 열기');
  s.setProps({chatbotAllowed:true,chatbotRevision:'first'});await s.settle();assert.ok(launcher());
  s.setProps({chatbotAllowed:false,chatbotRevision:'revoked'});await s.settle();assert.equal(launcher(),undefined);
  s.setProps({chatbotAllowed:true,chatbotRevision:'regranted'});await s.settle();assert.ok(launcher());
  assert.equal(s.child().props.key,before.props.key);assert.equal(s.child().props.graph,before.props.graph);assert.equal(s.child().props.references,before.props.references);assert.equal(s.calls,calls);
});

test('first grant and SSE reconnect reload even when no previous scope exists',async()=>{
 const s=await screen(true);assert.match(text(s.render()),/민감정보를 표시하지 않습니다/);const calls=s.calls;s.allow();await s.probe();assert.ok(s.calls>calls);assert.doesNotMatch(text(s.render()),/민감정보를 표시하지 않습니다/);
 s.deny();s.events.get('erp-emp3-invalidated')();await s.settle();assert.match(text(s.render()),/민감정보를 표시하지 않습니다/);s.allow();s.events.get('erp-emp3-invalidated')();await s.settle();assert.doesNotMatch(text(s.render()),/민감정보를 표시하지 않습니다/);
});
test('same metadata over several real timer callbacks preserves child identity, graph and reference identities',async()=>{const s=await screen();await s.analysis();const before=s.child();for(let i=0;i<4;i++){s.tick();await s.settle();const after=s.child();assert.equal(after.props.key,before.props.key);assert.equal(after.props.graph,before.props.graph);assert.equal(after.props.references,before.props.references)}assert.ok(s.calls>=6);assert.ok(s.timers.has(60000));});
test('ordinary reconnect and repeated current-user validation verify without clearing analysis',async()=>{const s=await screen();await s.analysis();const before=s.child();await s.probe();s.events.get('erp-current-user')();await s.settle();assert.equal(s.child().props.key,before.props.key);assert.equal(s.child().props.references,before.props.references)});
test('changing only chart date keeps evaluation identity and the same metric reference array',async()=>{const s=await screen();await s.analysis();const before=s.child();flat(s.render()).find(n=>n.type==='Control'&&n.props.value==='2025-12-31').props.onChange({target:{value:'2024-12-31'}});await s.settle();assert.equal(s.child().props.key,before.props.key);assert.equal(s.child().props.references.metric,before.props.references.metric)});
test('same capabilities with changed row-scope revision invalidates cached sensitive children',async()=>{const s=await screen();await s.analysis();const before=s.child();s.metadata.accessRevision='scope-B';await s.probe();assert.notEqual(s.child().props.key,before.props.key)});
test('a late same-scope probe cannot restore sensitive information after true invalidation and denial',async()=>{const s=await screen();await s.analysis();s.hold();s.events.get('erp-emp3-check')();await s.settle();const old=s.held;s.deny();s.events.get('erp-emp3-invalidated')();await s.settle();assert.equal(old.signal.aborted,true);old.resolve({data:s.metadata});await s.settle();assert.equal(s.child(),undefined);assert.match(text(s.render()),/민감정보를 표시하지 않습니다/)});
test('canonical authorization comparison ignores object and capability ordering but includes row revision',async()=>{const {accessStamp}=await import('./emp3/accessState.js');assert.equal(accessStamp({capabilities:['B','A'],resources:{b:{read:true},a:{read:false}},accessRevision:'1'}),accessStamp({accessRevision:'1',resources:{a:{read:false},b:{read:true}},capabilities:['A','B']}));assert.notEqual(accessStamp({accessRevision:'1'}),accessStamp({accessRevision:'2'}))});
test('verified EMP3 auth rechecks do not hide the page but transport events still check scope and 401 still clears',async()=>{
 const requests=[],events=new Map(),notifications=[];let checking=0,errors=0,stream;
 const ctx=vm.createContext({AbortController,Event:class{constructor(type){this.type=type}},CustomEvent:class{constructor(type,options){this.type=type;this.detail=options?.detail}},document:{visibilityState:'visible',addEventListener(){},removeEventListener(){}},window:{dispatchEvent:e=>notifications.push(e.type),addEventListener:(n,f)=>events.set(n,f),removeEventListener(){}},setInterval:()=>1,clearInterval(){},getCurrentUser:()=>new Promise((resolve,reject)=>requests.push({resolve,reject})),EventSource:class{constructor(){stream=this;this.events=new Map()}addEventListener(n,f){this.events.set(n,f)}close(){this.closed=true}}});
 vm.runInContext(fs.readFileSync(__dirname+'/api/authState.js','utf8').replace(/^import .*;\r?\n/gm,'').replace('export ','')+'\nglobalThis.watch=watchCurrentUser',ctx);
 const stop=ctx.watch({preserveVerified:true,onChecking:()=>checking++,onUser(){},onError:()=>errors++});const respond=async()=>{requests.at(-1).resolve({data:{username:'same',role:'USER',permissions:[]}});for(let i=0;i<5;i++)await Promise.resolve()};await respond();assert.equal(checking,1);
 events.get('focus')();await respond();assert.equal(checking,1);stream.onerror();await respond();stream.onopen();await respond();assert.equal(checking,1);assert.equal(notifications.filter(n=>n==='erp-emp3-check').length,2);assert.equal(notifications.includes('erp-emp3-invalidated'),false);
 events.get('focus')();requests.at(-1).reject({response:{status:401}});for(let i=0;i<5;i++)await Promise.resolve();assert.equal(errors,1);assert.equal(stream.closed,true);stop();
});


test('chatbot popup requests the available screen area and reuses the named window',async()=>{
 const calls=[],navigations=[];let focused=0;
 const popup={closed:false,location:{href:'about:blank',pathname:'about:blank',replace(url){navigations.push(url);this.href=url;this.pathname='/Emp3ChatbotView';}},focus(){focused++;}};
 const s=await screen(false,{screen:{availWidth:1920,availHeight:1040,availLeft:-1920,availTop:0},open:(...args)=>{calls.push(args);return popup;}});
 s.setProps({chatbotAllowed:true});await s.settle();
 const launch=()=>flat(s.render()).find(n=>n.type==='Button'&&text(n)==='ERP AI 챗봇 열기');
 launch().props.onClick();assert.equal(calls.length,1);assert.equal(calls[0][1],'ERP_EMP3_CHATBOT');
 assert.match(calls[0][2],/width=1920,height=1040,left=-1920,top=0/);assert.match(calls[0][2],/resizable=yes,scrollbars=yes/);
 assert.match(navigations[0],/^\/Emp3ChatbotView\?/);assert.match(navigations[0],/asOf=2025-12-31/);
 launch().props.onClick();assert.equal(calls.length,1);assert.equal(navigations.length,1);assert.equal(focused,2);
});
