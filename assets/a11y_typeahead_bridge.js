(() => {
  'use strict';

  function insertTokenIntoLexical(bridge, ce, token, preserveExisting) {
    if (!bridge || !ce) return;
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
      el.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true }));
      el.click();
      return true;
    } catch { return false; }
  }

  function dismissNativeMenu(bridge, ce, shouldClear) {
    if (!bridge || !ce) return;
    const prev = document.activeElement;
    bridge.setTypeaheadSyncing(true);
    try {
      const esc = { key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true, cancelable: true };
      try { ce.focus({ preventScroll: true }); } catch {}
      try { ce.dispatchEvent(new KeyboardEvent('keydown', esc)); } catch {}
      try { ce.dispatchEvent(new KeyboardEvent('keyup', esc)); } catch {}
      if (shouldClear) bridge.clearEditorIfNeeded(ce);
      if (prev && prev !== ce && prev.focus) { try { prev.focus({ preventScroll: true }); } catch {} }
      else { try { ce.blur(); } catch {} }
    } finally {
      bridge.setTypeaheadSyncing(false);
    }
  }

  function activateNativeOption(core, bridge, liveCe, panelEl, trig, item, index, preserveExisting, onDone) {
    if (!liveCe) { if (onDone) onDone(false); return; }
    if (bridge && bridge.setTypeaheadSyncing) bridge.setTypeaheadSyncing(true);
    const finish = () => {
      setTimeout(() => {
        if (bridge && bridge.setTypeaheadSyncing) bridge.setTypeaheadSyncing(false);
        if (onDone) onDone(false);
      }, 65);
    };
    if (clickNativeElement(item && item.element)) { finish(); return; }
    insertTokenIntoLexical(bridge, liveCe, trig.token, preserveExisting);
    if (bridge && bridge.setTypeaheadSyncing) bridge.setTypeaheadSyncing(true);
    setTimeout(() => {
      const refreshed = core.findNativeMenuOptions(document, panelEl, liveCe);
      const match = refreshed.find(o => o.label === item.label) || refreshed[index];
      if (match) clickNativeElement(match.element);
      finish();
    }, 60);
  }

  function appendMentionRemainder(bridge, liveCe, fullText, insertedMentions) {
    if (!((liveCe.textContent || '').trim())) return false;
    let remainder = fullText;
    for (const m of insertedMentions) remainder = remainder.replace(m, ' ');
    remainder = remainder.replace(/\s+/g, ' ').trim();
    if (remainder) insertTokenIntoLexical(bridge, liveCe, ' ' + remainder, true);
    return true;
  }

  function bindTypeaheadEvents(ta, wrap, panel, handlers) {
    ta.addEventListener('input', handlers.onSync);
    ta.addEventListener('click', handlers.onSync);
    ta.addEventListener('keyup', (e) => {
      if (e.key === 'Backspace' || e.key === 'Delete') handlers.onSync();
    });
    document.addEventListener('click', (e) => {
      if (!handlers.isActive() || e.defaultPrevented) return;
      if (panel.getPanelEl().contains(e.target) || wrap.contains(e.target)) return;
      handlers.onDismiss(false);
    });
    ta.addEventListener('keydown', (e) => {
      if (!panel.isOpen()) return;
      if (e.key === 'ArrowDown') { e.preventDefault(); panel.moveSelection(1); }
      else if (e.key === 'ArrowUp') { e.preventDefault(); panel.moveSelection(-1); }
      else if (e.key === 'Escape') { e.preventDefault(); handlers.onDismiss(true); }
      else if (e.key === 'Tab' || (e.key === 'Enter' && !e.shiftKey)) {
        e.preventDefault();
        panel.selectActive();
      }
    });
  }

  function removeTriggerFromInput(core, ta, cur) {
    const res = core.replaceTriggerToken(ta.value, cur, '');
    ta.value = res.text;
    ta.setSelectionRange(res.cursorPos, res.cursorPos);
    return !ta.value.trim();
  }

  const api = {
    insertTokenIntoLexical, clickNativeElement, dismissNativeMenu,
    activateNativeOption, appendMentionRemainder, bindTypeaheadEvents, removeTriggerFromInput
  };
  if (typeof window !== 'undefined') window.__agyTypeaheadBridge = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})();
