// Actual watcher + App + chatbot + conversation; all transport and identities are synthetic.
const {test}=require('node:test'),assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const {standaloneChatView,text}=require('./emp3/chatbotTestFixture.cjs');
const user=(patch={})=>({username:'fixture-developer',role:'DEVELOPER',chatbotAllowed:true,chatbotRevision:'r1',permissions:[],...patch});
const pending=()=>{let resolve,reject;const promise=new Promise((a,b)=>{resolve=a;reject=b;});return{promise,resolve,reject,answered:false};};

async function integrated(){
 const {transformWithOxc}=await import('vite');
 const events=new Map(),streams=[],requests=[],slots=[],jobs=[];
 let cursor=0,chat,key,tree;
 const window={location:{search:'?dataset=SYN-fixture&asOf=2025-12-31',href:'http://fixture/Emp3ChatbotView',assign(){}},
  addEventListener:(n,f)=>{if(!events.has(n))events.set(n,new Set());events.get(n).add(f);},
  removeEventListener:(n,f)=>events.get(n)?.delete(f),dispatchEvent:e=>{for(const f of [...(events.get(e.type)??[])])f(e);}};
 const document={visibilityState:'visible',getElementById:()=>({dataset:{page:'chatbot'}}),addEventListener(){},removeEventListener(){}};
 class Event{constructor(type){this.type=type;}}
 class CustomEvent extends Event{constructor(type,options){super(type);this.detail=options?.detail;}}
 const context=vm.createContext({window,document,Event,CustomEvent,URL,URLSearchParams,AbortController,
  setInterval:()=>1,clearInterval(){},syncPermissionNavigation(){},
  EventSource:class{constructor(){this.events=new Map();this.closed=false;streams.push(this);}addEventListener(n,f){this.events.set(n,f);}close(){this.closed=true;}},
  getCurrentUser:signal=>{const d=pending();requests.push({...d,signal});return d.promise;},
  React:{createElement:(type,props,...children)=>({type,props:props??{},children})},EmpCountChatbot:'Chatbot',
  useState(initial){const i=cursor++;if(!(i in slots))slots[i]=initial;return[slots[i],v=>{slots[i]=typeof v==='function'?v(slots[i]):v;}];},
  useEffect(fn,deps){const i=cursor++;if(!slots[i])jobs.push(()=>{slots[i]={cleanup:fn()};});}
 });
 const source=f=>fs.readFileSync(__dirname+'/'+f,'utf8').replace(/^import .*;\r?\n/gm,'');
 vm.runInContext(source('api/authState.js').replace('export ','')+'\n'+
  (await transformWithOxc(source('App.jsx').replace('export default App;',''),'App.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.render=App;',context);
 const renderApp=()=>{cursor=0;tree=context.render();while(jobs.length)jobs.shift()();return tree;};
 async function reconcile(){
  const node=renderApp();
  if(node.type!=='Chatbot'){chat?.dispose();chat=undefined;key=undefined;return;}
  if(!chat||key!==node.props.key){chat?.dispose();key=node.props.key;chat=await standaloneChatView(node.props,{window});}
  else chat.setProps(node.props);
 }
 async function settle(){for(let i=0;i<8;i++){await Promise.resolve();await reconcile();if(chat)await chat.settle();}}
 async function respond(data){const request=requests.find(r=>!r.answered);assert.ok(request,'pending auth request');request.answered=true;request.resolve({data});await settle();}
 async function reset(){assert.ok(chat);const request=chat.resets.at(-1);assert.ok(request,'initial/reset request exists');request.resolve({data:{status:'RESET',revision:0}});await settle();}
 async function count(){chat.type('합성 부서 직원 수');const task=chat.submit();const request=chat.turns.at(-1);assert.ok(request);request.resolve({data:{status:'COUNT_RESULT',revision:request.body.revision+1,organization:'합성 부서',asOf:'2025-12-31',headcount:77,countBasis:'합성 직접 소속',synthetic:true}});await task;await settle();}
 renderApp();
 return{streams,requests,window,settle,respond,reset,count,get chat(){return chat;},get tree(){return tree;},
  dispose(){chat?.dispose();for(const s of slots)s?.cleanup?.();}};
}

for(const mode of ['open','reconnect'])test(`same identity and grants: SSE ${mode} preserves the conversation and resumes input`,async t=>{
 const s=await integrated();t.after(()=>s.dispose());await s.respond(user());await s.reset();await s.count();
 const snapshot=text(s.chat.render());const resets=s.chat.resets.length;
 if(mode==='reconnect'){s.streams.at(-1).onerror();await s.settle();await s.respond(user());}
 s.streams.at(-1).onopen();await s.settle();await s.respond(user());
 assert.deepEqual({conversationPreserved:text(s.chat.render())===snapshot,
  noSilentReset:s.chat.resets.length===resets,inputEnabled:s.chat.input().props.disabled===false},
 {conversationPreserved:true,noSilentReset:true,inputEnabled:true},
 'same-identity verification must preserve history and resume input without a reset');
});

test('account switch disposes previous results and ignores the old account late response',async t=>{
 const s=await integrated();t.after(()=>s.dispose());await s.respond(user());await s.reset();await s.count();
 const old=s.chat;old.type('추가 조회');const task=old.submit();const late=old.turns.at(-1);
 s.window.dispatchEvent({type:'focus'});await s.respond(user({username:'fixture-operator',role:'OPERATOR',chatbotRevision:'r2'}));
 assert.notEqual(s.chat,old);assert.equal(late.signal.aborted,true);assert.doesNotMatch(text(s.chat.render()),/77|합성 부서/);
 late.resolve({data:{status:'COUNT_RESULT',revision:2,organization:'OLD_ACCOUNT_PRIVATE',asOf:'2025-12-31',headcount:99,countBasis:'fixture',synthetic:true}});
 await task;await s.settle();assert.doesNotMatch(text(s.chat.render()),/OLD_ACCOUNT_PRIVATE|99/);
});

test('CHATBOT_USE revoke removes prior results and aborts the pending request and late response',async t=>{
 const s=await integrated();t.after(()=>s.dispose());await s.respond(user());await s.reset();await s.count();
 const old=s.chat;old.type('추가 조회');const task=old.submit(),late=old.turns.at(-1);
 s.streams.at(-1).events.get('permissions-changed')();await s.settle();
 assert.equal(late.signal.aborted,true,'committed permission change cancels before the auth response');
 assert.doesNotMatch(text(s.chat.render()),/77|합성 부서/);
 await s.respond(user({chatbotAllowed:false,chatbotRevision:'r2'}));
 assert.equal(s.chat,undefined);assert.equal(late.signal.aborted,true);assert.doesNotMatch(text(s.tree),/77|합성 부서/);
 late.resolve({data:{status:'COUNT_RESULT',revision:2,organization:'REVOKED_PRIVATE',asOf:'2025-12-31',headcount:99,countBasis:'fixture',synthetic:true}});
 await task;await s.settle();assert.equal(s.chat,undefined);assert.doesNotMatch(text(s.tree),/REVOKED_PRIVATE|99/);
});

test('EMP3 scope invalidation deletes results and blocks the late response',async t=>{
 const s=await integrated();t.after(()=>s.dispose());await s.respond(user());await s.reset();await s.count();
 s.chat.type('추가 조회');const task=s.chat.submit(),late=s.chat.turns.at(-1);
 s.streams.at(-1).events.get('emp3-changed')();await s.settle();
 assert.equal(late.signal.aborted,true);assert.equal(s.chat.input().props.disabled,true);assert.doesNotMatch(text(s.chat.render()),/77|합성 부서/);
 late.resolve({data:{status:'COUNT_RESULT',revision:2,organization:'REVOKED_SCOPE_PRIVATE',asOf:'2025-12-31',headcount:99,countBasis:'fixture',synthetic:true}});
 await task;await s.settle();assert.doesNotMatch(text(s.chat.render()),/REVOKED_SCOPE_PRIVATE|99/);
});

test('first popup mount overlapping auth and SSE verification eventually initializes and enables input',async t=>{
 const s=await integrated();t.after(()=>s.dispose());
 const first=s.requests[0];first.answered=true;first.resolve({data:user()});
 // Auth resolves, then SSE opens before React mounts the standalone child.
 for(let i=0;i<6;i++)await Promise.resolve();
 s.streams.at(-1).onopen();await s.settle();await s.respond(user());
 assert.ok(s.chat.resets.length>0,'first popup must initialize after verification completes');
 await s.reset();assert.equal(s.chat.input().props.disabled,false);
});

test('a response arriving during SSE revalidation waits for verification without a new data request',async t=>{
 const s=await integrated();t.after(()=>s.dispose());await s.respond(user());await s.reset();await s.count();
 s.chat.type('추가 조회');const task=s.chat.submit(),late=s.chat.turns.at(-1);
 s.streams.at(-1).onerror();await s.settle();
 late.resolve({data:{status:'COUNT_RESULT',revision:2,organization:'VERIFIED_LATER',asOf:'2025-12-31',headcount:88,countBasis:'fixture',synthetic:true}});
 await s.settle();assert.doesNotMatch(text(s.chat.render()),/VERIFIED_LATER/);assert.equal(s.chat.input().props.disabled,true);
 const requestCount=s.chat.turns.length;s.chat.type('재확인 중 조회');await s.chat.submit();assert.equal(s.chat.turns.length,requestCount);
 await s.respond(user());await task;await s.settle();
 assert.match(text(s.chat.render()),/VERIFIED_LATER/);assert.match(text(s.chat.render()),/77명/);assert.equal(s.chat.input().props.disabled,false);
});

test('failed revalidation disposes results and cannot release a held late response',async t=>{
 const s=await integrated();t.after(()=>s.dispose());await s.respond(user());await s.reset();await s.count();
 const old=s.chat;old.type('추가 조회');const task=old.submit(),late=old.turns.at(-1);
 s.streams.at(-1).onerror();await s.settle();
 late.resolve({data:{status:'COUNT_RESULT',revision:2,organization:'UNVERIFIED_PRIVATE',asOf:'2025-12-31',headcount:88,countBasis:'fixture',synthetic:true}});
 await s.settle();assert.doesNotMatch(text(s.chat.render()),/UNVERIFIED_PRIVATE/);
 const request=s.requests.find(r=>!r.answered);request.answered=true;request.reject({response:{status:503}});
 await s.settle();await task;assert.equal(s.chat,undefined);assert.equal(late.signal.aborted,true);assert.doesNotMatch(text(s.tree),/77명|UNVERIFIED_PRIVATE/);
});
