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
    const dom = window.__agyTypeaheadBridge;
    const bridge = window.__agyA11yBridge;
    if (!core || !ui || !dom || !bridge) return;

    ta.dataset.agyTypeaheadBound = '1';
    let syncTimer = null;
    let pollTimer = null;
    let syncSeq = 0;
    let activeTrigger = null;
    let dismissedKey = '';
    let lastAnnounceKey = '';
    let nativeSynced = false;
    let hasNativeMentions = false;
    const insertedMentions = [];

    const getLiveCe = () => box.querySelector('[contenteditable="true"]') || ce;
    const triggerKey = (t) => (t ? t.start + ':' + t.token : '');

    const panel = ui.createTypeaheadPanel(box, wrap, {
      onSelect: handleSelect,
      onClose: () => dismissCurrent(true, true)
    });
    function closePanel(dismissNative) {
      syncSeq++;
      if (syncTimer) { clearTimeout(syncTimer); syncTimer = null; }
      if (pollTimer) { clearTimeout(pollTimer); pollTimer = null; }
      const shouldDismiss = dismissNative && (panel.isOpen() || !!activeTrigger || nativeSynced);
      panel.hide();
      ta.dataset.agyTypeaheadOpen = '0';
      activeTrigger = null;
      if (shouldDismiss) {
        nativeSynced = false;
        dom.dismissNativeMenu(bridge, getLiveCe(), !hasNativeMentions);
      }
    }

    function dismissCurrent(refocusTa, removeTrigger) {
      const cur = activeTrigger || core.extractActiveTrigger(ta.value, ta.selectionStart);
      if (removeTrigger && cur) {
        if (dom.removeTriggerFromInput(core, ta, cur)) { hasNativeMentions = false; insertedMentions.length = 0; }
        dismissedKey = '';
        bridge.announce('تم إغلاق القائمة وحذف العلامة');
      } else if (cur) { dismissedKey = triggerKey(cur); }
      closePanel(true);
      if (refocusTa) ta.focus({ preventScroll: true });
    }

    function pollNativeOptions(triggerObj, attempt, seq) {
      if (seq !== syncSeq) return;
      const cur = core.extractActiveTrigger(ta.value, ta.selectionStart);
      if (!cur || triggerKey(cur) !== triggerKey(triggerObj)) { closePanel(true); return; }
      const options = core.findNativeMenuOptions(document, panel.getPanelEl(), getLiveCe());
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
        pollTimer = setTimeout(() => pollNativeOptions(triggerObj, attempt + 1, seq), POLL_INTERVAL_MS);
      } else { panel.hide(); ta.dataset.agyTypeaheadOpen = '0'; }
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
        if (triggerObj.trigger === '@') { hasNativeMentions = true; insertedMentions.push(formatted); }
        bridge.announce('تم اختيار ' + item.label);
      }
      nativeSynced = false;
      closePanel(false);
      ta.focus({ preventScroll: true });
    }

    function handleSelect(item, index) {
      const trig = activeTrigger;
      if (!trig) return;
      dom.activateNativeOption(core, bridge, getLiveCe(), panel.getPanelEl(), trig, item, index, hasNativeMentions, (c) => applySelectionToTextarea(trig, item, c));
    }

    function scheduleSync() {
      if (!ta.value.trim()) { hasNativeMentions = false; insertedMentions.length = 0; }
      const trig = core.extractActiveTrigger(ta.value, ta.selectionStart);
      if (!trig) { dismissedKey = ''; lastAnnounceKey = ''; closePanel(true); return; }
      const key = triggerKey(trig);
      if (dismissedKey && key === dismissedKey) return;
      dismissedKey = '';
      if (syncTimer) clearTimeout(syncTimer);
      if (pollTimer) { clearTimeout(pollTimer); pollTimer = null; }
      const seq = ++syncSeq;
      syncTimer = setTimeout(() => {
        if (seq !== syncSeq) return;
        const latest = core.extractActiveTrigger(ta.value, ta.selectionStart);
        if (!latest || triggerKey(latest) !== key) { closePanel(true); return; }
        activeTrigger = latest;
        const liveCe = getLiveCe();
        if (!liveCe) return;
        nativeSynced = true;
        dom.insertTokenIntoLexical(bridge, liveCe, latest.token, hasNativeMentions);
        ta.focus({ preventScroll: true });
        pollNativeOptions(latest, 0, seq);
      }, SYNC_DEBOUNCE_MS);
    }

    dom.bindTypeaheadEvents(ta, wrap, panel, {
      onSync: scheduleSync,
      onDismiss: dismissCurrent,
      isActive: () => panel.isOpen() || nativeSynced
    });

    ctx.prepareSend = (liveCe, fullText) => hasNativeMentions && dom.appendMentionRemainder(bridge, liveCe, fullText, insertedMentions);
    ctx.resetTypeahead = () => { hasNativeMentions = false; insertedMentions.length = 0; nativeSynced = false; closePanel(false); };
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
