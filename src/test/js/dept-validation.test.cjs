const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/validation.js'), 'utf8');

function screen({ editing = false, otherForm = false } = {}) {
    const errors = new Map();
    function field(id, value, dataset = {}) {
        const handlers = {};
        const input = {
            id, value, dataset, required: true, customError: '',
            hasAttribute: name => name === 'data-deptno' && !otherForm && id === 'deptno',
            setCustomValidity(message) { this.customError = message; },
            setAttribute() {}, focus() {},
            addEventListener(name, callback) { handlers[name] = callback; },
            fire(name) { return handlers[name]?.(); },
            get validity() { return { valueMissing: !this.value, valid: !!this.value && !this.customError }; },
            get validationMessage() { return this.customError || (!this.value ? 'required' : ''); }
        };
        errors.set(id + '-error', { textContent: '' });
        return input;
    }
    const number = field('deptno', editing ? '10' : '', !editing && !otherForm ? { checkUrl: '/dept/check' } : {});
    const name = field('dname', 'TEST', { maxBytes: '14' });
    const location = field('loc', 'SEOUL', { maxBytes: '13' });
    const button = { disabled: false };
    const handlers = {};
    const form = {
        querySelectorAll: selector => selector.startsWith('button') ? [button] : [number, name, location],
        addEventListener: (event, callback) => { handlers[event] = callback; }
    };
    const requests = [];
    vm.runInNewContext(source, {
        document: { querySelectorAll: () => [form], getElementById: id => errors.get(id) },
        TextEncoder, AbortController,
        fetch(url, options) {
            return new Promise((resolve, reject) => requests.push({ url, options, resolve, reject }));
        }
    });
    return {
        number, name, location, button, requests,
        error: () => errors.get('deptno-error').textContent,
        type(value) { number.value = value; number.fire('input'); },
        blur() { number.fire('blur'); },
        submit() { const event = { prevented: false, preventDefault() { this.prevented = true; } }; handlers.submit(event); return event; }
    };
}
const settle = () => new Promise(resolve => setImmediate(resolve));
const reply = (request, exists) => request.resolve({ ok: true, json: async () => ({ exists }) });

test('empty, nonnumeric, decimal, exponent and out-of-range input fail immediately', () => {
    const s = screen();
    for (const value of ['', 'abc', '1.5', '1e1', '-1', '0', '100']) {
        s.type(value);
        assert.ok(s.error(), value);
        assert.equal(s.button.disabled, true);
        s.blur();
    }
    assert.equal(s.requests.length, 0);
});

test('blur performs GET and duplicate blocks saving before submit', async () => {
    const s = screen(); s.type('10');
    assert.equal(s.requests.length, 0); s.blur();
    assert.equal(s.requests[0].url, '/dept/check?deptno=10');
    assert.equal(s.requests[0].options.method, 'GET');
    assert.equal(s.button.disabled, true); assert.equal(s.submit().prevented, true);
    reply(s.requests[0], true); await settle();
    assert.equal(s.error(), '이미 등록된 부서 번호입니다.');
    assert.equal(s.submit().prevented, true);
});

test('changing duplicate clears it and requires a fresh check before allowing save', async () => {
    const s = screen(); s.type('10'); s.blur(); reply(s.requests[0], true); await settle();
    s.type('99'); assert.equal(s.error(), ''); assert.equal(s.button.disabled, true);
    s.blur(); reply(s.requests[1], false); await settle();
    assert.equal(s.error(), '사용 가능한 부서 번호입니다.');
    assert.equal(s.button.disabled, false); assert.equal(s.submit().prevented, false);
});

test('older responses cannot replace the current number check', async () => {
    const s = screen(); s.type('10'); s.blur();
    s.type('99'); assert.equal(s.requests[0].options.signal.aborted, true); s.blur();
    reply(s.requests[1], false); await settle();
    reply(s.requests[0], true); await settle();
    assert.equal(s.error(), '사용 가능한 부서 번호입니다.'); assert.equal(s.button.disabled, false);
});

test('network failure blocks save and editing the number permits retry', async () => {
    const s = screen(); s.type('99'); s.blur(); s.requests[0].reject(new Error('offline')); await settle();
    assert.match(s.error(), /중복 확인에 실패/); assert.equal(s.submit().prevented, true);
    s.type('98'); s.blur(); reply(s.requests[1], false); await settle();
    assert.equal(s.button.disabled, false);
});

test('other invalid fields still block a number that passed the duplicate check', async () => {
    const s = screen(); s.type('99'); s.blur(); reply(s.requests[0], false); await settle();
    s.name.value = ''; s.name.fire('input'); assert.equal(s.button.disabled, true);
    s.name.value = 'TEST'; s.name.fire('input'); assert.equal(s.button.disabled, false);
});

test('edit form never checks its existing number as a duplicate', () => {
    const s = screen({ editing: true }); s.blur();
    assert.equal(s.requests.length, 0); assert.equal(s.submit().prevented, false);
});

test('other management forms retain their existing required-on-blur timing', () => {
    const s = screen({ otherForm: true }); s.type('');
    assert.equal(s.error(), ''); s.blur(); assert.equal(s.error(), '필수 입력 항목입니다.');
    assert.equal(s.requests.length, 0);
});
