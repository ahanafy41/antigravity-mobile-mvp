(()=>{
  const VERSION = '4';
  if (window.__agyA11yObserver && window.__agyA11yVersion === VERSION) {
    return 'already';
  }
  if (window.__agyA11yObserver) {
    try { window.__agyA11yObserver.disconnect(); } catch {}
  }
  window.__agyA11yVersion = VERSION;

  const SR_STYLE = 'position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;clip:rect(0,0,0,0);white-space:nowrap;border:0;';
  const HIDDEN_CE_STYLE = 'position:fixed;left:-9999px;top:0;width:1px;height:1px;opacity:0;pointer-events:none;overflow:hidden;';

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

  // --- PART 2: Stable accessible input box (no focus theft during typing/dictation) ---
  let isSending = false;

  function setupInputBox() {
    const box = document.querySelector('[data-testid="agent-input-box"]');
    if (!box) return;
    const ce = box.querySelector('[contenteditable="true"]');
    if (!ce) return;

    const existing = document.getElementById('accessible-box');
    if (existing && existing.dataset.agyV2 === '1' && existing.isConnected) {
      // Keep original contenteditable hidden from screen readers & tab order
      if (ce.getAttribute('aria-hidden') !== 'true') ce.setAttribute('aria-hidden', 'true');
      if (ce.getAttribute('tabindex') !== '-1') ce.setAttribute('tabindex', '-1');
      if (!isSending && ce.style.left !== '-9999px') ce.setAttribute('style', HIDDEN_CE_STYLE);
      return;
    }

    // Preserve any text typed in the old buggy textarea before replacing it
    const savedText = existing ? existing.value : '';
    const wasFocused = existing && document.activeElement === existing;
    if (existing) existing.remove();
    const oldBtn = document.getElementById('agy-send-btn');
    if (oldBtn) oldBtn.remove();

    // Hide placeholder paragraph if present
    const parent = ce.parentElement;
    if (!parent) return;
    const ph = parent.querySelector('p');
    if (ph) {
      ph.style.display = 'none';
      ph.setAttribute('aria-hidden', 'true');
    }

    // Move Lexical contenteditable off-screen (keep display != none so Lexical stays mounted)
    ce.setAttribute('style', HIDDEN_CE_STYLE);
    ce.setAttribute('aria-hidden', 'true');
    ce.setAttribute('tabindex', '-1');

    // If Antigravity code tries to auto-focus the hidden Lexical editor, redirect to textarea
    if (!ce.dataset.agyFocusGuard) {
      ce.dataset.agyFocusGuard = '1';
      ce.addEventListener('focus', () => {
        if (!isSending) {
          const ta = document.getElementById('accessible-box');
          if (ta) ta.focus({ preventScroll: true });
        }
      });
    }

    // Build wrapper with native textarea + accessible Send button
    const wrap = document.createElement('div');
    wrap.id = 'agy-input-wrap';
    wrap.style.cssText = 'display:flex;align-items:flex-end;gap:8px;width:100%;';

    const ta = document.createElement('textarea');
    ta.id = 'accessible-box';
    ta.dataset.agyV2 = '1';
    ta.setAttribute('aria-label', 'اكتب رسالتك');
    ta.setAttribute('dir', 'auto');
    ta.setAttribute('rows', '2');
    ta.setAttribute('autocomplete', 'off');
    ta.setAttribute('enterkeyhint', 'send');
    ta.className = 'w-full p-2 bg-transparent text-foreground border-none outline-none resize-none leading-6';
    ta.style.cssText = 'flex:1;min-height:48px;max-height:160px;overflow-y:auto;';
    ta.value = savedText;

    const btn = document.createElement('button');
    btn.id = 'agy-send-btn';
    btn.type = 'button';
    btn.setAttribute('aria-label', 'إرسال الرسالة');
    btn.textContent = 'إرسال';
    btn.style.cssText = 'min-width:56px;min-height:44px;padding:8px 14px;border-radius:10px;background:#2563eb;color:#fff;font-weight:600;font-size:14px;flex-shrink:0;cursor:pointer;border:none;';

    function sendMessage() {
      const text = ta.value;
      if (!text || !text.trim()) return;
      isSending = true;
      try {
        // Clear textarea immediately so user knows message is being sent
        ta.value = '';
        ce.focus({ preventScroll: true });
        document.execCommand('selectAll', false, null);
        document.execCommand('insertText', false, text);
        setTimeout(() => {
          try {
            // Try clicking native send button if React rendered one, else dispatch Enter
            const nativeSend = [...box.querySelectorAll('button')].find(b =>
              b.id !== 'agy-send-btn' && !b.disabled &&
              /send|submit/i.test((b.getAttribute('aria-label') || '') + ' ' + (b.getAttribute('data-testid') || ''))
            );
            if (nativeSend) {
              nativeSend.click();
            } else {
              ce.focus({ preventScroll: true });
              ce.dispatchEvent(new KeyboardEvent('keydown', {
                key: 'Enter', code: 'Enter', keyCode: 13, which: 13,
                bubbles: true, cancelable: true
              }));
            }
          } finally {
            setTimeout(() => {
              isSending = false;
              ta.focus({ preventScroll: true });
            }, 80);
          }
        }, 60);
      } catch (e) {
        isSending = false;
      }
    }

    btn.addEventListener('click', (e) => {
      e.preventDefault();
      sendMessage();
    });

    ta.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
        e.preventDefault();
        sendMessage();
      }
    });

    wrap.appendChild(ta);
    wrap.appendChild(btn);
    parent.insertBefore(wrap, ce);
    if (wasFocused) ta.focus({ preventScroll: true });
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

  ensurePwaManifest();
  scanAll();
  const obs = new MutationObserver(scheduleScan);
  obs.observe(document.body, { childList: true, subtree: true, characterData: true });
  window.__agyA11yObserver = obs;
  return 'ok';
})()
