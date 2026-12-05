package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.core.BrowserJsCodec;

/**
 * Self-contained DOM/ARIA inspection and interaction scripts executed inside
 * the built-in Android WebView browser.
 */
public final class BrowserScripts {

    private BrowserScripts() {}

    public static String buildSnapshotJs(int maxElements, int maxTextChars) {
        return "(function(){"
                + "var sel='a[href],button,input,textarea,select,[role=button],[role=link],[role=textbox],[role=searchbox],[role=checkbox],[role=radio],[role=tab],[onclick]';"
                + "var nodes=document.querySelectorAll(sel),els=[],idx=0;"
                + "for(var i=0;i<nodes.length&&els.length<" + maxElements + ";i++){"
                + "var el=nodes[i],r=el.getBoundingClientRect();"
                + "if(r.width<=0&&r.height<=0)continue;"
                + "var st=window.getComputedStyle(el);"
                + "if(st.visibility==='hidden'||st.display==='none')continue;"
                + "var ref='e'+(++idx);el.setAttribute('data-agy-ref',ref);"
                + "var nm=(el.getAttribute('aria-label')||el.innerText||el.placeholder||el.value||el.title||el.name||'').replace(/\\s+/g,' ').trim().slice(0,120);"
                + "els.push({ref:ref,tag:el.tagName.toLowerCase(),role:el.getAttribute('role')||'',type:el.type||'',name:nm,href:el.href?String(el.href).slice(0,200):'',value:el.value!==undefined?String(el.value).slice(0,120):'',disabled:!!el.disabled,checked:!!el.checked});"
                + "}"
                + "var txt=(document.body&&document.body.innerText?document.body.innerText:'').replace(/\\n{3,}/g,'\\n\\n').trim().slice(0," + maxTextChars + ");"
                + "return JSON.stringify({ok:true,url:location.href,title:document.title||'',element_count:els.length,elements:els,text:txt});"
                + "})();";
    }

    public static String buildClickJs(String target) {
        String esc = BrowserJsCodec.escapeJsString(target);
        return "(function(){"
                + "var t='" + esc + "';"
                + "var el=document.querySelector('[data-agy-ref=\"'+t+'\"]')||document.querySelector(t);"
                + "if(!el)return JSON.stringify({ok:false,error:'Element not found: '+t});"
                + "el.scrollIntoView({block:'center',inline:'center'});"
                + "try{el.focus();}catch(e){}"
                + "el.click();"
                + "return JSON.stringify({ok:true,target:t,tag:el.tagName.toLowerCase(),text:(el.innerText||el.value||el.getAttribute('aria-label')||'').trim().slice(0,120)});"
                + "})();";
    }

    public static String buildFillJs(String target, String value, boolean submit) {
        String escT = BrowserJsCodec.escapeJsString(target);
        String escV = BrowserJsCodec.escapeJsString(value);
        return "(function(){"
                + "var t='" + escT + "',v='" + escV + "';"
                + "var el=document.querySelector('[data-agy-ref=\"'+t+'\"]')||document.querySelector(t);"
                + "if(!el)return JSON.stringify({ok:false,error:'Element not found: '+t});"
                + "el.scrollIntoView({block:'center'});el.focus();"
                + "var proto=el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;"
                + "var setter=Object.getOwnPropertyDescriptor(proto,'value');"
                + "if(setter&&setter.set)setter.set.call(el,v);else el.value=v;"
                + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                + "el.dispatchEvent(new Event('change',{bubbles:true}));"
                + (submit ? "if(el.form){if(el.form.requestSubmit)el.form.requestSubmit();else el.form.submit();}else{el.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,bubbles:true}));}" : "")
                + "return JSON.stringify({ok:true,target:t,tag:el.tagName.toLowerCase(),submitted:" + submit + "});"
                + "})();";
    }

    public static String buildScrollJs(String direction, int amount) {
        String escD = BrowserJsCodec.escapeJsString(direction);
        return "(function(){"
                + "var d='" + escD + "',a=" + amount + ";"
                + "if(d==='top')window.scrollTo(0,0);"
                + "else if(d==='bottom')window.scrollTo(0,document.body.scrollHeight);"
                + "else if(d==='up')window.scrollBy(0,-a);"
                + "else window.scrollBy(0,a);"
                + "return JSON.stringify({ok:true,scrollY:Math.round(window.scrollY),scrollHeight:document.body.scrollHeight,innerHeight:window.innerHeight});"
                + "})();";
    }
}
