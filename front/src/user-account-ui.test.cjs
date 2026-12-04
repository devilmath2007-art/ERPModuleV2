const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const {dom}=require('./testDom.cjs');
const catalog=[{id:81,code:'DEPT_READ',name:'부서 조회'},{id:82,code:'EMP_READ',name:'사원 조회'},{id:83,code:'EMP2_READ',name:'점수 조회'},{id:84,code:'EMP_CREATE',name:'사원 등록'}];
const flatten=n=>Array.isArray(n)?n.flatMap(flatten):n&&typeof n==='object'?[n,...flatten(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
async function screen(){
  const {transformWithOxc}=await import('vite');const states=[],effects=[],calls=[],events=new Map();let cursor=0,ids=[81,82,83],fail=false,confirm=true;
  const context=vm.createContext({React:{createElement:(type,props,...children)=>({type,props:props||{},children})},Button:'Button',Alert:'Alert',Form:{Check:'Check'},
    useState(v){const i=cursor++;if(!(i in states))states[i]=v;return[states[i],next=>states[i]=typeof next==='function'?next(states[i]):next];},
    useRef(v){const i=cursor++;if(!(i in states))states[i]={current:v};return states[i];},useEffect(fn){effects.push(fn);},
    window:{confirm:()=>confirm,addEventListener:(n,f)=>events.set(n,f),removeEventListener:n=>events.delete(n)},
    getUserReads:async()=>({data:{permissions:catalog.filter(p=>ids.includes(p.id)),managed:true}}),getPermissionCatalog:async()=>({data:catalog}),
    saveUserReads:async(id,values)=>{calls.push({id,values:[...values]});if(fail)throw{response:{data:{message:'SQL 적용이 필요합니다.'}}};ids=[...values];},
    promoteUser:async id=>calls.push({promote:id}),
  });
  const code=fs.readFileSync(path.join(__dirname,'admin/UserAccountPolicy.jsx'),'utf8').replace(/^import .*;\r?\n/gm,'').replace('export default ','');
  vm.runInContext((await transformWithOxc(code,'UserAccountPolicy.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=UserAccountPolicy;',context);
  const props={account:{id:7,username:'reader',role:'USER',enabled:true},onChanged:async promoted=>calls.push({changed:promoted}),onDirtyChange(){}};
  const view=()=>{cursor=0;effects.length=0;return context.view(props);};view();effects[0]();for(let i=0;i<8;i++)await Promise.resolve();
  return{view,calls,props,events,setFail:v=>fail=v,setConfirm:v=>confirm=v,button:label=>flatten(view()).find(n=>n.type==='Button'&&text(n)===label),check:id=>flatten(view()).find(n=>n.type==='Check'&&n.props.id===`user-read-${id}`)};
}
test('USER policy shows only three DB-backed READs and supports empty grant selection',async()=>{
  const s=await screen();assert.equal(s.check(84),undefined);for(const id of [81,82,83]){assert.equal(s.check(id).props.checked,true);s.check(id).props.onChange();}
  assert.equal(s.button('OPERATOR로 승급').props.disabled,true);await s.button('조회 권한 저장').props.onClick();
  assert.deepEqual(s.calls[0],{id:7,values:[]});assert.ok([81,82,83].every(id=>!s.check(id).props.checked));assert.match(text(s.view()),/조회 권한을 저장/);
});
test('promotion requires saved state and confirmation, then refreshes parent; policy failure preserves the draft',async()=>{
  const s=await screen();s.setConfirm(false);await s.button('OPERATOR로 승급').props.onClick();assert.equal(s.calls.length,0);
  s.setConfirm(true);await s.button('OPERATOR로 승급').props.onClick();assert.deepEqual(s.calls,[{promote:7},{changed:true}]);
  const failed=await screen();failed.check(82).props.onChange();failed.setFail(true);await failed.button('조회 권한 저장').props.onClick();
  assert.match(text(failed.view()),/SQL 적용/);assert.equal(failed.check(82).props.checked,false);
  failed.props.account.enabled=false;assert.equal(flatten(failed.view()).find(n=>n.type==='fieldset').props.disabled,true);
});
test('developer pending badge updates from latest server count and is removed for other roles',async()=>{
  const {document,nav}=dom();const admin=document.createElement('a');admin.dataset.domainMenu='ADMIN';nav.append(admin);
  const events=new Map();let calls=0,rows=[{},{}];
  const context=vm.createContext({document,window:{addEventListener:(n,f)=>events.set(n,f),removeEventListener:n=>events.delete(n)},getPendingAccounts:async()=>{calls++;return{data:rows};}});
  vm.runInContext(fs.readFileSync(path.join(__dirname,'approvalNotifications.js'),'utf8').replace(/^import .*;\r?\n/gm,'').replace(/export /g,'')+'\nglobalThis.stop=startApprovalNotifications();',context);
  await events.get('erp-current-user')({detail:{role:'USER'}});assert.equal(calls,0);
  await events.get('erp-current-user')({detail:{role:'DEVELOPER'}});assert.match(admin.querySelector('[data-approval-count]').textContent,/2건/);
  rows=[];await events.get('erp-current-user')({detail:{role:'DEVELOPER'}});assert.match(admin.querySelector('[data-approval-count]').textContent,/0건/);
  await events.get('erp-current-user')({detail:null});assert.equal(admin.querySelector('[data-approval-count]'),null);context.stop();assert.equal(events.size,0);
});
