const {test}=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs'),vm=require('node:vm');
const flat=n=>Array.isArray(n)?n.flatMap(flat):n&&typeof n==='object'?[n,...flat(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
async function screen(withoutUuid=false){
 const {transformWithOxc}=await import('vite');const slots=[],jobs=[],calls=[];let cursor=0,version=0,enabled=false,configured=true,fail=0,held,account={id:1},holdRead=false,lateRead;
 const context=vm.createContext({Uint8Array,React:{createElement:(type,props,...children)=>({type,props:props??{},children})},Alert:'Alert',Button:'Button',Form:{Check:'Check'},crypto:withoutUuid?{getRandomValues:a=>{a.fill(9);return a}}:{randomUUID:()=>require('node:crypto').randomUUID()},
  useState(initial){const i=cursor++;if(!(i in slots))slots[i]=initial;return[slots[i],v=>slots[i]=typeof v==='function'?v(slots[i]):v]},useRef(initial){const i=cursor++;if(!(i in slots))slots[i]={current:initial};return slots[i]},
  useEffect(fn,deps){const i=cursor++,old=slots[i];if(!old||deps.some((v,j)=>v!==old.deps[j]))jobs.push(()=>{old?.cleanup?.();slots[i]={deps,cleanup:fn()}})},
  getChatbotPermission:async id=>{if(holdRead){holdRead=false;return new Promise(resolve=>lateRead=resolve)}return{data:{accountId:id,enabled,configured,revision:'revision-'+version}}},
  saveChatbotPermission:async(id,body)=>{calls.push({id,body});if(held)await held;if(fail)throw{response:{status:fail}};enabled=body.enabled;version++;return{data:{accountId:id,enabled,configured,revision:'revision-'+version}}}
 });
 const source=fs.readFileSync(__dirname+'/admin/ChatbotPermission.jsx','utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
 vm.runInContext((await transformWithOxc(source,'ChatbotPermission.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=ChatbotPermission',context);
 const render=()=>{cursor=0;const node=context.view({account});while(jobs.length)jobs.shift()();return node};const settle=async()=>{for(let i=0;i<6;i++){await new Promise(r=>setImmediate(r));render()}return render()};
 render();await settle();return{render,settle,calls,toggle(value){flat(render()).find(n=>n.type==='Check').props.onChange({target:{checked:value}})},save(){return flat(render()).find(n=>n.type==='Button').props.onClick()},fail(value){fail=value},configure(value){configured=value},switch(id){account={id};render()},holdRead(){holdRead=true},get lateRead(){return lateRead},defer(){let release;held=new Promise(r=>release=r);return()=>{held=null;release()}}};
}
test('separate permission UI grants and revokes with revision; no ERP access claim',async()=>{const s=await screen();assert.match(text(s.render()),/권한을 부여하지 않습니다/);s.toggle(true);await s.save();assert.equal(s.calls[0].id,1);assert.equal(s.calls[0].body.revision,'revision-0');assert.match(text(s.render()),/현재 상태: 허용/);s.toggle(false);await s.save();assert.equal(s.calls[1].body.revision,'revision-1');assert.match(text(s.render()),/현재 상태: 거부/)});
test('duplicate clicks blocked and uncertain retry preserves request ID',async()=>{const s=await screen();s.toggle(true);s.fail(503);await s.save();const key=s.calls[0].body.requestId;await s.save();assert.equal(s.calls[1].body.requestId,key);s.fail(0);const release=s.defer(),pending=s.save();await s.save();assert.equal(s.calls.length,3);release();await pending;});
test('409 rereads current revision, 403 removes controls and unapplied migration disables changes',async()=>{const s=await screen();s.toggle(true);s.fail(409);await s.save();assert.match(text(s.render()),/충돌/);assert.equal(flat(s.render()).find(n=>n.type==='Check').props.checked,false);s.toggle(true);s.fail(403);await s.save();assert.equal(flat(s.render()).find(n=>n.type==='Check'),undefined);s.configure(false);s.switch(2);await s.settle();assert.equal(flat(s.render()).find(n=>n.type==='Button').props.disabled,true);});
test('LAN UUID fallback and stale account response cannot change selected account',async()=>{const s=await screen(true);s.toggle(true);await s.save();assert.match(s.calls[0].body.requestId,/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/);s.holdRead();s.switch(2);await s.settle();s.switch(4);await s.settle();s.lateRead({data:{enabled:false,configured:true,revision:'wrong-account'}});await s.settle();assert.match(text(s.render()),/현재 상태: 허용/);});
test('App requires allowed DB state plus role, and changing only chatbot preserves workspace key',async()=>{
 const {transformWithOxc}=await import('vite');const slots=[];let cursor=0,observer;
 const source=fs.readFileSync(__dirname+'/App.jsx','utf8').replace(/^import .*;\r?\n/gm,'').replace('export default App;','');
 const context=vm.createContext({React:{createElement:(type,props,...children)=>({type,props:props??{},children})},Emp3:'Emp3',URLSearchParams,
  useState(initial){const i=cursor++;if(!(i in slots))slots[i]=initial;return[slots[i],v=>slots[i]=v]},useEffect(fn){if(!observer)fn()},
  watchCurrentUser:o=>{observer=o;return()=>{}},syncPermissionNavigation(){},document:{getElementById:()=>({dataset:{page:'emp3'}})},window:{location:{search:'',assign(){}}}
 });
 vm.runInContext((await transformWithOxc(source,'App.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=App',context);const render=()=>{cursor=0;return context.view()};render();
 for(const role of ['DEVELOPER','OPERATOR','USER'])for(const allowed of [false,true]){observer.onUser({username:'same',role,chatbotAllowed:allowed,chatbotRevision:'r1'});assert.equal(render().props.chatbotAllowed,allowed&&role!=='USER');assert.equal(render().props.key,'same');}
 observer.onUser({username:'same',role:'OPERATOR',chatbotAllowed:true,chatbotRevision:'r1'});observer.onChatbotChecking();assert.equal(render().props.chatbotAllowed,false);assert.equal(render().props.key,'same');observer.onUser({username:'same',role:'OPERATOR',chatbotAllowed:true,chatbotRevision:'r2'});assert.equal(render().props.chatbotRevision,'r2');
});
test('SSE change, disconnect and reconnect immediately suspend only chatbot before auth refresh',async()=>{
 let stream,suspended=0,checking=0;const requests=[];
 const context=vm.createContext({AbortController,Event:class{constructor(type){this.type=type}},document:{visibilityState:'visible',addEventListener(){},removeEventListener(){}},window:{addEventListener(){},removeEventListener(){},dispatchEvent(){}},setInterval:()=>1,clearInterval(){},getCurrentUser:()=>new Promise(resolve=>requests.push(resolve)),EventSource:class{constructor(){stream=this;this.events=new Map()}addEventListener(n,fn){this.events.set(n,fn)}close(){}}});
 vm.runInContext(fs.readFileSync(__dirname+'/api/authState.js','utf8').replace(/^import .*;\r?\n/gm,'').replace('export ','')+'\nglobalThis.watch=watchCurrentUser',context);
 const stop=context.watch({preserveVerified:true,onUser(){},onError(){},onChecking:()=>checking++,onChatbotChecking:()=>suspended++});const settle=async()=>{requests.at(-1)({data:{username:'same'}});for(let i=0;i<5;i++)await Promise.resolve()};await settle();stream.events.get('permissions-changed')();assert.equal(suspended,1);await settle();stream.onerror();assert.equal(suspended,2);await settle();stream.onopen();assert.equal(suspended,3);await settle();assert.equal(checking,1);stop();
});
