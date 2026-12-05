const {test}=require('node:test');const assert=require('node:assert/strict');const fs=require('node:fs');const path=require('node:path');const vm=require('node:vm');
const flatten=n=>Array.isArray(n)?n.flatMap(flatten):n&&typeof n==='object'?[n,...flatten(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
test('audit UI validates filters, renders text without HTML injection, paginates and cancels on cleanup',async()=>{
 const {transformWithOxc}=await import('vite');const states=[],effects=[],calls=[];let cursor=0;
 const context=vm.createContext({AbortController,React:{createElement:(type,props,...children)=>({type,props:props||{},children})},Alert:'Alert',Button:'Button',Table:'Table',Form:Object.assign('Form',{Group:'Group',Label:'Label',Control:'Control',Select:'Select'}),
 useState(v){let i=cursor++;if(!(i in states))states[i]=v;return[states[i],next=>states[i]=typeof next==='function'?next(states[i]):next];},useRef(v){let i=cursor++;if(!(i in states))states[i]={current:v};return states[i];},useEffect(fn){effects.push(fn);},
 getAuditEntries:async(params,signal)=>{calls.push({params,signal});return{data:{rows:[{id:1,occurredAt:'UTC',domain:'EMP',action:'UPDATE',result:'SUCCESS',reason:'NONE',summary:'<script>synthetic</script>'}],total:30}};}});
 const source=fs.readFileSync(path.join(__dirname,'admin/AuditLog.jsx'),'utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext((await transformWithOxc(source,'AuditLog.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=AuditLog;',context);
 const view=()=>{cursor=0;effects.length=0;return context.view();};view();const cleanup=effects[0]();for(let i=0;i<8;i++)await Promise.resolve();
 assert.match(text(view()),/30건/);assert.match(text(view()),/<script>synthetic<\/script>/);assert.ok(flatten(view()).every(n=>!n.props.dangerouslySetInnerHTML));
 const next=flatten(view()).find(n=>n.type==='Button'&&text(n)==='다음 감사');assert.equal(next.props.disabled,false);next.props.onClick();assert.equal(states[1].page,1);
 const actor=flatten(view()).find(n=>n.props.id==='audit-actor'&&n.type==='Control');actor.props.onChange({target:{value:'invalid'}});
 flatten(view()).find(n=>n.props.onSubmit).props.onSubmit({preventDefault(){}});assert.match(text(view()),/양의 정수/);cleanup();assert.equal(calls[0].signal.aborted,true);
});
