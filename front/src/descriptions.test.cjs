const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const regular = {username:'reader',role:'USER',permissions:['DEPT_READ','EMP_READ','EMP2_READ']};
const developer = {username:'developer',role:'DEVELOPER',permissions:[]};
const operator = permissions => ({username:'operator',role:'OPERATOR',permissions});
async function description(user, domain) {
  const {domainAccess,describeDomain} = await import('./authorization.js');
  return describeDomain(domain,domainAccess(user,domain));
}
test('developer descriptions include every permitted feature and CSV',async()=>{
  assert.equal(await description(developer,'DEPT'),'부서 조회·등록·수정·삭제 기능을 사용할 수 있습니다.');
  assert.equal(await description(developer,'EMP'),'사원 조회·등록·수정·삭제 기능을 사용할 수 있습니다.');
  assert.equal(await description(developer,'EMP2'),'점수 조회·기간 검색·통계·등록·CSV 업로드·수정·삭제 기능을 사용할 수 있습니다.');
});
test('DEPT_READ operator and USER descriptions never advertise writes',async()=>{
  assert.equal(await description(operator(['DEPT_READ']),'DEPT'),'부서 조회 기능을 사용할 수 있습니다.');
  for(const domain of ['DEPT','EMP','EMP2']) {
    const copy=await description(regular,domain);
    assert.ok(copy.includes('조회'));assert.ok(!/등록|수정|삭제|CSV/.test(copy));
  }
  assert.equal(await description(operator(['DEPT_READ']),'EMP'),'이용 가능한 기능이 없습니다.');
});
test('mixed independent permissions describe only their own operations',async()=>{
  const user=operator(['DEPT_READ','DEPT_UPDATE','EMP_CREATE','EMP2_READ','EMP2_DELETE']);
  assert.equal(await description(user,'DEPT'),'부서 조회·수정 기능을 사용할 수 있습니다.');
  assert.equal(await description(user,'EMP'),'사원 등록 기능을 사용할 수 있습니다.');
  assert.equal(await description(user,'EMP2'),'점수 조회·기간 검색·통계·삭제 기능을 사용할 수 있습니다.');
  assert.equal(await description(operator(['EMP2_CREATE']),'EMP2'),'점수 등록·CSV 업로드 기능을 사용할 수 있습니다.');
});

async function home(domains=['DEPT','EMP','EMP2']) {
  const {domainAccess,describeDomain}=await import('./authorization.js');
  const {document}=require('./testDom.cjs').dom();
  const grid=document.querySelector('.menu-grid');
  const nodes=domains.map(domain=>{
    const card=document.createElement('a');card.className='menu-card';card.dataset.domainCard=domain;
    const node=document.createElement('p');node.dataset.domainDescription=domain;node.card=card;card.append(node);grid.append(card);return node;
  });
  const requests=[],events=new Map(),documentEvents=new Map(),navigation=[];
  Object.assign(document,{visibilityState:'visible',addEventListener:(name,fn)=>documentEvents.set(name,fn),removeEventListener:name=>documentEvents.delete(name)});
  const context=vm.createContext({domainAccess,describeDomain,clearInterval(){},
    getCurrentUser:()=>new Promise((resolve,reject)=>requests.push({resolve,reject})),document,
    window:{addEventListener:(name,fn)=>events.set(name,fn),removeEventListener:name=>events.delete(name),location:{reload:()=>navigation.push('reload'),assign:target=>navigation.push(target)}}
  });
  const source=['api/authState.js','permissionNavigation.js','homeDescriptions.js'].map(file=>fs.readFileSync(path.join(__dirname,file),'utf8').replace(/^import .*;\r?\n/gm,'').replace(/export /g,'')).join('\n');
  vm.runInContext(source+'\nglobalThis.start=startHomeDescriptions;',context);
  const stop=context.start();
  return{nodes,requests,events,documentEvents,navigation,stop,async flush(){for(let i=0;i<8;i++)await Promise.resolve();}};
}
test('home applies actual auth response to existing descriptions and keeps inaccessible cards hidden',async()=>{
  const s=await home();s.requests[0].resolve({data:operator(['DEPT_READ'])});await s.flush();
  assert.equal(s.nodes[0].textContent,'부서 조회 기능을 사용할 수 있습니다.');
  assert.equal(s.nodes[0].card.hidden,false);assert.equal(s.nodes[1].card.hidden,true);assert.equal(s.nodes[2].card.hidden,true);
  assert.equal(s.nodes[0].card.style.display,'');assert.equal(s.nodes[1].card.style.display,'none');
  s.stop();assert.equal(s.events.size,0);assert.equal(s.documentEvents.size,0);
});
test('account or permission changes refresh the server-rendered cards without stale descriptions',async()=>{
  for(const next of [developer,operator(['DEPT_READ','DEPT_UPDATE'])]) {
    const s=await home();s.requests[0].resolve({data:operator(['DEPT_READ'])});await s.flush();
    s.events.get('focus')();assert.ok(!/등록|수정|삭제/.test(s.nodes[0].textContent));
    s.requests[1].resolve({data:next});await s.flush();assert.deepEqual(s.navigation,[]);assert.ok(s.nodes[0].textContent.includes('조회'));s.stop();
  }
});
test('late responses cannot advertise capabilities from an old account',async()=>{
  const s=await home();s.events.get('pagehide')();s.events.get('pageshow')();
  s.requests[1].resolve({data:operator(['DEPT_READ'])});await s.flush();
  s.requests[0].resolve({data:developer});await s.flush();
  assert.equal(s.nodes[0].textContent,'부서 조회 기능을 사용할 수 있습니다.');assert.deepEqual(s.navigation,[]);s.stop();
});
test('even an empty home observes account changes and expired sessions do not retain capability copy',async()=>{
  const empty=await home([]);empty.requests[0].resolve({data:operator([])});await empty.flush();
  empty.events.get('focus')();empty.requests[1].resolve({data:developer});await empty.flush();assert.deepEqual(empty.navigation,[]);empty.stop();
  const expired=await home();expired.requests[0].reject({response:{status:401}});await expired.flush();
  assert.deepEqual(expired.navigation,['/login']);assert.ok(expired.nodes.every(node=>!node.textContent.includes('기능을 사용할 수 있습니다')));expired.stop();
});
