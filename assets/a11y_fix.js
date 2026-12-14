(()=>{
  const VERSION = '6';
  if (window.__agyA11yObserver && window.__agyA11yVersion === VERSION) {
    return 'already';
  }
  if (window.__agyA11yObserver) {
    try { window.__agyA11yObserver.disconnect(); } catch {}
  }
  window.__agyA11yVersion = VERSION;

  const SR_STYLE = 'position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;clip:rect(0,0,0,0);white-space:nowrap;border:0;';
  const HIDDEN_CE_STYLE = 'position:fixed;left:-9999px;top:0;width:1px;height:1px;opacity:0;pointer-events:none;overflow:hidden;';

  function announce(msg) {
    try {
      let el = document.getElementById('agy-a11y-status');
      if (!el) {
        el = document.createElement('div');
        el.id = 'agy-a11y-status';
        el.setAttribute('role', 'status');
        el.setAttribute('aria-live', 'polite');
        el.setAttribute('aria-atomic', 'true');
        el.setAttribute('style', SR_STYLE);
        document.body.appendChild(el);
      }
      el.textContent = '';
      setTimeout(() => { el.textContent = msg; }, 40);
    } catch {}
  }

  // --- PART 1: Zero-duplicate streaming word-span merger with strict cleanup ---
  function isMergedSpan(el) {
    return !!(el && el.nodeType === 1 && el.tagName === 'SPAN' && el.dataset && el.dataset.agyA11yMerged === '1');
  }

  function isWordSpan(el) {
    return !!(el && el.nodeType === 1 && el.tagName === 'SPAN' &&
      !isMergedSpan(el) &&
      (el.style.animation || '').includes('fade-in') &&
      el.children.length === 0);
  }

  function restoreHiddenElement(el) {
    if (el && el.nodeType === 1 && el.dataset && el.dataset.agyA11yHidden === '1') {
      el.removeAttribute('aria-hidden');
      delete el.dataset.agyA11yHidden;
    }
  }

  function fixBlock(block, globalActiveMerged) {
    const activeHidden = new Set();
    const activeMerged = new Set();
    const nodes = Array.from(block.childNodes);

    // Collect contiguous runs of direct fade-in word spans.
    // Non-empty text nodes and other elements (links, code, strong, etc.) always break a run,
    // so text outside word spans is NEVER duplicated into a merged span.
    const runs = [];
    let current = [];
    for (const node of nodes) {
      if (isWordSpan(node)) {
        current.push(node);
      } else if (isMergedSpan(node)) {
        // Existing merged span from a previous streaming tick does not split a contiguous run.
        continue;
      } else if (node.nodeType === 3 && !(node.nodeValue || '').trim()) {
        // Whitespace-only text node between word spans does not split a run.
        continue;
      } else {
        if (current.length >= 2) runs.push(current);
        current = [];
      }
    }
    if (current.length >= 2) runs.push(current);

    for (const run of runs) {
      const raw = run.map(s => s.textContent || '').join('');
      const core = raw.replace(/\s+/g, ' ').trim();
      if (!core) continue;
      const text = (/^\s/.test(raw) ? ' ' : '') + core + (/\s$/.test(raw) ? ' ' : '');

      for (const el of run) {
        activeHidden.add(el);
        if (el.getAttribute('aria-hidden') !== 'true') el.setAttribute('aria-hidden', 'true');
        if (el.dataset.agyA11yHidden !== '1') el.dataset.agyA11yHidden = '1';
      }

      const lastEl = run[run.length - 1];
      let next = lastEl.nextElementSibling;
      let merged = (isMergedSpan(next) && !activeMerged.has(next)) ? next : null;
      if (!merged) {
        merged = document.createElement('span');
        merged.dataset.agyA11yMerged = '1';
        merged.setAttribute('style', SR_STYLE);
        lastEl.after(merged);
      }
      if (merged.textContent !== text) merged.textContent = text;
      activeMerged.add(merged);
      globalActiveMerged.add(merged);
    }

    // Strict cleanup: once React settles word spans into plain text (FPb),
    // immediately remove all stale merged spans and restore any element we hid.
    for (const el of Array.from(block.children)) {
      if (isMergedSpan(el)) {
        if (!activeMerged.has(el)) el.remove();
      } else if (!activeHidden.has(el)) {
        restoreHiddenElement(el);
      }
    }
  }

  // --- PART 2: Stable accessible input box (Lexical paste-first, verified delivery, no focus theft) ---
  let isSending = false;
  let isSyncingTypeahead = false;
  const inputHooks = [];
  const activeContexts = new WeakMap();

  function restoreLexicalParagraphs(ce) {
    if (!ce) return;
    ce.querySelectorAll('p').forEach(p => {
      if (p.style.display === 'none') p.style.display = '';
      if (p.getAttribute('aria-hidden') === 'true') p.removeAttribute('aria-hidden');
    });
  }

  function hideSiblingPlaceholders(parent, ce, wrap) {
    if (!parent) return;
    for (const child of Array.from(parent.children)) {
      if (child === ce || child === wrap) continue;
      if (child.tagName === 'P' ||
          child.getAttribute('data-lexical-placeholder') === 'true' ||
          (child.querySelector && child.querySelector('[data-lexical-placeholder="true"]'))) {
        if (child.style.display !== 'none') child.style.display = 'none';
        if (child.getAttribute('aria-hidden') !== 'true') child.setAttribute('aria-hidden', 'true');
      }
    }
  }

  function makeDataTransfer(text) {
    try {
      const dt = new DataTransfer();
      dt.setData('text/plain', text);
      return dt;
    } catch {
      return {
        getData: (type) => (type === 'text/plain' || type === 'text' ? text : ''),
        setData: () => {},
        types: ['text/plain'],
        items: [],
        files: []
      };
    }
  }

  function dispatchPaste(el, text) {
    const dt = makeDataTransfer(text);
    let ev;
    try {
      ev = new ClipboardEvent('paste', { clipboardData: dt, bubbles: true, cancelable: true });
    } catch {
      ev = new Event('paste', { bubbles: true, cancelable: true });
    }
    try {
      if (!ev.clipboardData || ev.clipboardData.getData('text/plain') !== text) {
        Object.defineProperty(ev, 'clipboardData', { value: dt, configurable: true });
      }
    } catch {}
    el.dispatchEvent(ev);
  }

  function setSelectionIn(el, selectAll) {
    try {
      const sel = window.getSelection();
      if (!sel) return;
      const range = document.createRange();
      range.selectNodeContents(el);
      if (!selectAll) range.collapse(false);
      sel.removeAllRanges();
      sel.addRange(range);
      document.dispatchEvent(new Event('selectionchange'));
    } catch {}
  }

  function clearEditorIfNeeded(el) {
    if (!((el.textContent || '').trim())) return;
    setSelectionIn(el, true);
    try {
      el.dispatchEvent(new KeyboardEvent('keydown', {
        key: 'a', code: 'KeyA', keyCode: 65, which: 65, ctrlKey: true, bubbles: true, cancelable: true
      }));
      el.dispatchEvent(new KeyboardEvent('keydown', {
        key: 'Backspace', code: 'Backspace', keyCode: 8, which: 8, bubbles: true, cancelable: true
      }));
    } catch {}
    try { document.execCommand('delete', false, null); } catch {}
  }

  function injectTextIntoEditor(el, text, onDone) {
    restoreLexicalParagraphs(el);
    try { el.focus({ preventScroll: true }); } catch {}
    const hadStale = !!((el.textContent || '').trim());
    if (hadStale) clearEditorIfNeeded(el);

    const runInsert = () => {
      setSelectionIn(el, false);
      // Tier 1: Native Lexical ClipboardEvent('paste') — handled by forcePlainTextPaste / PASTE_COMMAND
      dispatchPaste(el, text);

      setTimeout(() => {
        if ((el.textContent || '').trim().length > 0) {
          onDone(true);
          return;
        }
        // Tier 2: Lexical beforeinput insertFromDrop with DataTransfer
        try {
          el.focus({ preventScroll: true });
          setSelectionIn(el, false);
          const dt = makeDataTransfer(text);
          el.dispatchEvent(new InputEvent('beforeinput', {
            inputType: 'insertFromDrop', data: text, dataTransfer: dt, bubbles: true, cancelable: true
          }));
        } catch {}

        setTimeout(() => {
          if ((el.textContent || '').trim().length > 0) {
            onDone(true);
            return;
          }
          // Tier 3: DOM selection + execCommand('insertText') fallback
          try {
            el.focus({ preventScroll: true });
            setSelectionIn(el, true);
            document.execCommand('insertText', false, text);
          } catch {}

          setTimeout(() => {
            onDone((el.textContent || '').trim().length > 0);
          }, 45);
        }, 45);
      }, 45);
    };

    if (hadStale) setTimeout(runInsert, 25);
    else runInsert();
  }

  function findNativeSendBtn(box) {
    if (!box) return null;
    const direct = box.querySelector('button[data-testid="send-button"]');
    if (direct && !direct.disabled) return direct;
    return [...box.querySelectorAll('button')].find(b =>
      b.dataset.agySendBtn !== '1' && b.id !== 'agy-send-btn' && !b.disabled &&
      /send|submit/i.test(
        (b.getAttribute('aria-label') || '') + ' ' +
        (b.getAttribute('data-testid') || '') + ' ' +
        (b.getAttribute('title') || '')
      )
    ) || null;
  }

  function attachFocusGuard(ce, box) {
    if (!ce || ce.dataset.agyFocusGuard === '1') return;
    ce.dataset.agyFocusGuard = '1';
    ce.addEventListener('focus', () => {
      if (!isSending && !isSyncingTypeahead) {
        const ta = box.querySelector('textarea[data-agy-accessible-box="1"]') || document.getElementById('accessible-box');
        if (ta) ta.focus({ preventScroll: true });
      }
    });
  }

  function setupSingleInputBox(box) {
    const ce = box.querySelector('[contenteditable="true"]');
    if (!ce) return;
    const parent = ce.parentElement;
    if (!parent) return;

    restoreLexicalParagraphs(ce);

    const existingWrap = box.querySelector('[data-agy-input-wrap="1"]');
    if (existingWrap && existingWrap.dataset.agyV6 === '1' && existingWrap.isConnected && existingWrap.parentElement === parent) {
      if (ce.getAttribute('aria-hidden') !== 'true') ce.setAttribute('aria-hidden', 'true');
      if (ce.getAttribute('tabindex') !== '-1') ce.setAttribute('tabindex', '-1');
      if (!isSending && !isSyncingTypeahead && ce.style.left !== '-9999px') ce.setAttribute('style', HIDDEN_CE_STYLE);
      attachFocusGuard(ce, box);
      hideSiblingPlaceholders(parent, ce, existingWrap);
      const existingCtx = activeContexts.get(box);
      if (existingCtx) inputHooks.forEach(fn => { try { fn(existingCtx); } catch {} });
      return;
    }

    // Preserve any text typed in an older textarea version before upgrading
    const oldTa = box.querySelector('textarea[data-agy-accessible-box="1"], #accessible-box');
    const savedText = oldTa ? oldTa.value : '';
    const wasFocused = !!(oldTa && document.activeElement === oldTa);
    if (existingWrap) existingWrap.remove();
    const legacyWrap = box.querySelector('#agy-input-wrap');
    if (legacyWrap) legacyWrap.remove();
    if (oldTa && oldTa.isConnected) oldTa.remove();
    const oldBtn = box.querySelector('button[data-agy-send-btn="1"], #agy-send-btn');
    if (oldBtn && oldBtn.isConnected) oldBtn.remove();

    // Move Lexical contenteditable off-screen (keep display != none so Lexical stays mounted)
    ce.setAttribute('style', HIDDEN_CE_STYLE);
    ce.setAttribute('aria-hidden', 'true');
    ce.setAttribute('tabindex', '-1');
    attachFocusGuard(ce, box);

    // Build wrapper with native textarea + accessible Send button.
    // Class 'no-focus-agent-input' tells Antigravity not to steal focus or intercept pointerdown.
    const wrap = document.createElement('div');
    wrap.className = 'no-focus-agent-input';
    wrap.dataset.agyInputWrap = '1';
    wrap.dataset.agyV6 = '1';
    if (!document.getElementById('agy-input-wrap')) wrap.id = 'agy-input-wrap';
    wrap.style.cssText = 'display:flex;align-items:flex-end;gap:8px;width:100%;';

    const ta = document.createElement('textarea');
    ta.dataset.agyAccessibleBox = '1';
    ta.dataset.agyV2 = '1';
    ta.dataset.agyV5 = '1';
    if (!document.getElementById('accessible-box')) ta.id = 'accessible-box';
    ta.setAttribute('aria-label', 'اكتب رسالتك');
    ta.setAttribute('dir', 'auto');
    ta.setAttribute('rows', '2');
    ta.setAttribute('autocomplete', 'off');
    ta.setAttribute('enterkeyhint', 'send');
    ta.className = 'no-focus-agent-input w-full p-2 bg-transparent text-foreground border-none outline-none resize-none leading-6';
    ta.style.cssText = 'flex:1;min-height:48px;max-height:160px;overflow-y:auto;';
    ta.value = savedText;

    const btn = document.createElement('button');
    btn.dataset.agySendBtn = '1';
    if (!document.getElementById('agy-send-btn')) btn.id = 'agy-send-btn';
    btn.type = 'button';
    btn.className = 'no-focus-agent-input';
    btn.setAttribute('aria-label', 'إرسال الرسالة');
    btn.textContent = 'إرسال';
    btn.style.cssText = 'min-width:64px;min-height:48px;padding:8px 14px;border-radius:10px;background:#2563eb;color:#fff;font-weight:600;font-size:14px;flex-shrink:0;cursor:pointer;border:none;';

    const ctx = { box, wrap, ta, ce, prepareSend: null, resetTypeahead: null };
    activeContexts.set(box, ctx);

    function finishSend(cleared, statusMsg) {
      if (cleared) {
        ta.value = '';
        if (ctx.resetTypeahead) try { ctx.resetTypeahead(); } catch {}
      }
      setTimeout(() => {
        isSending = false;
        btn.disabled = false;
        ta.focus({ preventScroll: true });
        if (statusMsg) announce(statusMsg);
      }, 80);
    }

    function sendMessage() {
      if (isSending) return;
      const text = ta.value;
      if (!text || !text.trim()) return;
      const liveCe = box.querySelector('[contenteditable="true"]');
      if (!liveCe) {
        announce('تعذر العثور على مربع المحادثة');
        return;
      }

      isSending = true;
      btn.disabled = true;

      try {
        const submitAfterInsert = () => {
          let attempts = 0;
          const maxAttempts = 20;
          function trySubmit() {
            const nativeSend = findNativeSendBtn(box);
            if (nativeSend) {
              nativeSend.click();
              finishSend(true, 'تم إرسال الرسالة');
              return;
            }
            if (++attempts < maxAttempts) {
              setTimeout(trySubmit, 35);
              return;
            }
            // Fallback 1: Ctrl+Enter bypasses enterToSendOnTouch=false & sendWithModEnter=true
            try {
              liveCe.focus({ preventScroll: true });
              liveCe.dispatchEvent(new KeyboardEvent('keydown', {
                key: 'Enter', code: 'Enter', keyCode: 13, which: 13,
                ctrlKey: true, bubbles: true, cancelable: true
              }));
            } catch {}
            setTimeout(() => {
              if (!((liveCe.textContent || '').trim())) {
                finishSend(true, 'تم إرسال الرسالة');
                return;
              }
              // Fallback 2: Plain Enter
              try {
                liveCe.focus({ preventScroll: true });
                liveCe.dispatchEvent(new KeyboardEvent('keydown', {
                  key: 'Enter', code: 'Enter', keyCode: 13, which: 13,
                  bubbles: true, cancelable: true
                }));
              } catch {}
              setTimeout(() => {
                const cleared = !((liveCe.textContent || '').trim());
                finishSend(cleared, cleared ? 'تم إرسال الرسالة' : 'تعذر إرسال الرسالة، النص ما زال محفوظاً');
              }, 140);
            }, 140);
          }
          trySubmit();
        };

        if (ctx.prepareSend && ctx.prepareSend(liveCe, text)) {
          submitAfterInsert();
          return;
        }

        injectTextIntoEditor(liveCe, text, (inserted) => {
          if (!inserted) {
            finishSend(false, 'تعذر إدخال النص، النص محفوظ في مربع الكتابة');
            return;
          }
          submitAfterInsert();
        });
      } catch {
        finishSend(false, 'حدث خطأ أثناء الإرسال، النص ما زال محفوظاً');
      }
    }

    btn.addEventListener('click', (e) => {
      e.preventDefault();
      sendMessage();
    });

    ta.addEventListener('keydown', (e) => {
      if (ta.dataset.agyTypeaheadOpen === '1') return;
      if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && e.keyCode !== 229) {
        e.preventDefault();
        sendMessage();
      }
    });

    wrap.appendChild(ta);
    wrap.appendChild(btn);
    parent.insertBefore(wrap, ce);
    hideSiblingPlaceholders(parent, ce, wrap);
    inputHooks.forEach(fn => { try { fn(ctx); } catch {} });
    if (wasFocused) ta.focus({ preventScroll: true });
  }

  function setupInputBox() {
    document.querySelectorAll('[data-testid="agent-input-box"]').forEach(setupSingleInputBox);
  }

  let isScanning = false;
  function scanAll() {
    if (isScanning) return;
    isScanning = true;
    try {
      const globalActiveMerged = new Set();
      const blocks = document.querySelectorAll(
        '[data-markdown-root] p, [data-markdown-root] li, [data-markdown-root] h1, ' +
        '[data-markdown-root] h2, [data-markdown-root] h3, [data-markdown-root] h4, ' +
        '[data-markdown-root] h5, [data-markdown-root] h6, [data-markdown-root] blockquote, ' +
        '[data-markdown-root] td, [data-markdown-root] th'
      );
      blocks.forEach(b => fixBlock(b, globalActiveMerged));

      // Remove any orphaned merged spans anywhere in the document
      document.querySelectorAll('span[data-agy-a11y-merged="1"]').forEach(m => {
        if (!globalActiveMerged.has(m)) m.remove();
      });

      setupInputBox();
    } finally {
      isScanning = false;
    }
  }

  let timer = null;
  function scheduleScan() {
    if (isScanning) return;
    if (timer) clearTimeout(timer);
    timer = setTimeout(scanAll, 120);
  }

  function ensurePwaManifest() {
    if (document.querySelector('link[rel="manifest"][data-agy-pwa="1"]')) return;
    try {
      const makeIcon = (sz) => {
        const c = document.createElement('canvas');
        c.width = sz; c.height = sz;
        const g = c.getContext('2d');
        g.fillStyle = '#0f172a';
        g.fillRect(0, 0, sz, sz);
        g.strokeStyle = '#38bdf8';
        g.lineWidth = Math.max(4, Math.floor(sz / 32));
        g.fillStyle = '#1e293b';
        const pad = Math.floor(sz * 0.12);
        g.beginPath();
        g.arc(sz / 2, sz / 2, sz / 2 - pad, 0, Math.PI * 2);
        g.fill();
        g.stroke();
        g.fillStyle = '#f8fafc';
        g.font = 'bold ' + Math.floor(sz * 0.42) + 'px sans-serif';
        g.textAlign = 'center';
        g.textBaseline = 'middle';
        g.fillText('A', sz / 2, sz / 2 + Math.floor(sz * 0.03));
        return c.toDataURL('image/png');
      };
      const origin = location.origin + '/';
      const manifest = {
        id: origin,
        name: 'Antigravity',
        short_name: 'Antigravity',
        start_url: origin,
        scope: origin,
        display: 'standalone',
        background_color: '#0f172a',
        theme_color: '#0f172a',
        icons: [
          { src: makeIcon(192), sizes: '192x192', type: 'image/png', purpose: 'any' },
          { src: makeIcon(512), sizes: '512x512', type: 'image/png', purpose: 'any' }
        ]
      };
      let link = document.querySelector('link[rel="manifest"]');
      if (!link) {
        link = document.createElement('link');
        link.rel = 'manifest';
        document.head.appendChild(link);
      }
      link.dataset.agyPwa = '1';
      link.href = 'data:application/manifest+json;charset=utf-8,' + encodeURIComponent(JSON.stringify(manifest));
    } catch {}
  }

  window.__agyA11yBridge = {
    announce,
    setTypeaheadSyncing: (v) => { isSyncingTypeahead = !!v; },
    isTypeaheadSyncing: () => isSyncingTypeahead,
    injectTextIntoEditor,
    clearEditorIfNeeded,
    setSelectionIn,
    dispatchPaste,
    registerInputHook: (fn) => {
      if (typeof fn !== 'function') return;
      inputHooks.push(fn);
      document.querySelectorAll('[data-testid="agent-input-box"]').forEach((b) => {
        const c = activeContexts.get(b);
        if (c) try { fn(c); } catch {}
      });
    }
  };

  ensurePwaManifest();
  scanAll();
  const obs = new MutationObserver(scheduleScan);
  obs.observe(document.body, { childList: true, subtree: true, characterData: true });
  window.__agyA11yObserver = obs;
  return 'ok';
})()
