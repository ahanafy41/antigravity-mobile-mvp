import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const core = require('../assets/a11y_typeahead_core.js');
const domBridge = require('../assets/a11y_typeahead_bridge.js');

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
  const delOnly = core.extractActiveTrigger('@', 1);
  assert.deepEqual(core.replaceTriggerToken('@', delOnly, ''), { text: '', cursorPos: 0 });
  const delMid = core.extractActiveTrigger('run /pl now', 7);
  assert.deepEqual(core.replaceTriggerToken('run /pl now', delMid, ''), { text: 'run now', cursorPos: 4 });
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


test('dismissNativeMenu sends Escape, clears when requested, and restores focus', () => {
  const events = [];
  let cleared = 0;
  let syncingStates = [];
  let prevFocused = false;
  const prevEl = { focus: () => { prevFocused = true; } };
  globalThis.document = { activeElement: prevEl };
  globalThis.KeyboardEvent = class { constructor(type, opts) { this.type = type; this.key = opts.key; } };

  const bridge = {
    setTypeaheadSyncing: (v) => syncingStates.push(v),
    clearEditorIfNeeded: () => { cleared++; }
  };
  const ce = {
    focus: () => {},
    blur: () => {},
    dispatchEvent: (e) => events.push(e.type + ':' + e.key)
  };

  domBridge.dismissNativeMenu(bridge, ce, true);
  assert.deepEqual(events, ['keydown:Escape', 'keyup:Escape']);
  assert.equal(cleared, 1);
  assert.equal(prevFocused, true);
  assert.deepEqual(syncingStates, [true, false]);

  domBridge.dismissNativeMenu(bridge, ce, false);
  assert.equal(cleared, 1);
});

test('bindTypeaheadEvents ignores pointerdown outside (TalkBack double-tap) and dismisses only on outside click', () => {
  const docListeners = {};
  const taListeners = {};
  globalThis.document = {
    addEventListener: (type, fn) => { docListeners[type] = fn; }
  };
  const ta = { addEventListener: (type, fn) => { taListeners[type] = fn; } };
  const panelEl = { contains: (t) => t === 'inside-panel' };
  const wrap = { contains: (t) => t === 'inside-wrap' };
  const panel = { getPanelEl: () => panelEl, isOpen: () => true };
  let dismissed = 0;

  domBridge.bindTypeaheadEvents(ta, wrap, panel, {
    onSync: () => {},
    onDismiss: () => { dismissed++; },
    isActive: () => true
  });

  assert.equal(docListeners.pointerdown, undefined, 'pointerdown must not be bound on document');
  assert.equal(typeof docListeners.click, 'function', 'outside click listener should be bound');

  docListeners.click({ target: 'inside-panel', defaultPrevented: false });
  assert.equal(dismissed, 0);
  docListeners.click({ target: 'outside', defaultPrevented: true });
  assert.equal(dismissed, 0);
  docListeners.click({ target: 'outside', defaultPrevented: false });
  assert.equal(dismissed, 1);
});

test('activateNativeOption guards focus syncing and handles null liveCe safely', async () => {
  const syncStates = [];
  let clicked = 0;
  let doneCalled = 0;
  globalThis.MouseEvent = class { constructor(type) { this.type = type; } };
  const bridge = { setTypeaheadSyncing: (v) => syncStates.push(v) };
  const nativeEl = {
    isConnected: true,
    dispatchEvent: () => {},
    click: () => { clicked++; }
  };
  const liveCe = { textContent: '' };

  await new Promise((resolve) => {
    domBridge.activateNativeOption(
      core, bridge, liveCe, null,
      { trigger: '/', token: '/', start: 0, end: 1 },
      { label: 'deep-debugger', element: nativeEl },
      0, false,
      () => { doneCalled++; resolve(); }
    );
  });

  assert.equal(clicked, 1);
  assert.equal(doneCalled, 1);
  assert.deepEqual(syncStates, [true, false]);

  let nullDone = false;
  domBridge.activateNativeOption(
    core, bridge, null, null,
    { trigger: '/', token: '/', start: 0, end: 1 },
    { label: 'plan', element: null },
    0, false,
    () => { nullDone = true; }
  );
  assert.equal(nullDone, true);
});
