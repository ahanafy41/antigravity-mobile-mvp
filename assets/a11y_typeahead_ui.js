(() => {
  'use strict';

  const PANEL_STYLE = 'display:none;flex-direction:column;width:100%;margin-bottom:6px;' +
    'background:#0f172a;border:1px solid #334155;border-radius:12px;overflow:hidden;' +
    'box-shadow:0 8px 24px rgba(0,0,0,0.45);z-index:9999;';
  const HEADER_STYLE = 'display:flex;align-items:center;justify-content:space-between;' +
    'padding:4px 10px;background:#1e293b;border-bottom:1px solid #334155;min-height:48px;';
  const TITLE_STYLE = 'font-size:13px;font-weight:600;color:#e2e8f0;';
  const CLOSE_STYLE = 'min-width:48px;min-height:48px;padding:6px 12px;border-radius:8px;' +
    'background:transparent;color:#cbd5e1;border:1px solid #475569;font-size:13px;cursor:pointer;';
  const LIST_STYLE = 'max-height:220px;overflow-y:auto;display:flex;flex-direction:column;gap:2px;padding:4px;';
  const ITEM_BASE = 'width:100%;min-height:48px;padding:8px 12px;border:none;border-radius:8px;' +
    'text-align:start;display:flex;flex-direction:column;justify-content:center;gap:2px;cursor:pointer;';

  function buildOptionButton(item, idx, activeIdx, onPick) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'no-focus-agent-input';
    btn.setAttribute('role', 'option');
    btn.setAttribute('dir', 'auto');
    btn.setAttribute('aria-selected', idx === activeIdx ? 'true' : 'false');
    btn.setAttribute('aria-label', item.description ? item.label + ' - ' + item.description : item.label);
    btn.style.cssText = ITEM_BASE + 'background:' + (idx === activeIdx ? '#334155' : '#1e293b') + ';';

    const title = document.createElement('span');
    title.style.cssText = 'font-size:14px;font-weight:600;color:#f8fafc;line-height:1.3;';
    title.textContent = item.label;
    btn.appendChild(title);

    if (item.description) {
      const desc = document.createElement('span');
      desc.style.cssText = 'font-size:12px;color:#94a3b8;line-height:1.3;';
      desc.textContent = item.description;
      btn.appendChild(desc);
    }

    btn.addEventListener('pointerdown', (e) => { e.preventDefault(); e.stopPropagation(); });
    btn.addEventListener('click', (e) => { e.preventDefault(); e.stopPropagation(); onPick(item, idx); });
    return btn;
  }

  function createTypeaheadPanel(box, wrap, callbacks) {
    const doc = box.ownerDocument || document;
    const panel = doc.createElement('div');
    panel.className = 'no-focus-agent-input';
    panel.dataset.agyTypeahead = '1';
    panel.setAttribute('role', 'region');
    panel.setAttribute('aria-label', 'اقتراحات الإكمال التلقائي');
    panel.style.cssText = PANEL_STYLE;

    const header = doc.createElement('div');
    header.style.cssText = HEADER_STYLE;
    const titleEl = doc.createElement('span');
    titleEl.style.cssText = TITLE_STYLE;
    const closeBtn = doc.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'no-focus-agent-input';
    closeBtn.setAttribute('aria-label', 'إغلاق القائمة وحذف العلامة');
    closeBtn.textContent = 'إغلاق';
    closeBtn.style.cssText = CLOSE_STYLE;
    closeBtn.addEventListener('pointerdown', (e) => { e.preventDefault(); });

    const listEl = doc.createElement('div');
    listEl.setAttribute('role', 'listbox');
    listEl.style.cssText = LIST_STYLE;

    header.appendChild(titleEl);
    header.appendChild(closeBtn);
    panel.appendChild(header);
    panel.appendChild(listEl);
    wrap.parentElement.insertBefore(panel, wrap);

    let currentItems = [];
    let activeIdx = 0;
    let open = false;

    function renderItems() {
      listEl.innerHTML = '';
      currentItems.forEach((item, idx) => {
        const btn = buildOptionButton(item, idx, activeIdx, (pickedItem, pickedIdx) => {
          activeIdx = pickedIdx;
          if (callbacks && callbacks.onSelect) callbacks.onSelect(pickedItem, pickedIdx);
        });
        listEl.appendChild(btn);
      });
    }

    function updateHighlight() {
      const buttons = listEl.querySelectorAll('[role="option"]');
      buttons.forEach((btn, idx) => {
        const active = idx === activeIdx;
        btn.setAttribute('aria-selected', active ? 'true' : 'false');
        btn.style.background = active ? '#334155' : '#1e293b';
        if (active && btn.scrollIntoView) btn.scrollIntoView({ block: 'nearest' });
      });
    }

    function hide() {
      open = false;
      currentItems = [];
      activeIdx = 0;
      panel.style.display = 'none';
      listEl.innerHTML = '';
    }

    closeBtn.addEventListener('click', (e) => {
      e.preventDefault();
      hide();
      if (callbacks && callbacks.onClose) callbacks.onClose();
    });

    return {
      show(trigger, items) {
        currentItems = Array.isArray(items) ? items : [];
        if (currentItems.length === 0) { hide(); return; }
        activeIdx = 0;
        open = true;
        const label = trigger === '/' ? 'أوامر /' : 'منشن @';
        titleEl.textContent = label + ' (' + currentItems.length + ')';
        renderItems();
        panel.style.display = 'flex';
      },
      hide,
      isOpen: () => open,
      moveSelection(delta) {
        if (!open || currentItems.length === 0) return;
        activeIdx = (activeIdx + delta + currentItems.length) % currentItems.length;
        updateHighlight();
      },
      selectActive() {
        if (!open || !currentItems[activeIdx]) return false;
        if (callbacks && callbacks.onSelect) callbacks.onSelect(currentItems[activeIdx], activeIdx);
        return true;
      },
      getPanelEl: () => panel,
      destroy() { hide(); if (panel.isConnected) panel.remove(); }
    };
  }

  const api = { createTypeaheadPanel };
  if (typeof window !== 'undefined') window.__agyTypeaheadUi = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})();
