const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const operator = {id:2,username:'test-operator',role:'OPERATOR',enabled:true,permissionCount:1};
const developer = {id:1,username:'test-developer',role:'DEVELOPER',enabled:true,permissionCount:0};
const catalog = [{id:9001,code:'DEPT_READ',name:'부서 조회'}, {id:9013,code:'EMP_READ',name:'사원 조회'}];
const flatten = value => Array.isArray(value) ? value.flatMap(flatten) : value && typeof value === 'object' ? [value,...flatten(value.children)] : [];
const text = node => Array.isArray(node) ? node.map(text).join('') : node && typeof node === 'object' ? text(node.children) : node == null ? '' : String(node);
async function screen() {
  const {transformWithOxc}=await import('vite');
  const source=fs.readFileSync(path.join(__dirname,'admin/AccountPermissions.jsx'),'utf8').replace(/^import .*;\r?\n/gm,'').replace('export default AccountPermissions;','');
  const state=[],effects=[],calls=[];let cursor=0,fail=false,confirmed=true,ids=[9001],deferred,account={...operator};
  const context=vm.createContext({React:{createElement:(type,props,...children)=>({type,props:props||{},children})},
    ChatbotPermission:'ChatbotPermission',Emp3AccessGrants:'Emp3AccessGrants',AuditLog:'AuditLog',UserAccountPolicy:'UserAccountPolicy',AccountApprovals:'AccountApprovals',Alert:'Alert',Button:'Button',Table:'Table',Form:{Check:'Check'},
    useState(initial){const i=cursor++;if(!(i in state))state[i]=initial;return[state[i],v=>state[i]=typeof v==='function'?v(state[i]):v];},
    useRef(initial){const i=cursor++;if(!(i in state))state[i]={current:initial};return state[i];},
    useEffect(fn){effects.push(fn);},
    window:{addEventListener(){},removeEventListener(){},confirm:()=>confirmed},
    getAccounts:async()=>({data:[developer,{...account,permissionCount:ids.length}]}),
    getPermissionCatalog:async()=>({data:catalog}),
    getAccountPermissions:async id=>({data:{account:id===1?developer:account,permissions:id===1?[]:catalog.filter(p=>ids.includes(p.id))}}),
    demoteOperator:async id=>{calls.push({demote:id});if(fail)throw Error('mock');if(deferred)await deferred;account={...account,role:'USER'};},
    saveAccountPermissions:async(id,selected)=>{calls.push({id,ids:[...selected]});if(fail)throw Error('mock');if(deferred)await deferred;ids=[...selected];},
  });
  vm.runInContext((await transformWithOxc(source,'AccountPermissions.jsx',{jsx:{runtime:'classic'}})).code+'\nglobalThis.view=AccountPermissions;',context);
  const view=()=>{cursor=0;effects.length=0;return context.view();};
  view();const cleanup=effects[0]();
  const flush=async()=>{for(let i=0;i<10;i++)await Promise.resolve();};await flush();
  return {view,calls,flush,cleanup,setFail:v=>fail=v,setConfirm:v=>confirmed=v,
    defer(){let resolve;deferred=new Promise(r=>resolve=r);return resolve;},
    button(label){return flatten(view()).find(n=>n.type==='Button'&&text(n)===label);},
    check(id){return flatten(view()).find(n=>n.type==='Check'&&n.props.id===`permission-${id}`);}};
}
test('admin lists safe account fields and DB catalog checks, then saves selected IDs and rereads',async()=>{
  const s=await screen();assert.match(text(s.view()),/test-operator.*OPERATOR/);
  await s.button('권한 설정').props.onClick();await s.flush();
  assert.equal(s.check(9001).props.checked,true);assert.equal(s.check(9013).props.checked,false);
  s.check(9013).props.onChange();assert.equal(s.button('권한 저장').props.disabled,false);
  await s.button('권한 저장').props.onClick();await s.flush();
  assert.deepEqual(s.calls,[{id:2,ids:[9001,9013]}]);assert.equal(s.check(9013).props.checked,true);
  assert.equal(s.button('권한 저장').props.disabled,true);assert.match(text(s.view()),/권한을 저장했습니다/);s.cleanup();
});
test('save failure retains draft and prevents duplicate requests during an outstanding save',async()=>{
  const s=await screen();await s.button('권한 설정').props.onClick();s.check(9013).props.onChange();
  s.setFail(true);await s.button('권한 저장').props.onClick();assert.match(text(s.view()),/저장에 실패/);assert.equal(s.check(9013).props.checked,true);
  s.setFail(false);const release=s.defer();const handler=s.button('권한 저장').props.onClick;
  const first=handler();await handler();assert.equal(s.calls.length,2);assert.equal(s.button('권한 저장').props.disabled,true);
  release();await first;s.cleanup();
});
test('unsaved selection requires confirmation and protected accounts cannot be edited',async()=>{
  const s=await screen();await s.button('권한 설정').props.onClick();s.check(9013).props.onChange();
  s.setConfirm(false);await s.button('조회').props.onClick();assert.ok(s.button('권한 저장'));
  s.setConfirm(true);await s.button('조회').props.onClick();assert.equal(s.button('권한 저장'),undefined);
  assert.ok(flatten(s.view()).filter(n=>n.type==='fieldset').every(n=>n.props.disabled));assert.equal(s.calls.length,0);s.cleanup();
});


test('demotion is shown only for an OPERATOR target and refreshes account role after success',async()=>{
  const s=await screen();assert.equal(s.button('USER로 강등'),undefined);
  await s.button('권한 설정').props.onClick();assert.ok(s.button('USER로 강등'));
  s.setConfirm(false);await s.button('USER로 강등').props.onClick();assert.equal(s.calls.length,0);
  s.setConfirm(true);await s.button('USER로 강등').props.onClick();
  assert.deepEqual(s.calls,[{demote:2}]);assert.equal(s.button('USER로 강등'),undefined);assert.match(text(s.view()),/READ만 유지/);
  assert.match(text(s.view()),/test-operatorUSER/);s.cleanup();
});

test('demotion failure keeps current controls; rapid duplicate actions issue only one request',async()=>{
  const s=await screen();await s.button('권한 설정').props.onClick();s.setFail(true);
  await s.button('USER로 강등').props.onClick();assert.match(text(s.view()),/강등에 실패/);assert.ok(s.button('USER로 강등'));
  s.setFail(false);const release=s.defer();const handler=s.button('USER로 강등').props.onClick;
  const first=handler();await handler();assert.equal(s.calls.length,2);assert.equal(s.button('USER로 강등').props.disabled,true);
  release();await first;assert.equal(s.button('USER로 강등'),undefined);s.cleanup();
});

test('demotion uses stored permissions and never saves an unsaved checkbox draft',async()=>{
  const s=await screen();await s.button('권한 설정').props.onClick();s.check(9013).props.onChange();
  await s.button('USER로 강등').props.onClick();assert.deepEqual(s.calls,[{demote:2}]);s.cleanup();
});

test('demotion API uses the protected admin route without accepting a client-selected role',async()=>{
  const calls=[];const context=vm.createContext({axios:{post:(...args)=>calls.push(args)}});
  vm.runInContext(fs.readFileSync(path.join(__dirname,'api/adminPermissionApi.js'),'utf8').replace(/^import .*;\r?\n/gm,'').replace(/export /g,'')+'\nglobalThis.demote=demoteOperator;',context);
  context.demote(7);assert.deepEqual(calls, [['/api/admin/accounts/7/demote']]);
});
