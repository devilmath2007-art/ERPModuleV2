const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const valid=()=>`Aa1!${require('node:crypto').randomUUID()}`;
const flatten=n=>Array.isArray(n)?n.flatMap(flatten):n&&typeof n==='object'?[n,...flatten(n.children)]:[];
const text=n=>Array.isArray(n)?n.map(text).join(''):n&&typeof n==='object'?text(n.children):n==null?'':String(n);
const event=value=>({target:{value},preventDefault(){}});
async function mount(name, api={}, props={}) {
  const {transformWithOxc}=await import('vite');
  const source=fs.readFileSync(path.join(__dirname,name==='AccountApprovals'?'admin/AccountApprovals.jsx':`auth/${name}.jsx`),'utf8')
    .replace(/^import .*;\r?\n/gm,'').replace(/export default /g,'');
  let cursor=0;const state=[],effects=[];
  const context=vm.createContext({React:{createElement:(type,props,...children)=>({type,props:props||{},children})},
    window:{addEventListener(){},removeEventListener(){}},Alert:'Alert',Button:'Button',Table:'Table',PasswordField:'PasswordField',
    useState(value){const i=cursor++;if(!(i in state))state[i]=value;return[state[i],v=>state[i]=typeof v==='function'?v(state[i]):v];},
    useRef(value){const i=cursor++;if(!(i in state))state[i]={current:value};return state[i];},useEffect(fn){effects.push(fn);},...api,
  });
  const policy=fs.readFileSync(path.join(__dirname,'registrationPolicy.js'),'utf8').replace(/export /g,'');
  vm.runInContext(policy+'\n'+(await transformWithOxc(source,`${name}.jsx`,{jsx:{runtime:'classic'}})).code+`\nglobalThis.view=${name};`,context);
  const view=()=>{cursor=0;effects.length=0;return context.view(props);};view();const cleanup=effects[0]?.();
  const flush=async()=>{for(let i=0;i<10;i++)await Promise.resolve();};await flush();
  return{state,view,flush,cleanup,node(predicate){return flatten(view()).find(predicate);},button(label){return flatten(view()).find(n=>['button','Button'].includes(n.type)&&text(n)===label);}};
}
async function signup(api={}) {
  const calls=[];const s=await mount('Register',{checkUsername:async()=>({data:{available:true}}),registerAccount:async data=>calls.push({...data}),...api});
  s.fill=(username='new-user',password=valid(),confirm=password)=>{
    s.node(n=>n.props.id==='register-username').props.onChange(event(username));
    s.node(n=>n.type==='PasswordField'&&n.props.id==='register-password').props.onChange(event(password));
    s.node(n=>n.type==='PasswordField'&&n.props.id==='register-confirmation').props.onChange(event(confirm));
  };
  s.submit=()=>s.node(n=>n.type==='form').props.onSubmit(event());return{...s,calls};
}
test('client policy covers boundaries, categories, all whitespace, Unicode, equality and confirmation',async()=>{
  const {registrationErrors:errors}=await import('./registrationPolicy.js');
  const p=valid();assert.deepEqual(errors('new-user',p,p),{});
  for(const candidate of ['Aa1!short','Aa1!'+'x'.repeat(61),'aa1!'+'x'.repeat(10),'AA1!'+'X'.repeat(10),'Aa!!'+'x'.repeat(10),'Aa12'+'x'.repeat(10),...[' ','\t','\n','\r','\u00a0','한','😀'].map(c=>p+c)])
    assert.ok(errors('new-user',candidate,candidate).password,'policy violation must be rejected');
  for(const candidate of ['Aa1!'+'x'.repeat(6),'Aa1!'+'x'.repeat(60)])assert.deepEqual(errors('new-user',candidate,candidate),{});
  assert.ok(errors('Aa123456_9','Aa123456_9','Aa123456_9').password);
  assert.ok(errors('new-user',p,p+'x').confirmation);assert.ok(errors('new-user\n',p,p).username);
});
test('registration renders fields, requires duplicate check, posts no role/permissions, clears secrets after success',async()=>{
  const s=await signup();assert.ok(s.node(n=>n.type==='PasswordField'&&n.props.id==='register-confirmation'));
  s.fill();await s.submit();assert.equal(s.calls.length,0);assert.match(text(s.view()),/중복 확인을 완료/);
  await s.button('중복 확인').props.onClick();await s.submit();
  assert.equal(s.calls.length,1);assert.deepEqual(Object.keys(s.calls[0]).sort(),['confirmation','password','username']);
  assert.match(text(s.view()),/DEVELOPER 승인 후/);assert.equal(s.state[1],'');assert.equal(s.state[2],'');
});
test('duplicate and stale username checks cannot enable signup; final duplicate race requires recheck',async()=>{
  let resolve;const stale=await signup({checkUsername:()=>new Promise(r=>resolve=r)});stale.fill();const request=stale.button('중복 확인').props.onClick();
  stale.fill('changed-user');resolve({data:{available:true}});await request;await stale.submit();assert.equal(stale.calls.length,0);
  const duplicate=await signup({checkUsername:async()=>({data:{available:false}})});duplicate.fill();await duplicate.button('중복 확인').props.onClick();assert.match(text(duplicate.view()),/이미 사용 중/);await duplicate.submit();assert.equal(duplicate.calls.length,0);
  let count=0;const race=await signup({registerAccount:async()=>{count++;throw {response:{status:409,data:{message:'이미 사용 중인 아이디입니다.'}}};}});
  race.fill();await race.button('중복 확인').props.onClick();await race.submit();await race.submit();assert.equal(count,1);assert.match(text(race.view()),/중복 확인/);
});
test('invalid input never posts, server validation stays visible and in-flight submissions are deduplicated',async()=>{
  const s=await signup();s.fill('new-user',valid(),'different');await s.button('중복 확인').props.onClick();await s.submit();assert.equal(s.calls.length,0);
  let count=0,release;const active=await signup({registerAccount:()=>{count++;return new Promise(r=>release=r);}});active.fill();await active.button('중복 확인').props.onClick();
  const first=active.submit();await active.submit();assert.equal(count,1);assert.equal(active.node(n=>n.type==='fieldset').props.disabled,true);release();await first;
  const failure=await signup({registerAccount:async()=>{throw {response:{data:{message:'입력값을 확인하세요.',fieldErrors:{password:'정책을 확인하세요.'}}}};}});
  failure.fill();await failure.button('중복 확인').props.onClick();await failure.submit();assert.match(text(failure.view()),/입력값을 확인/);assert.equal(failure.node(n=>n.props.id==='register-password').props.error,'정책을 확인하세요.');
});
test('both React password fields toggle independently and retain values with accessible non-submit buttons',async()=>{
  for(const label of ['비밀번호','비밀번호 확인']){
    const value=valid();const s=await mount('PasswordField',{}, {id:'test',label,value,onChange(){}});
    let button=s.node(n=>n.type==='button');assert.equal(button.props.type,'button');assert.equal(button.props['aria-pressed'],false);
    assert.equal(s.node(n=>n.type==='input').props.type,'password');button.props.onClick();
    assert.equal(s.node(n=>n.type==='input').props.type,'text');assert.ok(s.node(n=>n.type==='input').props.value===value);
    assert.equal(s.node(n=>n.type==='button').props['aria-label'],`${label} 숨김`);s.node(n=>n.type==='button').props.onClick();assert.equal(s.node(n=>n.type==='input').props.type,'password');
  }
});
test('login eye button toggles input type without changing the value or touching browser storage',()=>{
  const input={type:'password',value:valid()},attributes={};let click;
  const button={dataset:{passwordToggle:'password'},addEventListener:(name,fn)=>click=fn,setAttribute:(key,value)=>attributes[key]=value,querySelector:()=>({style:{}})};
  vm.runInNewContext(fs.readFileSync(path.join(__dirname,'../../src/main/resources/static/js/password-toggle.js'),'utf8'),{document:{querySelectorAll:()=>[button],getElementById:()=>input}});
  const before=input.value;click();assert.equal(input.type,'text');assert.ok(input.value===before);assert.equal(attributes['aria-pressed'],'true');click();assert.equal(input.type,'password');
});
test('developer approval panel lists only pending users, approves once and refreshes the parent without touching permissions',async()=>{
  let rows=[{id:7,username:'waiting-user',role:'USER',enabled:false,pending:true}],approved=0,parent=0;
  const s=await mount('AccountApprovals',{getPendingAccounts:async()=>({data:rows}),approveAccount:async id=>{assert.equal(id,7);approved++;rows=[];}},{onApproved:async()=>parent++});
  assert.match(text(s.view()),/waiting-user.*USER.*0.*승인 대기/);
  const handler=s.button('승인').props.onClick;const first=handler();await handler();await first;
  assert.equal(approved,1);assert.equal(parent,1);assert.match(text(s.view()),/승인했습니다/);assert.match(text(s.view()),/승인 대기 계정이 없습니다/);s.cleanup();
});
test('approval failure and missing migration are isolated from the existing permission management panel',async()=>{
  const s=await mount('AccountApprovals',{getPendingAccounts:async()=>({data:[{id:7,username:'waiting',role:'USER',enabled:false,pending:true}]}),approveAccount:async()=>{throw Error('mock');}},{onApproved:async()=>{}});
  await s.button('승인').props.onClick();assert.match(text(s.view()),/승인에 실패/);assert.equal(s.button('승인').props.disabled,false);s.cleanup();
  const missing=await mount('AccountApprovals',{getPendingAccounts:async()=>{throw {response:{data:{message:'회원가입·승인 DB 준비가 필요합니다.'}}};}},{onApproved:async()=>{}});
  assert.match(text(missing.view()),/DB 준비가 필요/);missing.cleanup();
});
