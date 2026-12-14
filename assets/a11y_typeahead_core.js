(() => {
  'use strict';

  function extractActiveTrigger(text, cursorPos) {
    if (typeof text !== 'string') return null;
    const pos = typeof cursorPos === 'number' ? cursorPos : text.length;
    if (pos < 1 || pos > text.length) return null;
    const before = text.slice(0, pos);
    const match = before.match(/(?:^|\s)([/@][^\s]*)$/);
    if (!match) return null;
    const token = match[1];
    const start = pos - token.length;
    return {
      trigger: token.charAt(0),
      query: token.slice(1),
      token,
      start,
      end: pos
    };
  }

  function replaceTriggerToken(text, triggerInfo, replacement) {
    if (!triggerInfo || typeof text !== 'string') {
      return { text: text || '', cursorPos: 0 };
    }
    const prefix = text.slice(0, triggerInfo.start);
    const suffix = text.slice(triggerInfo.end);
    const needsSpace = suffix.length === 0 || !/^\s/.test(suffix);
    const inserted = needsSpace ? replacement + ' ' : replacement;
    return {
      text: prefix + inserted + suffix,
      cursorPos: prefix.length + inserted.length
    };
  }

  function formatInsertionText(trigger, label) {
    const clean = String(label || '').trim();
    if (!clean) return trigger;
    if (clean.startsWith(trigger)) return clean;
    return trigger + clean;
  }

  function isElementHidden(el, ownPanel) {
    if (!el) return true;
    if (ownPanel && ownPanel.contains && ownPanel.contains(el)) return true;
    if (el.closest && el.closest('[data-agy-typeahead="1"]')) return true;
    let cur = el;
    while (cur && cur.nodeType === 1) {
      if (cur.getAttribute && cur.getAttribute('aria-hidden') === 'true') return true;
      if (cur.style && (cur.style.display === 'none' || cur.style.visibility === 'hidden')) return true;
      cur = cur.parentElement;
    }
    return false;
  }

  function extractOptionDetails(el) {
    const raw = (el.innerText !== undefined ? el.innerText : el.textContent) || '';
    const lines = raw.split(/\r?\n/).map(s => s.trim()).filter(Boolean);
    const aria = el.getAttribute ? (el.getAttribute('aria-label') || '').trim() : '';
    const label = lines[0] || aria;
    if (!label) return null;
    const description = lines.length > 1 ? lines.slice(1).join(' - ') : (aria && aria !== label ? aria : '');
    const category = el.getAttribute ? (el.getAttribute('data-category') || '') : '';
    return { label, description, category };
  }

  function collectCandidates(doc, ce) {
    const groups = [];
    if (ce && ce.getAttribute) {
      const ids = [ce.getAttribute('aria-controls'), ce.getAttribute('aria-owns')].filter(Boolean);
      for (const id of ids) {
        const target = doc.getElementById(id);
        if (target) groups.push(target.querySelectorAll('[role="option"], [role="menuitem"], li, button'));
      }
    }
    const selectors = [
      '#typeahead-menu [role="option"], #typeahead-menu li, #typeahead-menu button',
      '[role="listbox"]:not([data-agy-typeahead="1"]) [role="option"]',
      '[role="menu"]:not([data-agy-typeahead="1"]) [role="menuitem"]',
      '[data-lexical-typeahead] [role="option"], [data-typeahead-menu] [role="option"]'
    ];
    for (const sel of selectors) {
      groups.push(doc.querySelectorAll(sel));
    }
    return groups;
  }

  function findNativeMenuOptions(doc, ownPanel, ce) {
    if (!doc || !doc.querySelectorAll) return [];
    const groups = collectCandidates(doc, ce);
    const seen = new Set();
    const results = [];
    for (const list of groups) {
      if (!list || !list.length) continue;
      for (const el of list) {
        if (seen.has(el) || isElementHidden(el, ownPanel)) continue;
        seen.add(el);
        const info = extractOptionDetails(el);
        if (!info) continue;
        const prev = results[results.length - 1];
        if (prev && prev.label === info.label && prev.description === info.description) continue;
        results.push({
          label: info.label,
          description: info.description,
          category: info.category,
          element: el,
          index: results.length
        });
      }
      if (results.length > 0) break;
    }
    return results;
  }

  function insertTokenIntoLexical(bridge, ce, token, preserveExisting) {
    bridge.setTypeaheadSyncing(true);
    try {
      try { ce.focus({ preventScroll: true }); } catch {}
      if (!preserveExisting) bridge.clearEditorIfNeeded(ce);
      bridge.setSelectionIn(ce, false);
      let inserted = false;
      try { inserted = document.execCommand('insertText', false, token); } catch {}
      if (!inserted) bridge.dispatchPaste(ce, token);
      bridge.setSelectionIn(ce, false);
    } finally {
      bridge.setTypeaheadSyncing(false);
    }
  }

  function clickNativeElement(el) {
    if (!el || !el.isConnected) return false;
    try {
      el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }));
      el.click();
      return true;
    } catch { return false; }
  }

  const api = {
    extractActiveTrigger, replaceTriggerToken, formatInsertionText,
    findNativeMenuOptions, insertTokenIntoLexical, clickNativeElement
  };
  if (typeof window !== 'undefined') window.__agyTypeaheadCore = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})();
