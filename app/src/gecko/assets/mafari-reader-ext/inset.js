/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

/*
 * Gecko 的沉浸脚本调度：与 WebView 共用 mafari_safe_top.js / mafari_forced_top.js（见 safe-top.js / forced-top.js）。
 *   内容脚本 → 原生：{ t:"insetHello" }、{ t:"statusColor", c:"r,g,b" }
 *   原生 → 内容脚本：{ t:"inset", dp, forced }（dp = 0 撤销）
 */
(function () {
  'use strict';
  try {
    if (typeof browser === 'undefined' || browser.runtime.id !== 'reader@mafari.dev') return;
  } catch (e) { return; }

  var port = null, everConnected = false, tries = 0, dp = 0, timer = 0, lastY = -1, lastColor = '';

  function color() {
    return (function(){try{
function op(e){var bg=getComputedStyle(e).backgroundColor||'';var m=bg.match(/rgba?\(([^)]+)\)/);if(!m)return '';var p=m[1].split(',');
if(p.length>=4&&parseFloat(p[3])<0.9)return '';return Math.round(parseFloat(p[0]))+','+Math.round(parseFloat(p[1]))+','+Math.round(parseFloat(p[2]));}
var st=document.elementsFromPoint(window.innerWidth*0.5,8);
for(var i=0;i<st.length&&i<8;i++){var e=st[i];while(e&&e.nodeType===1){var c=op(e);if(c)return c;e=e.parentElement;}}
return op(document.body)||op(document.documentElement)||'';
}catch(x){return '';}})();
  }
  function report() {
    if (!port || dp <= 0 || document.hidden) return;
    var c = color();
    if (c && c !== lastColor) {
      lastColor = c;
      try { port.postMessage({ t: 'statusColor', c: c }); } catch (e) {}
    }
  }
  function apply(msg) {
    dp = msg.dp;
    if (dp > 0) (msg.forced ? window.__mafariTopForced : window.__mafariTopAdaptive)(dp);
    else if (window.__mafariSafeTop) window.__mafariSafeTop.off();
    lastColor = '';
    lastY = -1;
    if (timer) clearInterval(timer);
    timer = dp > 0 ? setInterval(function () {
      // 只有滚动过、或还没取到颜色时才重新取色
      if (scrollY === lastY && lastColor) return;
      lastY = scrollY;
      report();
    }, 400) : 0;
  }
  function connect() {
    try {
      port = browser.runtime.connectNative('mafariReader');
      port.onMessage.addListener(function (m) {
        everConnected = true;
        if (m && m.t === 'inset') apply(m);
      });
      port.onDisconnect.addListener(function () {
        port = null;
        if (!everConnected && tries < 6) setTimeout(connect, 300 * Math.pow(2, tries++));
      });
      port.postMessage({ t: 'insetHello' });
    } catch (e) { port = null; }
  }
  connect();
  window.addEventListener('pageshow', function (e) {
    if (!e.persisted) return;
    lastColor = '';
    if (!port) connect();
    else try { port.postMessage({ t: 'insetHello' }); } catch (x) {}
  });
})();
