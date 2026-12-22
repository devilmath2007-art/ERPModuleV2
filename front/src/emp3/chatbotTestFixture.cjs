const fs=require('node:fs'),vm=require('node:vm');
const flat=n=>Array.isArray(n)?n.flatMap(flat):n&&typeof n==='object'?[n,...flat(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
async function standaloneChatView(initialProps={},environment={}){
 const {transformWithOxc}=await import('vite'),{createConversation,initialConversation}=await import('./countConversation.js');
 const slots=[],jobs=[],events=new Map(),resets=[],turns=[];let cursor=0,focusCount=0,props={dataset:'SYN-fixture',asOf:'2025-12-31',standalone:true,...initialProps};
 const pending=()=>{let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b;});return{promise,resolve,reject};};
 const context=vm.createContext({createConversation,initialConversation,
  api:{reset:signal=>{const p=pending();resets.push({...p,signal});return p.promise;},turn:(body,signal)=>{const p=pending();turns.push({...p,body,signal});return p.promise;}},
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},
  Explanation:'Explanation',Alert:'Alert',Button:'Button',Form:Object.assign('Form',{Label:'Label',Control:'Control'}),
  window:environment.window??{addEventListener:(name,fn)=>events.set(name,fn),removeEventListener:name=>events.delete(name)},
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


module.exports={standaloneChatView,flat,text};
