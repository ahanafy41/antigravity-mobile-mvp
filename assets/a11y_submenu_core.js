(() => {
  'use strict';

  const SUBMENU_TRIGGER_SELECTOR = '[role="menuitem"][aria-haspopup="menu"]';
  const SUBMENU_OPTION_SELECTOR = '[role="menuitemradio"], [role="menuitemcheckbox"], [role="menuitem"], button';

  function findSubmenuTrigger(target) {
    if (!target || typeof target.closest !== 'function') return null;
    const trigger = target.closest(SUBMENU_TRIGGER_SELECTOR);
    if (!trigger) return null;
    return trigger;
  }

  function isSubmenuClosed(trigger) {
    if (!trigger || typeof trigger.getAttribute !== 'function') return false;
    return trigger.getAttribute('aria-expanded') !== 'true';
  }

  function getTriggerLabel(trigger) {
    if (!trigger || typeof trigger.getAttribute !== 'function') return '';
    const modelBase = (trigger.getAttribute('data-model-base') || '').trim();
    if (modelBase) return modelBase;
    const modelLabel = (trigger.getAttribute('data-model-label') || '').trim();
    if (modelLabel) return modelLabel;
    const raw = (trigger.innerText !== undefined ? trigger.innerText : trigger.textContent) || '';
    const firstLine = raw.split(/\r?\n/).map(s => s.trim()).find(Boolean) || '';
    if (firstLine) return firstLine;
    return (trigger.getAttribute('aria-label') || '').trim();
  }

  function isHiddenOption(el) {
    if (!el) return true;
    if (typeof el.getAttribute === 'function' && el.getAttribute('aria-hidden') === 'true') return true;
    if (el.style && (el.style.display === 'none' || el.style.visibility === 'hidden')) return true;
    return false;
  }

  function findSubmenuContainer(doc, trigger) {
    if (!doc || !trigger || typeof trigger.getAttribute !== 'function') return null;
    const controlledId = (trigger.getAttribute('aria-controls') || '').trim();
    if (!controlledId || typeof doc.getElementById !== 'function') return null;
    return doc.getElementById(controlledId) || null;
  }

  function extractOptionText(el) {
    const raw = (el.innerText !== undefined ? el.innerText : el.textContent) || '';
    const clean = raw.replace(/\s+/g, ' ').trim();
    if (clean) return clean;
    return typeof el.getAttribute === 'function' ? (el.getAttribute('aria-label') || '').trim() : '';
  }

  function findSubmenuOptions(container) {
    if (!container || typeof container.querySelectorAll !== 'function') return [];
    const nodes = container.querySelectorAll(SUBMENU_OPTION_SELECTOR);
    const results = [];
    for (const el of nodes) {
      if (isHiddenOption(el)) continue;
      const label = extractOptionText(el);
      if (!label) continue;
      const checked = typeof el.getAttribute === 'function' && el.getAttribute('aria-checked') === 'true';
      results.push({ element: el, label, checked });
    }
    return results;
  }

  function formatOpenAnnouncement(label, options) {
    const count = Array.isArray(options) ? options.length : 0;
    const namePart = label ? 'قائمة ' + label : 'قائمة فرعية';
    if (count === 0) return namePart + ' مفتوحة';
    return namePart + ' مفتوحة، ' + count + ' خيارات';
  }

  const api = {
    SUBMENU_TRIGGER_SELECTOR,
    SUBMENU_OPTION_SELECTOR,
    findSubmenuTrigger,
    isSubmenuClosed,
    getTriggerLabel,
    findSubmenuContainer,
    findSubmenuOptions,
    formatOpenAnnouncement
  };

  if (typeof window !== 'undefined') window.__agySubmenuCore = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})();
