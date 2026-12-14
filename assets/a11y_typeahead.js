(() => {
  'use strict';

  const SYNC_DEBOUNCE_MS = 180;
  const POLL_INTERVAL_MS = 45;
  const POLL_MAX_ATTEMPTS = 7;

  function setupBox(ctx) {
    const { box, wrap, ta, ce } = ctx;
    if (!ta || ta.dataset.agyTypeaheadBound === '1') return;
    const core = window.__agyTypeaheadCore;
    const ui = window.__agyTypeaheadUi;
    const bridge = window.__agyA11yBridge;
    if (!core || !ui || !bridge) return;

    ta.dataset.agyTypeaheadBound = '1';
    let syncTimer = null;
    let pollTimer = null;
    let activeTrigger = null;
    let lastAnnounceKey = '';
    let hasNativeMentions = false;
    const insertedMentions = [];

    const panel = ui.createTypeaheadPanel(box, wrap, {
      onSelect: handleSelect,
      onClose: () => { ta.dataset.agyTypeaheadOpen = '0'; ta.focus({ preventScroll: true }); }
    });

    function closePanel() {
      if (pollTimer) { clearTimeout(pollTimer); pollTimer = null; }
      panel.hide();
      ta.dataset.agyTypeaheadOpen = '0';
      activeTrigger = null;
    }

    function pollNativeOptions(triggerObj, attempt) {
      const options = core.findNativeMenuOptions(document, panel.getPanelEl(), ce);
      if (options.length > 0) {
        panel.show(triggerObj.trigger, options);
        ta.dataset.agyTypeaheadOpen = '1';
        const key = triggerObj.trigger + ':' + options.length;
        if (key !== lastAnnounceKey) {
          lastAnnounceKey = key;
          const prefix = triggerObj.trigger === '/' ? 'قائمة الأوامر: ' : 'قائمة المنشن: ';
          bridge.announce(prefix + options.length + ' نتائج');
        }
        return;
      }
      if (attempt < POLL_MAX_ATTEMPTS) {
        pollTimer = setTimeout(() => pollNativeOptions(triggerObj, attempt + 1), POLL_INTERVAL_MS);
      } else {
        panel.hide();
        ta.dataset.agyTypeaheadOpen = '0';
      }
    }

    function applySelectionToTextarea(triggerObj, item, clearedByCommand) {
      if (clearedByCommand) {
        const res = core.replaceTriggerToken(ta.value, triggerObj, '');
        ta.value = res.text.trim() ? res.text : '';
        bridge.announce('تم تنفيذ الأمر ' + item.label);
      } else {
        const formatted = core.formatInsertionText(triggerObj.trigger, item.label);
        const res = core.replaceTriggerToken(ta.value, triggerObj, formatted);
        ta.value = res.text;
        ta.setSelectionRange(res.cursorPos, res.cursorPos);
        if (triggerObj.trigger === '@') {
          hasNativeMentions = true;
          insertedMentions.push(formatted);
        }
        bridge.announce('تم اختيار ' + item.label);
      }
      closePanel();
      ta.focus({ preventScroll: true });
    }

    function handleSelect(item, index) {
      const trig = activeTrigger;
      if (!trig) return;
      const liveCe = box.querySelector('[contenteditable="true"]') || ce;
      const finalize = () => {
        setTimeout(() => {
          const ceEmpty = !((liveCe.textContent || '').trim());
          const clearedByCommand = trig.trigger === '/' && ceEmpty;
          applySelectionToTextarea(trig, item, clearedByCommand);
        }, 65);
      };
      if (core.clickNativeElement(item.element)) { finalize(); return; }
      core.insertTokenIntoLexical(bridge, liveCe, trig.token, hasNativeMentions);
      setTimeout(() => {
        const refreshed = core.findNativeMenuOptions(document, panel.getPanelEl(), liveCe);
        const match = refreshed.find(o => o.label === item.label) || refreshed[index];
        if (match) core.clickNativeElement(match.element);
        finalize();
      }, 60);
    }

    function scheduleSync() {
      if (syncTimer) clearTimeout(syncTimer);
      syncTimer = setTimeout(() => {
        const trig = core.extractActiveTrigger(ta.value, ta.selectionStart);
        if (!trig) { closePanel(); lastAnnounceKey = ''; return; }
        activeTrigger = trig;
        const liveCe = box.querySelector('[contenteditable="true"]') || ce;
        if (!liveCe) return;
        core.insertTokenIntoLexical(bridge, liveCe, trig.token, hasNativeMentions);
        ta.focus({ preventScroll: true });
        if (pollTimer) clearTimeout(pollTimer);
        pollNativeOptions(trig, 0);
      }, SYNC_DEBOUNCE_MS);
    }

    ta.addEventListener('input', scheduleSync);
    ta.addEventListener('click', scheduleSync);
    ta.addEventListener('keydown', (e) => {
      if (!panel.isOpen()) return;
      if (e.key === 'ArrowDown') { e.preventDefault(); panel.moveSelection(1); }
      else if (e.key === 'ArrowUp') { e.preventDefault(); panel.moveSelection(-1); }
      else if (e.key === 'Escape') { e.preventDefault(); closePanel(); }
      else if (e.key === 'Tab' || (e.key === 'Enter' && !e.shiftKey)) {
        e.preventDefault();
        panel.selectActive();
      }
    });

    ctx.prepareSend = (liveCe, fullText) => {
      if (!hasNativeMentions || !((liveCe.textContent || '').trim())) return false;
      let remainder = fullText;
      for (const m of insertedMentions) remainder = remainder.replace(m, ' ');
      remainder = remainder.replace(/\s+/g, ' ').trim();
      if (remainder) core.insertTokenIntoLexical(bridge, liveCe, ' ' + remainder, true);
      return true;
    };
    ctx.resetTypeahead = () => {
      hasNativeMentions = false;
      insertedMentions.length = 0;
      closePanel();
    };
  }

  function init() {
    const bridge = window.__agyA11yBridge;
    if (!bridge || bridge.__typeaheadRegistered) return;
    bridge.__typeaheadRegistered = true;
    bridge.registerInputHook(setupBox);
  }

  init();
  window.__agyTypeahead = { init, setupBox };
})();
