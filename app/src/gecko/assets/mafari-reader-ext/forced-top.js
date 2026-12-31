window.__mafariTopForced = function (__MAFARI_DP__) {
/* 强制沉浸：WebView 固定铺到屏幕顶，页面顶栏保持原样；状态栏处是一条与网页顶边衔接、随网页一起滚走的填充条。__MAFARI_DP__ = 状态栏高度（dp） */
(function () {
  if (window.top !== window) return;
  var KEY = '__mafariSafeTop', dp = __MAFARI_DP__;
  if (window[KEY]) {
    if (window[KEY].mode === 'forced') { window[KEY].set(dp); return; }
    window[KEY].off();
  }
  var h = 0, strip = null, style = null, timer = 0, raf = 0, observer = null, tracked = new Map();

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
  // 留白默认露出的是页面底色：垫一条与正文顶部同色的色块（在内容之下、随页面滚动）
  function topFill() {
    var xs = [0.5, 0.02, 0.98];
    for (var k = 0; k < xs.length; k++) {
      var hits = document.elementsFromPoint(innerWidth * xs[k], h + 1);
      for (var e = hits[0]; e && e.nodeType === 1; e = e.parentElement) {
        var c = getComputedStyle(e).backgroundColor;
        if (e.offsetWidth < innerWidth * 0.8) continue;
        var cs = getComputedStyle(e), img = cs.backgroundImage;
        if (img && img !== 'none') {
          // 只有渐变没有底色：拿渐变的第一个颜色当底色（状态栏图标深浅按它判断）
          if (!solid(c)) c = (img.match(/rgba?\([^)]*\)/) || [c])[0];
          var size = cs.backgroundSize === 'auto' ? '100% ' + e.offsetHeight + 'px' : cs.backgroundSize;
          return 'background-color:' + c + ';background-image:' + img + ';background-size:' + size +
            ';background-position:' + cs.backgroundPosition + ';transform:scaleY(-1);';
        }
        if (solid(c)) return 'background-color:' + c + ';';
      }
    }
    return 'background-color:transparent;';
  }
  // 页面顶栏的 box-shadow 会向上晕进留白（色块 z-index:-1 盖不住），状态栏下沿出现一道暗边。
  // 留白里没有页面自己的元素时把色块抬到最上层盖掉阴影；有（固定顶栏 / 弹层等）就仍垫在内容之下。
  // box-shadow 不参与命中测试，所以只投了阴影的元素不会被算进来
  function lift() {
    if (!strip || !strip.isConnected) return;
    var visible = h - scrollY;
    if (visible < 1) return;
    var free = [0.02, 0.1, 0.5, 0.9, 0.98].every(function (x) {
      return [1, visible / 2, visible - 1].every(function (y) {
        return document.elementsFromPoint(innerWidth * x, y).every(function (e) {
          return e === strip || e === document.body || e === document.documentElement;
        });
      });
    });
    var z = free ? '2147483646' : '-1';
    if (strip.style.zIndex !== z) strip.style.zIndex = z;
  }
  function paint() {
    if (scrollY >= 1) return;
    if (!strip) strip = document.createElement('mafari-safe-top');
    if (!strip.isConnected) document.documentElement.appendChild(strip);
    var css = 'display:block;position:absolute;top:0;left:0;right:0;margin:0;z-index:-1;height:' + h +
      'px;' + topFill();
    if (strip.getAttribute('data-css') !== css) {
      strip.setAttribute('data-css', css);
      strip.style.cssText = css;
    }
    lift();
  }
  function unpaint() { if (strip) strip.remove(); }
  function handle(el) {
    if (tracked.has(el)) return;
    var cs = getComputedStyle(el), pos = cs.position;
    if ((pos !== 'fixed' && pos !== 'sticky' && pos !== 'absolute') || cs.top !== '0px') return;
    if (el.offsetWidth < innerWidth * 0.8 || !el.offsetHeight) return;
    if (pos === 'sticky') {
      var s = { pos: pos, saved: save(el, ['top', 'box-shadow']), color: background(el), stuck: false };
      set(el, 'top', h + 'px');
      tracked.set(el, s);
      return;
    }
    if (el.offsetHeight > innerHeight * 0.4) return;
    if (pos === 'absolute' && !(el.offsetParent === document.body &&
        getComputedStyle(document.body).position === 'static' &&
        el.getBoundingClientRect().top + scrollY < 1)) return;
    var rec = { pos: pos, saved: save(el, ['padding-top', 'height', 'box-sizing']) };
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
  function stickies() {
    raf = 0;
    lift();
    tracked.forEach(function (rec, el) {
      if (rec.pos !== 'sticky') return;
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
      style.textContent = h ? 'html{padding-top:' + h + 'px!important;box-sizing:border-box!important;' +
        'scroll-padding-top:' + h + 'px!important}' : '';
      (document.head || document.documentElement).appendChild(style);
    }
    if (!h) unpaint();
    if (!h || !document.body) return;
    tracked.forEach(function (rec, el) {
      if (!el.isConnected) tracked.delete(el);
      else if (getComputedStyle(el).position !== rec.pos) { restore(el, rec.saved); tracked.delete(el); }
      else if (rec.applied && el.style.paddingTop !== rec.applied) tracked.delete(el);
    });
    [0.1, 0.5, 0.9].forEach(function (x) {
      [1, h + 1].forEach(function (y) {
        var hits = document.elementsFromPoint(innerWidth * x, y);
        for (var i = 0; i < hits.length && i < 8; i++) {
          for (var e = hits[i]; e && e !== document.body && e !== document.documentElement; e = e.parentElement) handle(e);
        }
      });
    });
    stickies();
    paint();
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
    mode: 'forced',
    set: function (v) { dp = v; schedule(); },
    off: function () {
      clearTimeout(timer);
      if (observer) observer.disconnect();
      removeEventListener('scroll', onScroll, { capture: true });
      removeEventListener('resize', schedule);
      removeEventListener('load', schedule);
      document.removeEventListener('DOMContentLoaded', start);
      clear();
      unpaint();
      if (style) style.remove();
      delete window[KEY];
    }
  } });
  start();
})();
};
