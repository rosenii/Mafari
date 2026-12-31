window.__mafariTopAdaptive = function (__MAFARI_DP__) {
/* 网页自适应沉浸：网页铺满到屏幕顶，由网页自己给状态栏让位。__MAFARI_DP__ = 状态栏高度（dp） */
(function () {
  if (window.top !== window) return;
  var KEY = '__mafariSafeTop', dp = __MAFARI_DP__;
  if (window[KEY]) {
    if (window[KEY].mode === 'adaptive') { window[KEY].set(dp); return; }
    window[KEY].off();
  }
  var h = 0, style = null, timer = 0, raf = 0, observer = null, tracked = new Map();

  function envTop() {
    var d = document.createElement('div');
    d.style.cssText = 'position:fixed;visibility:hidden;padding-top:env(safe-area-inset-top,0px)';
    document.documentElement.appendChild(d);
    var v = parseFloat(getComputedStyle(d).paddingTop) || 0;
    d.remove();
    return v;
  }
  // 页面声明了 viewport-fit=cover 且 env() 确实有值，才认为它自己处理了状态栏
  function height() {
    var m = document.querySelector('meta[name="viewport"]');
    if (m && /viewport-fit\s*=\s*cover/i.test(m.content) && envTop() > 0) return 0;
    var sw = screen.width || innerWidth;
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
    tracked.forEach(function (rec) { if (rec.pos !== 'sticky' || rec.flow) taken = true; });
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
  function scan() {
    timer = 0;
    if (!document.documentElement) return;
    var next = height();
    if (next !== h || !style || !style.isConnected) {
      clear();
      h = next;
      if (!style) style = document.createElement('style');
    }
    pad();
    if (!h || !document.body) return;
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
  }
  function schedule() { if (!timer) timer = setTimeout(scan, 200); }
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
  document.addEventListener('DOMContentLoaded', start);
  Object.defineProperty(window, KEY, { configurable: true, value: {
    mode: 'adaptive',
    set: function (v) { dp = v; schedule(); },
    off: function () {
      clearTimeout(timer);
      if (observer) observer.disconnect();
      removeEventListener('scroll', onScroll, { capture: true });
      removeEventListener('resize', schedule);
      removeEventListener('load', schedule);
      document.removeEventListener('DOMContentLoaded', start);
      clear();
      if (style) style.remove();
      delete window[KEY];
    }
  } });
  start();
})();
};
