package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.core.BrowserJsCodec;

/** Modern DOM scripts supporting open shadowRoot, same-origin iframes, Radix/React clicks, and contenteditable. */
public final class BrowserDomScripts {

    private static final String SNAP_SEL = "a[href],button,input,textarea,select,[contenteditable=\"true\"],"
            + "[role=button],[role=link],[role=textbox],[role=searchbox],[role=checkbox],[role=radio],"
            + "[role=tab],[role=menuitem],[role=option],[role=switch],[onclick]";

    static final String FIND_ELEMENT_JS = "function _agyFind(t){var q='[data-agy-ref=\"'+t+'\"]';"
            + "function w(r){if(!r)return null;var el=null;"
            + "try{el=r.querySelector(q)||r.querySelector(t);}catch(e){}if(el)return el;"
            + "var all=r.querySelectorAll('*');for(var i=0;i<all.length;i++){var n=all[i];"
            + "if(n.shadowRoot){el=w(n.shadowRoot);if(el)return el;}"
            + "if(n.tagName==='IFRAME'){try{el=w(n.contentDocument);}catch(e){}if(el)return el;}"
            + "}return null;}return w(document);}";

    private BrowserDomScripts() {}

    public static String buildSnapshotJs(int maxElements, int maxTextChars) {
        return "(function(){var sel='" + SNAP_SEL.replace("'", "\\'") + "',els=[],idx=0,max=" + maxElements + ";"
                + "function collect(r){if(!r||els.length>=max)return;var nodes=[];"
                + "try{nodes=r.querySelectorAll(sel);}catch(e){}"
                + "for(var i=0;i<nodes.length&&els.length<max;i++){var el=nodes[i],rc=el.getBoundingClientRect();"
                + "if(rc.width<=0&&rc.height<=0)continue;var st=window.getComputedStyle(el);"
                + "if(st.visibility==='hidden'||st.display==='none')continue;"
                + "var ref='e'+(++idx);el.setAttribute('data-agy-ref',ref);"
                + "var nm=(el.getAttribute('aria-label')||el.innerText||el.placeholder||el.value||el.title||el.name||'').replace(/\\s+/g,' ').trim().slice(0,120);"
                + "els.push({ref:ref,tag:el.tagName.toLowerCase(),role:el.getAttribute('role')||'',type:el.type||'',"
                + "name:nm,href:el.href?String(el.href).slice(0,200):'',value:el.value!==undefined?String(el.value).slice(0,120):'',"
                + "disabled:!!el.disabled,checked:!!el.checked});}"
                + "var all=r.querySelectorAll('*');for(var j=0;j<all.length&&els.length<max;j++){"
                + "if(all[j].shadowRoot)collect(all[j].shadowRoot);"
                + "if(all[j].tagName==='IFRAME'){try{collect(all[j].contentDocument);}catch(e){}}}}"
                + "collect(document);"
                + "var txt=(document.body&&document.body.innerText?document.body.innerText:'').replace(/\\n{3,}/g,'\\n\\n').trim().slice(0," + maxTextChars + ");"
                + "return JSON.stringify({ok:true,url:location.href,title:document.title||'',element_count:els.length,elements:els,text:txt});})();";
    }

    public static String buildClickJs(String target) {
        String esc = BrowserJsCodec.escapeJsString(target);
        return "(function(){" + FIND_ELEMENT_JS + "var t='" + esc + "',el=_agyFind(t);"
                + "if(!el)return JSON.stringify({ok:false,error:'Element not found: '+t});"
                + "el.scrollIntoView({block:'center',inline:'center'});try{el.focus();}catch(e){}"
                + "var opts={bubbles:true,cancelable:true,view:window};"
                + "try{el.dispatchEvent(new PointerEvent('pointerdown',opts));}catch(e){}"
                + "el.dispatchEvent(new MouseEvent('mousedown',opts));"
                + "el.dispatchEvent(new MouseEvent('mouseup',opts));"
                + "el.click();"
                + "return JSON.stringify({ok:true,target:t,tag:el.tagName.toLowerCase(),"
                + "text:(el.innerText||el.value||el.getAttribute('aria-label')||'').trim().slice(0,120)});})();";
    }

    public static String buildFillJs(String target, String value, boolean submit) {
        String escT = BrowserJsCodec.escapeJsString(target);
        String escV = BrowserJsCodec.escapeJsString(value);
        String submitJs = submit
                ? "if(el.form){if(el.form.requestSubmit)el.form.requestSubmit();else el.form.submit();}"
                  + "else{el.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,bubbles:true}));}"
                : "";
        return "(function(){" + FIND_ELEMENT_JS + "var t='" + escT + "',v='" + escV + "',el=_agyFind(t);"
                + "if(!el)return JSON.stringify({ok:false,error:'Element not found: '+t});"
                + "el.scrollIntoView({block:'center'});el.focus();"
                + "if(el.isContentEditable){el.innerText=v;}"
                + "else{var proto=el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;"
                + "var setter=Object.getOwnPropertyDescriptor(proto,'value');"
                + "if(setter&&setter.set)setter.set.call(el,v);else el.value=v;}"
                + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                + "el.dispatchEvent(new Event('change',{bubbles:true}));" + submitJs
                + "return JSON.stringify({ok:true,target:t,tag:el.tagName.toLowerCase(),submitted:" + submit + "});})();";
    }
}
