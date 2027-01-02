/* Gecko 版「网页自适应」。apply() 与 main/assets/mafari_safe_top.js 同步，改一处要改两处。 */
(function () {
  if (window.top !== window) return;
  var tries = 0, connected = false;
function apply(dp) {
  if (window.top !== window) return;
  var KEY = '__mafariSafeTop';
  if (window[KEY]) {
    if (window[KEY].mode === 'adaptive') { window[KEY].set(dp); return; }
    window[KEY].off();
  }
  var realW = 0;
  var h = 0, style = null, timer = 0, raf = 0, observer = null, tracked = new Map();
  var lastScan = 0, dead = false, probe = null;
  var force = false;

  function envTop() {
    // 探针常驻：每次插入再删除会唤醒自己的 MutationObserver，静止页面也不停重扫
    if (!probe) {
      probe = document.createElement('div');
      probe.style.cssText = 'position:fixed;visibility:hidden;pointer-events:none;padding-top:env(safe-area-inset-top,0px)';
    }
    if (!probe.isConnected) document.documentElement.appendChild(probe);
    return parseFloat(getComputedStyle(probe).paddingTop) || 0;
  }
  // 页面声明了 viewport-fit=cover 且 env() 确实有值，才认为它自己处理了状态栏
  function height() {
    var m = document.querySelector('meta[name="viewport"]');
    if (!force && m && /viewport-fit\s*=\s*cover/i.test(m.content) && envTop() > 0) return 0;
    // 桌面模式会把 screen.width 伪装成 1280，优先用原生传入的窗口真实宽度（dp）
    var sw = realW || screen.width || innerWidth;
    return Math.round(dp * (innerWidth > sw + 1 ? innerWidth / sw : 1) * 100) / 100;
  }
  function save(el, props) {
    return props.map(function (p) { return [p, el.style.getPropertyValue(p), el.style.getPropertyPriority(p)]; });
  }
  function restore(el, saved) {
    saved.forEach(function (s) {
      if (s[1]) el.style.setProperty(s[0], s[1], s[2]); else el.style.removeProperty(s[0]);
    });
  }
  function set(el, p, v) { el.style.setProperty(p, v, 'important'); }
  function solid(c) { return c && c !== 'transparent' && !/rgba\([^)]*,\s*0(\.\d+)?\)$/.test(c); }
  function background(el) {
    var list = [el, el.firstElementChild, document.body, document.documentElement];
    for (var i = 0; i < list.length; i++) {
      if (!list[i]) continue;
      var c = getComputedStyle(list[i]).backgroundColor;
      if (solid(c)) return c;
    }
    return 'rgb(255,255,255)';
  }
  // 让元素自己长高一个状态栏：它的背景 / 渐变由网页画进状态栏
  function extend(el, cs, flow) {
    var rec = { pos: cs.position, flow: flow, saved: save(el, ['padding-top', 'height', 'box-sizing']) };
    var h0 = el.offsetHeight, pad = parseFloat(cs.paddingTop) || 0, tr = save(el, ['transition']);
    set(el, 'transition', 'none');
    set(el, 'padding-top', (pad + h) + 'px');
    // 写死高度的顶栏：只加内边距不会变高，连高度一起加
    if (el.offsetHeight < h0 + h - 1) { set(el, 'box-sizing', 'border-box'); set(el, 'height', (h0 + h) + 'px'); }
    void el.offsetHeight;
    restore(el, tr);
    rec.applied = el.style.paddingTop;
    tracked.set(el, rec);
  }
  function docTop(el) { return el.getBoundingClientRect().top + scrollY; }
  // html 上的留白：已经有普通流元素自己延伸进状态栏时撤掉
  function pad() {
    var flowed = false;
    tracked.forEach(function (rec) { if (rec.flow) flowed = true; });
    var css = h ? (flowed ? '' : 'html{padding-top:' + h + 'px!important;box-sizing:border-box!important}') +
      'html{scroll-padding-top:' + h + 'px!important}' : '';
    if (style.textContent !== css) style.textContent = css;
    if (!style.isConnected) (document.head || document.documentElement).appendChild(style);
  }
  // 普通流里排在页面最开头、整宽且自带背景的元素（如不固定的网页顶栏），取最内层的一个
  function flowTop() {
    if (scrollY >= 1) return;
    var taken = false;
    tracked.forEach(function (rec) { if (!rec.thin && (rec.pos !== 'sticky' || rec.flow)) taken = true; });
    if (taken) return;
    var xs = [0.5, 0.02, 0.98];
    for (var k = 0; k < xs.length; k++) {
      var e = document.elementsFromPoint(innerWidth * xs[k], h + 1)[0];
      for (; e && e !== document.body && e !== document.documentElement; e = e.parentElement) {
        var cs = getComputedStyle(e);
        if (cs.position !== 'static' && cs.position !== 'relative') continue;
        if (cs.display === 'inline' || e.offsetWidth < innerWidth - 1 || e.offsetHeight < 24) continue;
        if (!solid(cs.backgroundColor) && cs.backgroundImage === 'none') continue;
        if (Math.abs(docTop(e) - h) > 0.5) continue;
        extend(e, cs, true);
        pad();
        // 外层容器有上边距等原因没能顶到最上面：撤销，退回整页留白
        if (docTop(e) > 0.5) { restore(e, tracked.get(e).saved); tracked.delete(e); pad(); continue; }
        return;
      }
    }
  }
  function handle(el) {
    if (tracked.has(el)) return;
    var cs = getComputedStyle(el), pos = cs.position;
    if ((pos !== 'fixed' && pos !== 'sticky' && pos !== 'absolute') || cs.top !== '0px') return;
    // 贴顶的细条（加载进度条等）不是顶栏：拉高会变成大色块，固定定位的只下移到状态栏下方
    if (el.offsetHeight > 0 && el.offsetHeight < 12) {
      if (pos === 'fixed') {
        tracked.set(el, { pos: pos, thin: true, saved: save(el, ['top']) });
        set(el, 'top', h + 'px');
      }
      return;
    }
    if (el.offsetWidth < innerWidth * 0.8 || !el.offsetHeight) return;
    if (pos === 'sticky') {
      if (scrollY < 1 && Math.abs(docTop(el) - h) <= 0.5 && el.offsetHeight <= innerHeight * 0.4) {
        extend(el, cs, true);
        tracked.get(el).pos = pos;
        return;
      }
      var s = { pos: pos, saved: save(el, ['top', 'box-shadow']), color: background(el), stuck: false };
      set(el, 'top', h + 'px');
      tracked.set(el, s);
      return;
    }
    if (el.offsetHeight > innerHeight * 0.4) return;
    if (pos === 'absolute' && !(el.offsetParent === document.body &&
        getComputedStyle(document.body).position === 'static' &&
        el.getBoundingClientRect().top + scrollY < 1)) return;
    extend(el, cs, false);
  }
  function stickies() {
    raf = 0;
    tracked.forEach(function (rec, el) {
      if (rec.pos !== 'sticky' || rec.flow) return;
      var stuck = scrollY > 0 && el.getBoundingClientRect().top <= h + 0.5;
      if (stuck === rec.stuck) return;
      rec.stuck = stuck;
      if (stuck) set(el, 'box-shadow', '0 -' + h + 'px 0 0 ' + rec.color);
      else restore(el, [rec.saved[1]]);
    });
  }
  function clear() {
    tracked.forEach(function (rec, el) { restore(el, rec.saved); });
    tracked.clear();
  }
  // 让位之后状态栏区域里仍压着的文字 / 图标 / 输入框（按整页顶部时判断）
  function covering(limit) {
    var xs = [0.08, 0.2, 0.35, 0.5, 0.65, 0.8, 0.92];
    for (var i = 0; i < xs.length; i++) {
      for (var j = 1; j <= 3; j++) {
        var x = innerWidth * xs[i], y = limit * j / 4, e = document.elementFromPoint(x, y);
        if (!e || e === document.body || e === document.documentElement) continue;
        if (/^(img|svg|path|use|input|select|textarea)$/i.test(e.tagName)) {
          if (e.getBoundingClientRect().height <= limit * 3) return e;
          continue;
        }
        for (var n = e.firstChild; n; n = n.nextSibling) {
          if (n.nodeType !== 3 || !n.textContent.trim()) continue;
          var r = document.createRange();
          r.selectNodeContents(n);
          var b = r.getBoundingClientRect();
          if (x >= b.left && x <= b.right && y >= b.top && y <= b.bottom) return e;
        }
      }
    }
    return null;
  }
  // 兜底：页面声称自己处理了状态栏却没有处理，或内容放在定位容器里（html 留白推不动）
  function rescue() {
    if (scrollY >= 1) return;
    var limit = h || (force ? 0 : dp);
    var hit = limit && covering(limit);
    if (!hit) return;
    if (!h) { force = true; schedule(); return; }
    var root = null;
    for (var e = hit; e && e !== document.body && e !== document.documentElement; e = e.parentElement) {
      var p = getComputedStyle(e).position;
      if (p === 'fixed' || p === 'absolute') root = e;
    }
    if (!root || tracked.has(root)) return;
    var cs = getComputedStyle(root), tall = root.offsetHeight > innerHeight * 0.4;
    var rec = { pos: cs.position, thin: true, saved: save(root, ['top', 'height', 'box-sizing']) };
    var height = root.offsetHeight;
    set(root, 'top', ((parseFloat(cs.top) || 0) + h) + 'px');
    // 整屏容器：下移后同步减高，底部不被推出屏幕
    if (tall) { set(root, 'box-sizing', 'border-box'); set(root, 'height', (height - h) + 'px'); }
    tracked.set(root, rec);
  }
  function scan() {
    timer = 0;
    if (dead || !document.documentElement) return;
    lastScan = Date.now();
    var next = height();
    if (next !== h || !style || !style.isConnected) {
      clear();
      h = next;
      if (!style) style = document.createElement('style');
    }
    pad();
    if (!document.body) return;
    if (!h) { rescue(); return; }
    tracked.forEach(function (rec, el) {
      if (!el.isConnected) tracked.delete(el);
      else if (getComputedStyle(el).position !== rec.pos) { restore(el, rec.saved); tracked.delete(el); }
      else if (rec.applied && el.style.paddingTop !== rec.applied) tracked.delete(el);
      // 上面又插进了别的内容：它不再是页面开头
      else if (rec.flow && scrollY < 1 && docTop(el) > 0.5) { restore(el, rec.saved); tracked.delete(el); }
    });
    [0.1, 0.5, 0.9].forEach(function (x) {
      [1, h + 1].forEach(function (y) {
        var hits = document.elementsFromPoint(innerWidth * x, y);
        for (var i = 0; i < hits.length && i < 8; i++) {
          for (var e = hits[i]; e && e !== document.body && e !== document.documentElement; e = e.parentElement) handle(e);
        }
      });
    });
    flowTop();
    pad();
    stickies();
    rescue();
  }
  // 两次重扫至少隔 400ms，空闲时执行；页面在后台时不跑
  function schedule() {
    if (timer || document.hidden) return;
    timer = setTimeout(function () {
      if (window.requestIdleCallback) requestIdleCallback(scan, { timeout: 1000 });
      else scan();
    }, Math.max(200, 400 - (Date.now() - lastScan)));
  }
  function onScroll() { if (!raf) raf = requestAnimationFrame(stickies); schedule(); }
  function start() {
    if (!document.documentElement) return;
    if (!observer) {
      observer = new MutationObserver(schedule);
      observer.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'style'] });
    }
    scan();
  }
  addEventListener('scroll', onScroll, { passive: true, capture: true });
  addEventListener('resize', schedule);
  addEventListener('load', schedule);
  document.addEventListener('visibilitychange', schedule);
  document.addEventListener('DOMContentLoaded', start);
  Object.defineProperty(window, KEY, { configurable: true, value: {
    mode: 'adaptive',
    set: function (v, w) { dp = v; if (w) realW = w; schedule(); },
    off: function () {
      dead = true;
      document.removeEventListener('visibilitychange', schedule);
      clearTimeout(timer);
      if (observer) observer.disconnect();
      removeEventListener('scroll', onScroll, { capture: true });
      removeEventListener('resize', schedule);
      removeEventListener('load', schedule);
      document.removeEventListener('DOMContentLoaded', start);
      clear();
      if (style) style.remove();
      if (probe) probe.remove();
      delete window[KEY];
    }
  } });
  start();
}
  // 页面顶部底色（与原生的 STATUS_COLOR_JS 同一段）：变化时回传，原生据此切换状态栏图标深浅
  function topColor() {
    return (function(){try{
    function op(e){var bg=getComputedStyle(e).backgroundColor||'';var m=bg.match(/rgba?\(([^)]+)\)/);if(!m)return '';var p=m[1].split(',');
    if(p.length>=4&&parseFloat(p[3])<0.9)return '';return Math.round(parseFloat(p[0]))+','+Math.round(parseFloat(p[1]))+','+Math.round(parseFloat(p[2]));}
    var st=document.elementsFromPoint(window.innerWidth*0.5,8);
    for(var i=0;i<st.length&&i<8;i++){var e=st[i];while(e&&e.nodeType===1){var c=op(e);if(c)return c;e=e.parentElement;}}
    return op(document.body)||op(document.documentElement)||'';
    }catch(x){return '';}})();
  }
  var port = null, lastColor = '', watch = false;
  // 事件驱动取色：两次至少隔 400ms；不需要时不挂监听
  var colorTimer = 0, colorRun = 0, scrollT = 0, colorObserver = null;
  function wanted() { return !!(port && (watch || window.__mafariSafeTop)); }
  function readColor() {
    colorTimer = 0;
    if (!wanted() || document.hidden) return;
    colorRun = Date.now();
    var c = topColor();
    if (!c || c === lastColor) return;
    try { port.postMessage({ c: c }); lastColor = c; } catch (e) {}
  }
  function colorSoon() {
    if (colorTimer || !wanted() || document.hidden) return;
    colorTimer = setTimeout(function () {
      if (window.requestIdleCallback) requestIdleCallback(readColor, { timeout: 1000 });
      else readColor();
    }, Math.max(100, 400 - (Date.now() - colorRun)));
  }
  function onScroll() { clearTimeout(scrollT); scrollT = setTimeout(colorSoon, 200); }
  var events = [[window, 'scroll', onScroll], [window, 'resize', colorSoon], [window, 'load', colorSoon],
    [document, 'DOMContentLoaded', colorSoon], [document, 'transitionend', colorSoon],
    [document, 'animationend', colorSoon], [document, 'visibilitychange', colorSoon]];
  function syncColorWatch() {
    if (wanted() === !!colorObserver) { colorSoon(); return; }
    if (colorObserver) {
      colorObserver.disconnect();
      colorObserver = null;
      events.forEach(function (e) { e[0].removeEventListener(e[1], e[2], true); });
      return;
    }
    colorObserver = new MutationObserver(colorSoon);
    colorObserver.observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class', 'hidden'] });
    events.forEach(function (e) { e[0].addEventListener(e[1], e[2], { capture: true, passive: true }); });
    colorSoon();
  }

  function connect() {
    port = browser.runtime.connectNative('mafariSafeTop');
    port.onMessage.addListener(function (m) {
      connected = true;
      lastColor = '';
      watch = !!m.watch;
      if (m.dp > 0) apply(m.dp);
      else if (window.__mafariSafeTop) window.__mafariSafeTop.off();
      syncColorWatch();
    });
    port.onDisconnect.addListener(function () {
      if (!connected && tries < 6) setTimeout(connect, 300 * Math.pow(2, tries++));
    });
  }
  connect();
})();
