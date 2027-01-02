/*
 * 沉浸浏览的页面侧监听（WebView，事件驱动）：页面顶部底色、网页自带加载进度条。只在变化时回报：
 * "c:<是否已滚动 0/1>:r,g,b"、"p:0~1"。页面没有变化、没有进度条时不执行任何定时任务。
 */
(function () {
  if (window.top !== window || window.__mafariImm) return;
  var bridge = window.MafariImm;
  var KNOWN = '.turbo-progress-bar,#nprogress .bar,#nprogress .spinner,.pace .pace-progress,.progress-pjax-loader,yt-page-navigation-progress';
  var on = false, progress = false, observer = null, barObserver = null;
  var color = '', lastColor = '', lastBar = 0, timer = 0, lastRun = 0, scrollT = 0, tick = 0;
  var hidden = new Map();   // 识别出的进度条根节点
  var patched = new Map();  // 实际改过 visibility 的元素 -> [原值, 优先级]

  function post(m) { try { if (bridge) bridge.postMessage(m); } catch (e) {} }
  function topColor() {
    try {
      var op = function (e) {
        var m = (getComputedStyle(e).backgroundColor || '').match(/rgba?\(([^)]+)\)/);
        if (!m) return '';
        var p = m[1].split(',');
        if (p.length >= 4 && parseFloat(p[3]) < 0.9) return '';
        return Math.round(parseFloat(p[0])) + ',' + Math.round(parseFloat(p[1])) + ',' + Math.round(parseFloat(p[2]));
      };
      var st = document.elementsFromPoint(innerWidth * 0.5, 8);
      for (var i = 0; i < st.length && i < 8; i++) {
        for (var e = st[i]; e && e.nodeType === 1; e = e.parentElement) { var c = op(e); if (c) return c; }
      }
      return (document.body && op(document.body)) || op(document.documentElement) || '';
    } catch (x) { return ''; }
  }
  function readColor() {
    timer = 0;
    if (!on || document.hidden) return;
    lastRun = Date.now();
    var c = topColor();
    if (!c) return;
    color = (scrollY > 0 ? '1:' : '0:') + c;
    if (color !== lastColor) { lastColor = color; post('c:' + color); }
  }
  // 两次取色至少隔 400ms，且放到浏览器空闲时执行
  function schedule() {
    if (!on || timer || document.hidden) return;
    timer = setTimeout(function () {
      if (window.requestIdleCallback) requestIdleCallback(readColor, { timeout: 1000 });
      else readColor();
    }, Math.max(100, 400 - (Date.now() - lastRun)));
  }

  // 只认贴顶、固定定位、1~6px 高、类名 / id 像进度条的元素，避免误藏顶栏分隔线
  function looksLike(e) {
    if (!/progress|loading|loader|nprogress|pace/i.test(e.id + ' ' + e.getAttribute('class'))) return false;
    var cs = getComputedStyle(e);
    if (cs.position !== 'fixed') return false;
    var r = e.getBoundingClientRect();
    return r.top <= 1 && r.height >= 1 && r.height <= 6;
  }
  function hide(e) {
    if (hidden.has(e)) return;
    hidden.set(e, true);
    barObserver.observe(e, { attributes: true, childList: true, subtree: true });
    update();
  }
  // 只检查新插入的节点，不反复扫整页
  function inspect(n) {
    if (n.nodeType !== 1) return;
    if (n.matches(KNOWN)) hide(n);
    n.querySelectorAll(KNOWN).forEach(hide);
    var p = n.parentElement;
    if (p === document.body || p === document.documentElement) {
      if (looksLike(n)) hide(n);
      else if (n.firstElementChild && looksLike(n.firstElementChild)) hide(n.firstElementChild);
    }
  }
  function conceal(e) {
    var v = e.style.getPropertyValue('visibility');
    if (v === 'hidden') return;
    // 只记第一次，避免把补丁值当原值
    if (!patched.has(e)) patched.set(e, [v, e.style.getPropertyPriority('visibility')]);
    e.style.setProperty('visibility', 'hidden', 'important');
  }
  // 原值为空时 setProperty 等于删除该属性
  function unpatch(s, e) {
    e.style.setProperty('visibility', s[0], s[1]);
    patched.delete(e);
  }
  function unpatchDetached() { patched.forEach(function (s, e) { if (!e.isConnected) unpatch(s, e); }); }
  function ratio(e) {
    var cs = getComputedStyle(e);
    if (cs.display === 'none' || parseFloat(cs.opacity) < 0.05 || e.hidden) return 0;
    var leaf = e;
    while (leaf.firstElementChild && leaf.firstElementChild.getBoundingClientRect().height > 0) leaf = leaf.firstElementChild;
    var r = leaf.getBoundingClientRect();
    if (!r.height || !r.width) return 0;
    var p = Math.min(1, Math.max(0, r.right / innerWidth));
    return p >= 0.999 ? 0 : p;
  }
  // 进度条可见期间每 100ms 读一次宽度（CSS 过渡不产生事件），结束后停止
  function update() {
    if (tick) return;
    tick = setTimeout(function () {
      tick = 0;
      var best = 0;
      unpatchDetached();
      hidden.forEach(function (_, e) {
        if (!e.isConnected) { hidden.delete(e); return; }
        conceal(e);
        e.querySelectorAll('*').forEach(conceal);
        if (!/spinner/.test(e.getAttribute('class'))) best = Math.max(best, ratio(e));
      });
      if (best !== lastBar) { lastBar = best; post('p:' + best); }
      if (best > 0 && progress && !document.hidden) update();
    }, 100);
  }
  function restoreBars() {
    progress = false;
    if (barObserver) barObserver.disconnect();
    clearTimeout(tick); tick = 0; lastBar = 0;
    patched.forEach(unpatch);
    hidden.clear();
  }

  function onScroll() { clearTimeout(scrollT); scrollT = setTimeout(schedule, 200); }
  function onVisible() { if (!document.hidden) { schedule(); if (progress) update(); } }
  var events = [[window, 'scroll', onScroll], [window, 'resize', schedule], [window, 'load', schedule],
    [document, 'DOMContentLoaded', schedule], [document, 'transitionend', schedule],
    [document, 'animationend', schedule], [document, 'visibilitychange', onVisible]];

  function off() {
    on = false;
    if (observer) observer.disconnect();
    events.forEach(function (e) { e[0].removeEventListener(e[1], e[2], true); });
    clearTimeout(timer); clearTimeout(scrollT); timer = 0;
    restoreBars();
  }
  // 重复调用安全；每次都会重新回报当前状态
  function start(wantProgress) {
    if (!wantProgress) restoreBars();
    lastColor = ''; lastBar = 0;
    if (!on) {
      on = true;
      observer = new MutationObserver(function (list) {
        schedule();
        if (!progress) return;
        list.forEach(function (m) { m.addedNodes.forEach(inspect); });
        if (patched.size) unpatchDetached();
      });
      observer.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class', 'hidden'] });
      events.forEach(function (e) { e[0].addEventListener(e[1], e[2], { capture: true, passive: true }); });
    }
    if (wantProgress) {
      if (!progress) {
        progress = true;
        barObserver = new MutationObserver(update);
        inspect(document.documentElement);
        [document.documentElement, document.body].forEach(function (root) {
          if (root) for (var i = 0; i < root.children.length; i++) inspect(root.children[i]);
        });
      }
      update();
    }
    schedule();
  }
  // state() 只给不支持消息桥的旧 WebView 轮询用
  window.__mafariImm = { start: start, off: off, state: function () { return lastBar + '|' + color; } };
})();
