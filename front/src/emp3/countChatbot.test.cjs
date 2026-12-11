const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const flat=node=>Array.isArray(node)?node.flatMap(flat):node&&typeof node==='object'?[node,...flat(node.children)]:[];
const text=node=>Array.isArray(node)?node.map(text).join(''):node&&typeof node==='object'?text(node.children):node==null?'':String(node);
test('actual panel renders confirmation text and only server-provided count metadata',async()=>{
 const {transformWithOxc}=await import('vite'),{createConversation,initialConversation}=await import('./countConversation.js');
 const slots=[],effects=[],listeners=new Map();let cursor=0;
 const context=vm.createContext({createConversation,initialConversation,api:{reset:async()=>({data:{status:'RESET',revision:0}}),turn:async()=>({data:{status:'COUNT_RESULT',revision:1,organization:'서버가 반환한 조직',asOf:'2025-12-31',headcount:77,countBasis:'서버 인원 정의',synthetic:true}})},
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
 listeners.get('erp-emp3-invalidated')();tree=render();assert.doesNotMatch(text(tree),/77명|서버가 반환한 조직/);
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