const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { runInNewContext } = require('node:vm');

const source = readFileSync(resolve(__dirname, '../../main/resources/static/js/login.js'), 'utf8');
const key = 'erp.rememberedUsername';

function load(saved, blocked = false) {
    const values = new Map(saved ? [[key, saved]] : []);
    const events = {};
    const username = { value: '' };
    const checkbox = { checked: false, addEventListener: (name, fn) => { events[name] = fn; } };
    const form = { addEventListener: (name, fn) => { events[name] = fn; } };
    const elements = { 'login-form': form, username, 'remember-username': checkbox };
    runInNewContext(source, {
        document: { getElementById(id) {
            assert.ok(Object.hasOwn(elements, id), 'Only username and option controls may be accessed');
            return elements[id];
        } },
        localStorage: {
            getItem(name) { if (blocked) throw Error('blocked'); return values.get(name); },
            setItem(name, value) { if (blocked) throw Error('blocked'); values.set(name, value); },
            removeItem(name) { if (blocked) throw Error('blocked'); values.delete(name); }
        }
    });
    return { values, events, username, checkbox };
}

test('restores the username and its option only', () => {
    const page = load('remembered-user');
    assert.equal(page.username.value, 'remembered-user');
    assert.equal(page.checkbox.checked, true);
});

test('stores only the username when opted in', () => {
    const page = load();
    assert.equal(page.checkbox.checked, false);
    page.username.value = 'sample-user';
    page.checkbox.checked = true;
    page.events.submit();
    assert.deepEqual([...page.values], [[key, 'sample-user']]);
});

test('unchecking removes the saved username immediately and on submit', () => {
    const page = load('remembered-user');
    page.checkbox.checked = false;
    page.events.change();
    assert.equal(page.values.size, 0);
    page.events.submit();
    assert.equal(page.values.size, 0);
});

test('blocked browser storage does not interrupt form submission', () => {
    const page = load(undefined, true);
    page.checkbox.checked = true;
    assert.doesNotThrow(() => page.events.submit());
    page.checkbox.checked = false;
    assert.doesNotThrow(() => page.events.change());
    assert.doesNotThrow(() => page.events.submit());
});
