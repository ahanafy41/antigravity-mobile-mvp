import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const core = require('../assets/a11y_submenu_core.js');

function makeTrigger({ expanded = 'false', controls = '', modelBase = '', modelLabel = '', text = '', ariaLabel = '' } = {}) {
  return {
    nodeType: 1,
    innerText: text,
    textContent: text,
    getAttribute(attr) {
      if (attr === 'aria-expanded') return expanded;
      if (attr === 'aria-controls') return controls;
      if (attr === 'data-model-base') return modelBase;
      if (attr === 'data-model-label') return modelLabel;
      if (attr === 'aria-label') return ariaLabel;
      return null;
    },
    closest(sel) {
      return sel === core.SUBMENU_TRIGGER_SELECTOR ? this : null;
    }
  };
}

function makeOption({ text = '', hidden = false, display = '', checked = false } = {}) {
  return {
    nodeType: 1,
    innerText: text,
    textContent: text,
    style: { display, visibility: '' },
    getAttribute(attr) {
      if (attr === 'aria-hidden') return hidden ? 'true' : null;
      if (attr === 'aria-checked') return checked ? 'true' : 'false';
      return null;
    }
  };
}

test('findSubmenuTrigger detects Base UI menuitem submenu triggers safely', () => {
  const trigger = makeTrigger({ modelBase: 'Gemini Helium' });
  assert.equal(core.findSubmenuTrigger(trigger), trigger);
  assert.equal(core.findSubmenuTrigger(null), null);
  assert.equal(core.findSubmenuTrigger({}), null);
});

test('isSubmenuClosed distinguishes closed vs open triggers', () => {
  assert.equal(core.isSubmenuClosed(makeTrigger({ expanded: 'false' })), true);
  assert.equal(core.isSubmenuClosed(makeTrigger({ expanded: '' })), true);
  assert.equal(core.isSubmenuClosed(makeTrigger({ expanded: 'true' })), false);
  assert.equal(core.isSubmenuClosed(null), false);
});

test('getTriggerLabel prioritizes data-model-base then data-model-label then text', () => {
  assert.equal(core.getTriggerLabel(makeTrigger({ modelBase: 'Gemini Helium', text: 'Gemini Helium Medium New' })), 'Gemini Helium');
  assert.equal(core.getTriggerLabel(makeTrigger({ modelLabel: 'Orchestrator', text: 'Orchestrator Neon' })), 'Orchestrator');
  assert.equal(core.getTriggerLabel(makeTrigger({ text: 'View Usage\nDetails' })), 'View Usage');
  assert.equal(core.getTriggerLabel(makeTrigger({ ariaLabel: 'Main Agent' })), 'Main Agent');
});

test('findSubmenuContainer resolves aria-controls target safely', () => {
  const submenuEl = { id: ':r11j:' };
  const doc = { getElementById: (id) => (id === ':r11j:' ? submenuEl : null) };
  assert.equal(core.findSubmenuContainer(doc, makeTrigger({ controls: ':r11j:' })), submenuEl);
  assert.equal(core.findSubmenuContainer(doc, makeTrigger({ controls: '' })), null);
  assert.equal(core.findSubmenuContainer(null, makeTrigger({ controls: ':r11j:' })), null);
});

test('findSubmenuOptions filters hidden options and keeps checked flag', () => {
  const container = {
    querySelectorAll: () => [
      makeOption({ text: 'Hidden', hidden: true }),
      makeOption({ text: 'Gone', display: 'none' }),
      makeOption({ text: 'Low' }),
      makeOption({ text: 'Medium', checked: true }),
      makeOption({ text: 'High' }),
      makeOption({ text: 'Extra High' })
    ]
  };
  const opts = core.findSubmenuOptions(container);
  assert.equal(opts.length, 4);
  assert.deepEqual(opts.map(o => o.label), ['Low', 'Medium', 'High', 'Extra High']);
  assert.equal(opts[0].checked, false);
  assert.equal(opts[1].checked, true);
});

test('formatOpenAnnouncement produces clear Arabic status text', () => {
  assert.equal(core.formatOpenAnnouncement('Gemini Helium', [1, 2, 3, 4]), 'قائمة Gemini Helium مفتوحة، 4 خيارات');
  assert.equal(core.formatOpenAnnouncement('', []), 'قائمة فرعية مفتوحة');
});
