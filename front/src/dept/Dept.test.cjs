const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

// Execute the actual component handlers with hook state and mock API functions.
// JSX rendering is verified separately in the browser; no HTTP requests occur here.
function screen(permission = true) {
  const access = typeof permission === 'boolean' ? {read:true,create:permission,update:permission,delete:permission} : permission;
  let source = fs.readFileSync(path.join(__dirname, 'Dept.jsx'), 'utf8').replace(/^import .*;\r?\n/gm, '');
  source = source.slice(0, source.lastIndexOf('    return (')) +
    'return { open, onChange, onBlur, checkNumber, submit, fillFromRow, loadAll, rows, show, errors, loading, duplicate }; }; globalThis.render = Dept;';
  const state = [], calls = [], alerts = [];
  let index = 0, confirm = true, failure;
  const api = name => async (...args) => {
    calls.push({ name, args });
    if (failure) throw failure;
    return { status: 200, data: name === 'getAllDepts' ? [{ deptno: 99, dname: 'TEST', loc: 'SEOUL' }] : { deptno: 99 } };
  };
  const context = vm.createContext({
    useState(initial) { const i = index++; if (!(i in state)) state[i] = initial; return [state[i], value => { state[i] = typeof value === 'function' ? value(state[i]) : value; }]; },
    useEffect() {}, TextEncoder, console: { log() {}, error() {} }, alert: message => alerts.push(message),
    window: { confirm: () => confirm }, checkDeptNumber: async () => ({ data: { exists: false } }),
    ...Object.fromEntries(['getAllDepts','getDeptById','createDept','updateDept','deleteDept'].map(name => [name, api(name)]))
  });
  vm.runInContext(source, context);
  return { calls, alerts, render() { index = 0; return context.render({ access }); },
    cancel() { confirm = false; }, fail(error) { failure = error; }, overrideCheck(fn) { context.checkDeptNumber = fn; } };
}

test('read-only department users cannot open write modes or submit writes', async () => {
  const s = screen(false);
  for (const mode of ['insert', 'update', 'delete']) {
    s.render().open(mode);
    assert.equal(s.render().show, false);
    await s.render().submit();
  }
  s.render().fillFromRow({ deptno: 99, dname: 'A', loc: 'B' });
  assert.equal(s.render().show, false);
  assert.equal(s.calls.length, 0);
  fill(s, 'select'); await s.render().submit();
  assert.equal(s.calls[0].name, 'getDeptById');
});

test('department write-only grants reuse writes without requiring read APIs', async () => {
  for (const [action,mode,api] of [['create','insert','createDept'],['update','update','updateDept'],['delete','delete','deleteDept']]) {
    const s=screen({[action]:true});
    await s.render().loadAll(); assert.equal(s.calls.length,0);
    s.render().open('select'); assert.equal(s.render().show,false);
    s.overrideCheck(()=>{throw new Error('read API must not be used');});
    fill(s,mode); await s.render().submit();
    assert.deepEqual(s.calls.map(call=>call.name),[api]);
  }
});
function fill(s, mode, values = { deptno: '99', dname: ' TEST ', loc: ' SEOUL ' }) {
  s.render().open(mode);
  for (const [name, value] of Object.entries(values)) s.render().onChange({ target: { name, value } });
}
test('insert and update send trimmed payload and refresh the list through mock APIs', async () => {
  for (const [mode, api] of [['insert','createDept'], ['update','updateDept']]) {
    const s = screen(); fill(s, mode); await s.render().submit();
    assert.equal(s.calls[0].name, api);
    const payload = s.calls[0].args.at(-1);
    assert.equal(payload.dname, 'TEST'); assert.equal(payload.loc, 'SEOUL');
    if (mode === 'insert') assert.equal(payload.deptno, 99);
    else assert.equal(s.calls[0].args[0], 99);
    assert.equal(s.calls[1].name, 'getAllDepts'); assert.equal(s.render().show, false);
  }
});
test('delete confirms, supports cancellation, and never uses a real API', async () => {
  const s = screen(); fill(s, 'delete'); s.cancel(); await s.render().submit();
  assert.deepEqual(s.calls.map(c => c.name), ['getDeptById']);
  const confirmed = screen(); fill(confirmed, 'delete'); await confirmed.render().submit();
  assert.deepEqual(confirmed.calls.map(c => c.name), ['getDeptById','deleteDept','getAllDepts']);
});
test('byte overflow, blank text and invalid keys prevent all API calls', async () => {
  for (const values of [ { deptno:'100', dname:'A', loc:'B' }, { deptno:'99',dname:'가나다라마',loc:'B' },
    { deptno:'99',dname:'A',loc:'가나다라마' }, { deptno:'99',dname:' ',loc:'B' } ]) {
    const s = screen(); fill(s, 'insert', values); await s.render().submit();
    assert.equal(s.calls.length, 0); assert.ok(Object.keys(s.render().errors).length);
  }
});
test('selection loads details; row selection opens update; conflict restores request state', async () => {
  const s = screen(); fill(s, 'select'); await s.render().submit();
  assert.equal(s.calls[0].name, 'getDeptById'); assert.equal(s.render().rows[0].deptno, 99);
  s.render().fillFromRow({ deptno: 99, dname: 'A', loc: 'B' }); assert.equal(s.render().show, true);
  s.fail({ response: { status: 409, data: '중복 부서번호' } }); await s.render().submit();
  assert.ok(s.alerts.includes('중복 부서번호')); assert.equal(s.render().loading, false);
});
test('department duplicate requests block save and stale replies cannot mark a new number duplicate', async () => {
  const s=screen();fill(s,'insert');let resolve;
  s.overrideCheck(()=>new Promise(done=>{resolve=done;}));const pending=s.render().checkNumber();
  assert.equal(s.render().duplicate.checking,true);await s.render().submit();assert.equal(s.calls.length,0);
  s.render().onChange({target:{name:'deptno',value:'98'}});resolve({data:{exists:true}});await pending;
  assert.equal(s.render().duplicate.value,null);assert.ok(!s.render().errors.deptno);
  s.overrideCheck(async()=>({data:{exists:true}}));await s.render().checkNumber();assert.ok(s.render().errors.deptno);
  await s.render().submit();assert.equal(s.calls.length,0);
});
