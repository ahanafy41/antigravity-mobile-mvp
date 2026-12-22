package com.ahmed.agyhub.mobile.browser;

import com.ahmed.agyhub.mobile.core.BrowserJsCodec;

/** Additional DOM interaction and wait-condition JS builders for modern web apps. */
public final class BrowserExtraScripts {

    private BrowserExtraScripts() {}

    public static String buildSelectJs(String target, String valueOrLabel) {
        String escT = BrowserJsCodec.escapeJsString(target);
        String escV = BrowserJsCodec.escapeJsString(valueOrLabel);
        return "(function(){" + BrowserDomScripts.FIND_ELEMENT_JS + "var t='" + escT + "',v='" + escV + "',el=_agyFind(t);"
                + "if(!el||el.tagName!=='SELECT')return JSON.stringify({ok:false,error:'Select element not found: '+t});"
                + "var matched=false;for(var i=0;i<el.options.length;i++){var o=el.options[i];"
                + "if(o.value===v||(o.text||'').trim()===v){el.selectedIndex=i;matched=true;break;}}"
                + "if(!matched)return JSON.stringify({ok:false,error:'Option not found: '+v});"
                + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                + "el.dispatchEvent(new Event('change',{bubbles:true}));"
                + "return JSON.stringify({ok:true,target:t,value:el.value});})();";
    }

    public static String buildPressKeyJs(String target, String key) {
        String escT = BrowserJsCodec.escapeJsString(target != null ? target : "");
        String escK = BrowserJsCodec.escapeJsString(key);
        return "(function(){" + BrowserDomScripts.FIND_ELEMENT_JS + "var t='" + escT + "',k='" + escK + "';"
                + "var el=t?_agyFind(t):(document.activeElement||document.body);"
                + "if(!el)return JSON.stringify({ok:false,error:'Target element not found: '+t});"
                + "try{el.focus();}catch(e){}"
                + "var code=k==='Enter'?13:k==='Escape'?27:k==='Tab'?9:k==='ArrowDown'?40:k==='ArrowUp'?38:0;"
                + "var o={key:k,code:k,keyCode:code,which:code,bubbles:true,cancelable:true};"
                + "el.dispatchEvent(new KeyboardEvent('keydown',o));"
                + "el.dispatchEvent(new KeyboardEvent('keypress',o));"
                + "el.dispatchEvent(new KeyboardEvent('keyup',o));"
                + "return JSON.stringify({ok:true,key:k,tag:el.tagName.toLowerCase()});})();";
    }

    public static String buildHoverJs(String target) {
        String escT = BrowserJsCodec.escapeJsString(target);
        return "(function(){" + BrowserDomScripts.FIND_ELEMENT_JS + "var t='" + escT + "',el=_agyFind(t);"
                + "if(!el)return JSON.stringify({ok:false,error:'Element not found: '+t});"
                + "el.scrollIntoView({block:'center',inline:'center'});"
                + "var o={bubbles:true,cancelable:true,view:window};"
                + "try{el.dispatchEvent(new PointerEvent('pointerover',o));}catch(e){}"
                + "el.dispatchEvent(new MouseEvent('mouseover',o));"
                + "el.dispatchEvent(new MouseEvent('mouseenter',o));"
                + "return JSON.stringify({ok:true,target:t,tag:el.tagName.toLowerCase()});})();";
    }

    public static String buildWaitCheckJs(String selector, String text, String urlContains) {
        String escS = BrowserJsCodec.escapeJsString(selector != null ? selector : "");
        String escX = BrowserJsCodec.escapeJsString(text != null ? text : "");
        String escU = BrowserJsCodec.escapeJsString(urlContains != null ? urlContains : "");
        return "(function(){" + BrowserDomScripts.FIND_ELEMENT_JS
                + "var s='" + escS + "',x='" + escX + "',u='" + escU + "';"
                + "if(u&&location.href.indexOf(u)===-1)return JSON.stringify({ok:true,matched:false});"
                + "if(s&&!_agyFind(s))return JSON.stringify({ok:true,matched:false});"
                + "if(x&&((document.body&&document.body.innerText)||'').indexOf(x)===-1)return JSON.stringify({ok:true,matched:false});"
                + "return JSON.stringify({ok:true,matched:true,url:location.href});})();";
    }
}
