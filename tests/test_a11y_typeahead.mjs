import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const core = require('../assets/a11y_typeahead_core.js');

function makeEl({ text = '', ariaLabel = '', hidden = false, display = '', own = false, parent = null } = {}) {
  return {
    nodeType: 1,
    innerText: text,
    textContent: text,
    style: { display, visibility: '' },
    parentElement: parent,
    getAttribute(attr) {
      if (attr === 'aria-label') return ariaLabel;
      if (attr === 'aria-hidden') return hidden ? 'true' : null;
      return null;
    },
    closest(sel) {
      return own && sel === '[data-agy-typeahead="1"]' ? this : null;
    }
  };
}

test('extractActiveTrigger detects slash and mention triggers cleanly', () => {
  assert.deepEqual(core.extractActiveTrigger('/', 1), {
    trigger: '/', query: '', token: '/', start: 0, end: 1
  });
  assert.deepEqual(core.extractActiveTrigger('/pl', 3), {
    trigger: '/', query: 'pl', token: '/pl', start: 0, end: 3
  });
  assert.deepEqual(core.extractActiveTrigger('hello /compact', 14), {
    trigger: '/', query: 'compact', token: '/compact', start: 6, end: 14
  });
  assert.deepEqual(core.extractActiveTrigger('@', 1), {
    trigger: '@', query: '', token: '@', start: 0, end: 1
  });
  assert.deepEqual(core.extractActiveTrigger('check @Main.java now', 16), {
    trigger: '@', query: 'Main.java', token: '@Main.java', start: 6, end: 16
  });
});

test('extractActiveTrigger ignores URLs, paths, emails, and finished tokens', () => {
  assert.equal(core.extractActiveTrigger('https://example.com', 19), null);
  assert.equal(core.extractActiveTrigger('src/main.java', 13), null);
  assert.equal(core.extractActiveTrigger('test@gmail.com', 14), null);
  assert.equal(core.extractActiveTrigger('/plan ', 6), null);
  assert.equal(core.extractActiveTrigger('', 0), null);
});

test('replaceTriggerToken replaces active token and preserves spacing', () => {
  const trig = core.extractActiveTrigger('run /pl now', 7);
  assert.deepEqual(core.replaceTriggerToken('run /pl now', trig, '/plan'), {
    text: 'run /plan now',
    cursorPos: 9
  });
  const endTrig = core.extractActiveTrigger('check @a11y', 11);
  assert.deepEqual(core.replaceTriggerToken('check @a11y', endTrig, '@a11y_fix.js'), {
    text: 'check @a11y_fix.js ',
    cursorPos: 19
  });
});

test('formatInsertionText normalizes prefixes without doubling', () => {
  assert.equal(core.formatInsertionText('/', 'plan'), '/plan');
  assert.equal(core.formatInsertionText('/', '/plan'), '/plan');
  assert.equal(core.formatInsertionText('@', 'Main.java'), '@Main.java');
  assert.equal(core.formatInsertionText('@', '@Main.java'), '@Main.java');
});

test('findNativeMenuOptions scrapes dynamic menu and filters hidden or own items', () => {
  const ownPanel = { contains: (el) => el === ownItem };
  const ownItem = makeEl({ text: '/own', own: true });
  const hiddenItem = makeEl({ text: '/secret', hidden: true });
  const displayNoneItem = makeEl({ text: '/gone', display: 'none' });
  const valid1 = makeEl({ text: '/plan\nCreate a step-by-step plan' });
  const valid2 = makeEl({ text: '/compact\nSummarize context' });

  const mockDoc = {
    getElementById: () => null,
    querySelectorAll(sel) {
      if (sel.includes('listbox')) return [ownItem, hiddenItem, displayNoneItem, valid1, valid2];
      return [];
    }
  };

  const results = core.findNativeMenuOptions(mockDoc, ownPanel, null);
  assert.equal(results.length, 2);
  assert.equal(results[0].label, '/plan');
  assert.equal(results[0].description, 'Create a step-by-step plan');
  assert.equal(results[1].label, '/compact');
  assert.equal(results[1].description, 'Summarize context');
});

test('findNativeMenuOptions prioritizes aria-controls linked container', () => {
  const item = makeEl({ text: 'a11y_fix.js\nassets/a11y_fix.js' });
  const controlledContainer = { querySelectorAll: () => [item] };
  const ce = { getAttribute: (a) => (a === 'aria-controls' ? 'live-menu' : null) };
  const mockDoc = {
    getElementById: (id) => (id === 'live-menu' ? controlledContainer : null),
    querySelectorAll: () => []
  };

  const results = core.findNativeMenuOptions(mockDoc, null, ce);
  assert.equal(results.length, 1);
  assert.equal(results[0].label, 'a11y_fix.js');
  assert.equal(results[0].description, 'assets/a11y_fix.js');
});
