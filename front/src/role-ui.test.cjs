const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { join } = require('node:path');
const vm = require('node:vm');

const authorization = readFileSync(join(__dirname, 'authorization.js'), 'utf8').replace(/export /g, '');
async function componentCode(name) {
  const { transformWithOxc } = await import('vite');
  const file = name === 'App' ? 'App.jsx' : `${name.toLowerCase()}/${name}.jsx`;
  const source = readFileSync(join(__dirname, file), 'utf8').replace(/^import .*;?\r?\n/gm, '').replace(/export default /g, '');
  return (await transformWithOxc(source, file, { jsx: { runtime: 'classic' } })).code;
}
const element = (type, attributes, ...children) => ({ type, props: attributes || {}, children });
function flatten(node) {
  if (Array.isArray(node)) return node.flatMap(flatten);
  if (!node || typeof node !== 'object') return [];
  return [node, ...flatten(node.children)];
}
function text(node) {
  if (Array.isArray(node)) return node.map(text).join('');
  if (node && typeof node === 'object') return text(node.children);
  return typeof node === 'string' || typeof node === 'number' ? String(node) : '';
}
async function render(name, props, user, page = 'dept') {
  let hook = 0;
  const context = vm.createContext({
    React: { createElement: element },
    useState(initial) {
      const value = hook++ === 0 ? (name === 'App' ? user : [{ deptno: 10, empno: 9999, no: 42, name: 'A', point: 100 }]) : initial;
      return [value, () => {}];
    },
    useEffect() {}, useRef: value => ({ current: value }),
    document: { getElementById: () => ({ dataset: { page } }) },
    DistributionPanel:'DistributionPanel', Button: 'Button', Alert: 'Alert', Table: 'Table', Fields: 'Fields',
    Form: { Group: 'Form.Group', Label: 'Form.Label', Control: { Feedback: 'Form.Feedback' }, Check: 'Form.Check' },
    Modal: { Header: 'Modal.Header', Title: 'Modal.Title', Body: 'Modal.Body' },
    ...(name === 'App' ? { Dept: 'Dept', Emp: 'Emp', Emp2: 'Emp2', AccountPermissions: 'AccountPermissions' } : {}),
    TextEncoder, Date
  });
  const validation = readFileSync(join(__dirname, 'validation.js'), 'utf8').replace(/export /g, '');
  vm.runInContext(authorization + '\n' + validation + '\n' + await componentCode(name) + '\nglobalThis.view = ' + name + ';globalThis.access = domainAccess;', context);
  return name === 'App' ? context.view() : context.view(props || {access:context.access(user,page.toUpperCase())});
}
const developer = {username:'developer-test',role:'DEVELOPER',permissions:[]};
const regular = {username:'user-test',role:'USER',permissions:['DEPT_READ','EMP_READ','EMP2_READ']};
const operator = permissions => ({username:'operator-test',role:'OPERATOR',permissions});
for (const user of [developer,regular,operator(['DEPT_READ']),operator([])]) {
  test(`${user.role}/${user.permissions.join(',')}: direct screen access and action controls follow authority`, async () => {
    for (const [page,component] of [['dept','Dept'],['emp','Emp'],['emp2','Emp2']]) {
      const app = await render('App',null,user,page);
      const allowed = user.role !== 'OPERATOR' || user.permissions.includes(`${page.toUpperCase()}_READ`);
      const screen = flatten(app).find(node=>node.type===component);
      assert.equal(!!screen,allowed);
      if(!allowed) { assert.ok(text(app).includes('접근할 권한이 없습니다')); continue; }
      assert.ok(text(app).includes(`로그인 사용자: ${user.username} · ROLE: ${user.role}`));
      const nodes=flatten(await render(component,screen.props,user,page));
      const buttons=nodes.filter(node=>node.type==='Button').map(text);
      const write=user.role==='DEVELOPER';
      const labels=component==='Dept'?['부서 입력','부서 수정','부서 삭제']:component==='Emp'?['사원 등록','수정','삭제']:['점수 등록','수정','삭제','CSV 업로드 실행'];
      for(const label of labels) assert.equal(buttons.some(value=>value.trim()===label),write,label);
      assert.ok(buttons.some(value=>value.includes(component==='Dept'?'부서 상세 보기':'상세')));
    }
  });
}
for(const [page,component]of[['dept','Dept'],['emp','Emp'],['emp2','Emp2']]) {
  for(const action of ['READ','CREATE','UPDATE','DELETE']) {
    test(`${page}_${action}: independent permission shows its domain and only its operation`,async()=>{
      const user=operator([`${page.toUpperCase()}_${action}`]);
      const app=await render('App',null,user,page);
      const screen=flatten(app).find(node=>node.type===component); assert.ok(screen);
      for(const [key,granted]of Object.entries(screen.props.access)) {
        assert.equal(granted,key==='visible'||key.toUpperCase()===action,key);
      }
      const nodes=flatten(await render(component,screen.props,user,page));
      const buttons=nodes.filter(node=>node.type==='Button').map(text);
      const createLabel=component==='Dept'?'부서 입력':component==='Emp'?'사원 등록':'점수 등록';
      assert.equal(buttons.includes(createLabel),action==='CREATE');
      assert.equal(buttons.some(label=>/수정$/.test(label)),action==='UPDATE');
      assert.equal(buttons.some(label=>/삭제$/.test(label)),action==='DELETE');
      assert.equal(buttons.some(label=>label.includes(component==='Dept'?'부서 상세 보기':'상세')),action==='READ');
      if(component==='Emp2')assert.equal(nodes.some(node=>node.props.id==='csv-upload'),action==='CREATE');
    });
  }
}
test('missing authentication and unknown roles cannot display protected components',async()=>{
  for(const user of [{username:'unknown',role:'OTHER',permissions:['DEPT_READ']},operator(undefined)]) {
    const tree=await render('App',null,user); assert.ok(!flatten(tree).some(node=>node.type==='Dept'));
  }
  const tree=await render('App',null,null); assert.ok(!flatten(tree).some(node=>node.type==='Dept'));
});
test('components default to denying operations when permissions are missing',async()=>{
  for(const component of ['Dept','Emp','Emp2']) {
    const nodes=flatten(await render(component,{},developer));
    assert.ok(!nodes.filter(node=>node.type==='Button').map(text).some(value=>/등록|입력|수정|삭제|CSV 업로드 실행|상세/.test(value)));
  }
});

async function session(page = 'dept') {
  const state=[],requests=[],events=new Map(),documentEvents=new Map(),navigation=[];
  let cursor=0,effect,cleanup,stream;
  class EventSource {
    constructor(){stream=this;this.events=new Map();}
    addEventListener(name,fn){this.events.set(name,fn);}
    close(){this.closed=true;}
  }
  const context=vm.createContext({React:{createElement:element},Dept:'Dept',Emp:'Emp',Emp2:'Emp2', AccountPermissions:'AccountPermissions', EventSource, clearInterval(){}, syncPermissionNavigation(){},
    useState(initial){const i=cursor++;if(!(i in state))state[i]=initial;return[state[i],value=>{state[i]=value;}];},
    useRef(initial){const i=cursor++;if(!(i in state))state[i]={current:initial};return state[i];},
    useEffect(callback){effect=callback;},
    getCurrentUser(){return new Promise((resolve,reject)=>requests.push({resolve,reject}));},
    window:{addEventListener:(name,fn)=>events.set(name,fn),removeEventListener:name=>events.delete(name),location:{reload:()=>navigation.push('reload'),assign:path=>navigation.push(path)}},
    document:{getElementById:()=>({dataset:{page}}),visibilityState:'visible',addEventListener:(name,fn)=>documentEvents.set(name,fn),removeEventListener:name=>documentEvents.delete(name)}
  });
  vm.runInContext(readFileSync(join(__dirname,'api/authState.js'),'utf8').replace(/^import .*;\r?\n/gm,'').replace(/export /g,'')+'\n'+authorization+'\n'+await componentCode('App')+'\nglobalThis.view=App;',context);
  const view=()=>{cursor=0;return context.view();};
  view();cleanup=effect();
  const flush=async()=>{for(let i=0;i<8;i++)await Promise.resolve();};
  return{view,requests,events,documentEvents,navigation,flush,cleanup,stream};
}
test('focus refresh updates controls in place after account switching',async()=>{
  const s=await session();s.requests[0].resolve({data:developer});await s.flush();
  assert.ok(flatten(s.view()).some(node=>node.type==='Dept'&&node.props.access.create));
  s.events.get('focus')();assert.equal(flatten(s.view()).find(node=>node.props.className==='App').props.hidden,true);
  s.requests[1].resolve({data:operator(['DEPT_READ'])});await s.flush();
  assert.deepEqual(s.navigation,[]);assert.equal(flatten(s.view()).find(node=>node.type==='Dept').props.access.create,false);s.cleanup();assert.equal(s.events.size,0);
});
test('late responses cannot restore stale privileges and logout clears protected screens',async()=>{
  const s=await session();s.events.get('pagehide')();s.events.get('pageshow')();
  s.requests[1].resolve({data:operator(['DEPT_READ'])});await s.flush();
  s.requests[0].resolve({data:developer});await s.flush();
  const screen=flatten(s.view()).find(node=>node.type==='Dept');assert.equal(screen.props.access.create,false);
  s.events.get('erp-auth-changed')();assert.equal(flatten(s.view()).find(node=>node.props.className==='App').props.hidden,true);
  s.requests[2].reject({response:{status:401}});await s.flush();assert.deepEqual(s.navigation,['/login']);s.cleanup();
});
test('same-account refresh preserves the component identity and input state',async()=>{
  const s=await session();s.requests[0].resolve({data:developer});await s.flush();
  const before=flatten(s.view()).find(node=>node.type==='Dept').props.key;
  s.documentEvents.get('visibilitychange')();
  assert.equal(flatten(s.view()).find(node=>node.type==='Dept').props.authChecking,true);
  s.requests[1].resolve({data:developer});await s.flush();
  const after=flatten(s.view()).find(node=>node.type==='Dept');
  assert.equal(after.props.key,before);assert.equal(after.props.authChecking,false);
  assert.deepEqual(s.navigation,[]);s.cleanup();
});
test('unauthenticated API responses trigger refresh without an authentication API retry loop',async()=>{
  let rejected;let requestHook;let events=0;
  const context=vm.createContext({Promise,Event:class{},window:{dispatchEvent(){events++;}},axios:{interceptors:{request:{use(fn){requestHook=fn;}},response:{use(ok,fail){rejected=fail;}}}}});
  vm.runInContext(readFileSync(join(__dirname,'api/security.js'),'utf8').replace(/^import .*;\r?\n/gm,''),context);
  assert.equal(typeof requestHook,'function');
  await assert.rejects(()=>rejected({response:{status:401},config:{url:'/api/dept/selectAll'}}));assert.equal(events,1);
  await assert.rejects(()=>rejected({response:{status:401},config:{url:'/api/auth/me'}}));assert.equal(events,1);
  await assert.rejects(()=>rejected({response:{status:403},config:{url:'/api/emp/selectAll'}}));assert.equal(events,2);
});


test('only DEVELOPER can render the permission management screen',async()=>{
  for(const user of [developer,regular,operator(['DEPT_READ'])]) {
    const tree=await render('App',null,user,'admin');
    assert.equal(flatten(tree).some(node=>node.type==='AccountPermissions'),user.role==='DEVELOPER');
  }
});
test('restricted USER displays only assigned READ domains and never enables writes',async()=>{
  for(const permissions of [[],['DEPT_READ'],['EMP_READ','EMP2_READ'],['EMP_CREATE']]){
    const user={username:'restricted-reader',role:'USER',permissions};
    for(const [page,component]of[['dept','Dept'],['emp','Emp'],['emp2','Emp2']]){
      const tree=await render('App',null,user,page);const screen=flatten(tree).find(n=>n.type===component);
      assert.equal(!!screen,permissions.includes(`${page.toUpperCase()}_READ`));
      if(screen)assert.equal(screen.props.access.create||screen.props.access.update||screen.props.access.delete,false);
    }
  }
});

test('SSE grant and revoke update an already open screen without reloading or relogin',async()=>{
  const s=await session('emp');s.requests[0].resolve({data:operator(['DEPT_READ'])});await s.flush();
  assert.ok(!flatten(s.view()).some(node=>node.type==='Emp'));
  s.stream.events.get('permissions-changed')();s.requests[1].resolve({data:operator(['DEPT_READ','EMP_READ','EMP_CREATE'])});await s.flush();
  const granted=flatten(s.view()).find(node=>node.type==='Emp');assert.equal(granted.props.access.create,true);
  s.stream.events.get('permissions-changed')();s.requests[2].resolve({data:operator(['DEPT_READ'])});await s.flush();
  assert.ok(!flatten(s.view()).some(node=>node.type==='Emp'));assert.deepEqual(s.navigation,[]);
  s.cleanup();assert.equal(s.stream.closed,true);
});


test('SSE demotion changes an open score screen to read-only and removes CSV without a reload',async()=>{
  const s=await session('emp2');const reads=['DEPT_READ','EMP2_READ'];
  s.requests[0].resolve({data:operator([...reads,'EMP2_CREATE','EMP2_UPDATE','EMP2_DELETE'])});await s.flush();
  const before=flatten(s.view()).find(node=>node.type==='Emp2');assert.equal(before.props.access.create,true);
  s.stream.events.get('permissions-changed')();
  const demoted={username:'operator-test',role:'USER',permissions:reads};s.requests[1].resolve({data:demoted});await s.flush();
  const after=flatten(s.view()).find(node=>node.type==='Emp2');assert.equal(after.props.access.read,true);
  assert.equal(after.props.access.create||after.props.access.update||after.props.access.delete,false);assert.notEqual(after.props.key,before.props.key);
  const nodes=flatten(await render('Emp2',after.props,demoted,'emp2'));
  assert.equal(nodes.some(node=>node.props.id==='csv-upload'),false);assert.deepEqual(s.navigation,[]);s.cleanup();
});
