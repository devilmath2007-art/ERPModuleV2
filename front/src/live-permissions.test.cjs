const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const {dom}=require('./testDom.cjs');
const source=file=>fs.readFileSync(path.join(__dirname,file),'utf8').replace(/^import .*;\r?\n/gm,'').replace(/export /g,'');
function live() {
  const {document,nav,grid}=dom();const requests=[],events=new Map(),timers=new Map(),streams=[];let stream;const notifications=[];
  Object.assign(document,{visibilityState:'visible',addEventListener:(n,f)=>events.set(n,f),removeEventListener:n=>events.delete(n)});
  class EventSource {
    constructor(url){stream=this;streams.push(this);this.url=url;this.events=new Map();}
    addEventListener(n,f){this.events.set(n,f);}
    close(){this.closed=true;}
  }
  const context=vm.createContext({document,EventSource,
    CustomEvent:class {constructor(type,options={}){this.type=type;this.detail=options.detail;}},
    window:{dispatchEvent:event=>notifications.push(event),addEventListener:(n,f)=>events.set(n,f),removeEventListener:n=>events.delete(n),location:{assign(){}}},
    setInterval:(fn,ms)=>{timers.set(1,{fn,ms});return 1;},clearInterval:id=>timers.delete(id),
    getCurrentUser:()=>new Promise((resolve,reject)=>requests.push({resolve,reject})),
  });
  vm.runInContext(['authorization.js','api/authState.js','permissionNavigation.js','homeDescriptions.js'].map(source).join('\n')+'\nglobalThis.stop=startHomeDescriptions();',context);
  return{nav,grid,events,timers,requests,stream,streams,notifications,stop:context.stop,async respond(permissions,role='OPERATOR',username='test'){
    requests.at(-1).resolve({data:{username,role,permissions}});for(let i=0;i<4;i++)await Promise.resolve();
  }};
}
test('SSE changes menus and home cards on grant and revoke without reload; admin link is developer only',async()=>{
  const s=live();await s.respond(['DEPT_READ']);assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);
  s.stream.events.get('permissions-changed')();await s.respond(['DEPT_READ','EMP_READ','EMP2_CREATE']);
  assert.ok(s.nav.querySelector('[data-domain-menu="EMP"]'));assert.match(s.grid.querySelector('[data-domain-card="EMP2"]').querySelector('[data-domain-description]').textContent,/CSV/);
  s.stream.events.get('permissions-changed')();await s.respond(['DEPT_READ']);
  assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);assert.equal(s.grid.querySelector('[data-domain-card="EMP"]').hidden,true);
  assert.equal(s.nav.querySelector('[data-domain-menu="ADMIN"]'),null);
  s.events.get('focus')();await s.respond([],'DEVELOPER');assert.ok(s.nav.querySelector('[data-domain-menu="ADMIN"]'));
  s.events.get('focus')();await s.respond([],'USER');assert.equal(s.nav.querySelector('[data-domain-menu="ADMIN"]'),null);s.stop();
});
test('disconnect uses one slow fallback, reconnect and focus catch missed notifications, teardown closes connection',async()=>{
  const s=live();await s.respond(['DEPT_READ']);s.stream.onerror();s.stream.onerror();assert.equal(s.timers.size,1);assert.equal(s.timers.get(1).ms,60000);
  s.timers.get(1).fn();await s.respond(['DEPT_READ','EMP_READ']);await s.respond(['DEPT_READ','EMP_READ']);assert.ok(s.nav.querySelector('[data-domain-menu="EMP"]'));
  s.stream.onopen();assert.equal(s.timers.size,0);await s.respond(['DEPT_READ']);assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);
  s.stream.events.get('permissions-changed')();s.requests.at(-1).reject({response:{status:503}});
  for(let i=0;i<4;i++)await Promise.resolve();
  assert.match(s.nav.querySelector('[data-current-identity]').textContent,/확인할 수 없습니다/);
  s.stop();assert.equal(s.stream.closed,true);assert.equal(s.events.size,0);assert.equal(s.timers.size,0);
});


test('account switching reconnects the stream under the current session',async()=>{
  const s=live();await s.respond(['DEPT_READ'],'OPERATOR','first');
  s.events.get('focus')();await s.respond(['EMP_READ'],'OPERATOR','second');
  assert.equal(s.streams.length,2);assert.equal(s.streams[0].closed,true);
  s.streams[1].events.get('permissions-changed')();await s.respond(['EMP_READ','EMP_CREATE'],'OPERATOR','second');
  assert.match(s.grid.querySelector('[data-domain-card="EMP"]').querySelector('[data-domain-description]').textContent,/등록/);
  s.stop();assert.equal(s.streams[1].closed,true);
});

test('granting a middle domain retains the existing menu and card order',async()=>{
  const s=live();await s.respond(['DEPT_READ','EMP2_READ']);
  s.stream.events.get('permissions-changed')();await s.respond(['DEPT_READ','EMP_READ','EMP2_READ']);
  assert.deepEqual(s.nav.querySelectorAll('[data-domain-menu]').map(node=>node.dataset.domainMenu),['DEPT','EMP','EMP2']);
  assert.deepEqual(s.grid.querySelectorAll('[data-domain-card]').map(node=>node.dataset.domainCard),['DEPT','EMP','EMP2']);s.stop();
});


test('session-ended closes the old stream and restores permissions through Remember-Me or reports expiry',async()=>{
  const s=live();await s.respond(['DEPT_READ']);
  s.stream.events.get('session-ended')();assert.equal(s.stream.closed,true);
  await s.respond(['DEPT_READ','EMP_READ']);assert.equal(s.streams.length,2);assert.ok(s.nav.querySelector('[data-domain-menu="EMP"]'));
  s.streams[1].events.get('session-ended')();s.requests.at(-1).reject({response:{status:401}});
  for(let i=0;i<4;i++)await Promise.resolve();assert.equal(s.timers.size,0);assert.equal(s.streams[1].closed,true);s.stop();
});

test('SSE approval notification refreshes authenticated developer state without a second stream',async()=>{
  const s=live();await s.respond([],'DEVELOPER');let count=s.notifications.filter(e=>e.type==='erp-approvals-changed').length;
  s.stream.events.get('approval-pending-changed')();await s.respond([],'DEVELOPER');
  assert.equal(s.notifications.filter(e=>e.type==='erp-approvals-changed').length,count+1);assert.equal(s.streams.length,1);
  s.events.get('pagehide')();assert.equal(s.stream.closed,true);s.events.get('pageshow')();await s.respond([],'DEVELOPER');assert.equal(s.streams.length,2);s.stop();
});


test('explicit logout closes SSE without attempting Remember-Me restoration',async()=>{
  const s=live();await s.respond(['DEPT_READ']);const before=s.requests.length;
  s.stream.events.get('session-ended')({data:'logout'});
  assert.equal(s.stream.closed,true);assert.equal(s.requests.length,before);s.events.get('focus')();assert.equal(s.requests.length,before);s.stop();
});


test('SSE demotion hides write-only menus and updates READ descriptions for USER',async()=>{
  const s=live();await s.respond(['DEPT_READ','EMP_CREATE','EMP2_READ','EMP2_CREATE']);
  assert.ok(s.nav.querySelector('[data-domain-menu="EMP"]'));
  s.stream.events.get('permissions-changed')();await s.respond(['DEPT_READ','EMP2_READ'],'USER');
  assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);
  const score=s.grid.querySelector('[data-domain-card="EMP2"]').querySelector('[data-domain-description]').textContent;
  assert.match(score,/조회/);assert.ok(!/등록|수정|삭제|CSV/.test(score));assert.equal(s.streams.length,1);s.stop();
});


test('burst signals coalesce into one in-flight request and one fresh follow-up without stale privileges',async()=>{
  const s=live();for(let i=0;i<20;i++)s.stream.events.get('permissions-changed')();
  assert.equal(s.requests.length,1);
  await s.respond(['DEPT_READ','EMP_CREATE']);assert.equal(s.requests.length,2);
  assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);
  await s.respond(['DEPT_READ']);assert.equal(s.requests.length,2);
  assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);s.stop();
});

test('hidden-page late response cannot create a new connection or restore old permissions',async()=>{
  const s=live();s.events.get('pagehide')();await s.respond(['EMP_CREATE']);assert.equal(s.streams.length,1);
  s.events.get('pageshow')();await s.respond(['DEPT_READ']);assert.equal(s.streams.length,2);
  assert.equal(s.nav.querySelector('[data-domain-menu="EMP"]'),null);s.stop();assert.equal(s.events.size,0);
});
