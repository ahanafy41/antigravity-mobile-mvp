(() => {
  'use strict';

  const POLL_INTERVAL_MS = 45;
  const POLL_MAX_ATTEMPTS = 12;
  const ARROW_RIGHT_KEY_CODE = 39;

  function announce(msg) {
    const bridge = typeof window !== 'undefined' ? window.__agyA11yBridge : null;
    if (bridge && typeof bridge.announce === 'function') bridge.announce(msg);
  }

  function safeFocus(el) {
    if (!el || typeof el.focus !== 'function') return;
    try {
      el.focus({ preventScroll: true });
    } catch {
      try { el.focus(); } catch {}
    }
  }

  function dispatchPointerAndMouse(trigger) {
    const hoverEvents = [
      ['pointerover', true],
      ['pointerenter', false],
      ['mouseover', true],
      ['mouseenter', false]
    ];
    for (const [type, bubbles] of hoverEvents) {
      try {
        const isPointer = type.startsWith('pointer') && typeof PointerEvent === 'function';
        const EvCtor = isPointer ? PointerEvent : MouseEvent;
        const init = isPointer ? { bubbles, pointerType: 'mouse' } : { bubbles };
        trigger.dispatchEvent(new EvCtor(type, init));
      } catch {}
    }
  }

  function dispatchArrowRight(trigger) {
    const init = {
      key: 'ArrowRight',
      code: 'ArrowRight',
      keyCode: ARROW_RIGHT_KEY_CODE,
      which: ARROW_RIGHT_KEY_CODE,
      bubbles: true,
      cancelable: true
    };
    try { trigger.dispatchEvent(new KeyboardEvent('keydown', init)); } catch {}
    try { trigger.dispatchEvent(new KeyboardEvent('keyup', init)); } catch {}
  }

  function dispatchOpenEvents(trigger) {
    safeFocus(trigger);
    dispatchPointerAndMouse(trigger);
    dispatchArrowRight(trigger);
  }

  function focusBestOption(container, options) {
    const active = document.activeElement;
    if (active && container.contains && container.contains(active)) return;
    const preferred = options.find(opt => opt.checked) || options[0];
    if (preferred && preferred.element) safeFocus(preferred.element);
  }

  function pollForSubmenu(core, trigger, attempt) {
    if (!trigger || !trigger.isConnected) return;
    const container = core.findSubmenuContainer(document, trigger);
    if (container) {
      const options = core.findSubmenuOptions(container);
      if (options.length > 0) {
        focusBestOption(container, options);
        announce(core.formatOpenAnnouncement(core.getTriggerLabel(trigger), options));
        return;
      }
    }
    if (attempt < POLL_MAX_ATTEMPTS) {
      setTimeout(() => pollForSubmenu(core, trigger, attempt + 1), POLL_INTERVAL_MS);
    }
  }

  function handleCaptureClick(core, event) {
    if (!event || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    const trigger = core.findSubmenuTrigger(event.target);
    if (!trigger || !core.isSubmenuClosed(trigger)) return;
    event.preventDefault();
    event.stopPropagation();
    if (typeof event.stopImmediatePropagation === 'function') event.stopImmediatePropagation();
    dispatchOpenEvents(trigger);
    pollForSubmenu(core, trigger, 0);
  }

  function init() {
    if (typeof window === 'undefined' || typeof document === 'undefined') return;
    const core = window.__agySubmenuCore;
    if (!core || window.__agySubmenuBound) return;
    window.__agySubmenuBound = true;
    document.addEventListener('click', (event) => handleCaptureClick(core, event), true);
  }

  init();
  if (typeof window !== 'undefined') window.__agySubmenu = { init, dispatchOpenEvents, handleCaptureClick };
})();
