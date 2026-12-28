/*
 * Mafari「标记为广告」取元素逻辑（由 TabElementInspector 拼进页面脚本，只声明函数，不留全局变量）。
 *
 * __mafariPick(el) → { target, selectors }
 *   1. 从触摸到的元素向上找到整个「广告位」，而不只是里面那张会轮换的图片；
 *   2. 生成刷新后仍然命中的选择器：避开随机 id / 类名，优先广告位属性和稳定类名。
 */
function __mafariPick(el) {
  var doc = document, body = doc.body, html = doc.documentElement;
  var vw = innerWidth, vh = innerHeight;
  var AD = /(^|[\s_-])(ad|ads|adv|advert|advertisement|adsbox|adslot|adunit|adbox|banner|popup|popunder|float|floating|sponsor|sponsored|promo|gg|guanggao|dsp|couplet)\d*([\s_-]|$)/i;
  var AD_ATTRS = ['data-ad-slot', 'data-ad-unit', 'data-adunit', 'data-ad-id', 'data-ad', 'data-ad-client'];
  var STATE = /^(active|show|shown|visible|hidden|open|in|fade|selected|current|hover|loaded|loading|lazy|lazyload|lazyloaded|animated|is-.*|has-.*|.*-(active|visible|show|open|prev|next|duplicate))$/i;

  function isRoot(n) {
    if (!n || n === body || n === html) return true;
    if (/^(MAIN|ARTICLE)$/.test(n.tagName) || n.getAttribute('role') === 'main') return true;
    return /^(app|root|__next|__nuxt|wrapper|container|content|page|main)$/i.test(n.id || '');
  }
  function rect(n) { return n.getBoundingClientRect(); }
  function area(n) { var r = rect(n); return r.width * r.height; }
  function textLen(n) { return ((n.innerText || n.textContent || '').replace(/\s+/g, '')).length; }
  function floating(n) { var p = getComputedStyle(n).position; return p === 'fixed' || p === 'sticky'; }
  function adSignal(n) {
    if (n.tagName === 'INS') return true;
    var cls = typeof n.className === 'string' ? n.className : '';
    if (AD.test(cls + ' ' + (n.id || ''))) return true;
    for (var i = 0; i < AD_ATTRS.length; i++) if (n.hasAttribute(AD_ATTRS[i])) return true;
    return /广告|廣告|advert|sponsor/i.test(n.getAttribute('aria-label') || '');
  }
  // 不算「别的内容」：脚本、看不见的节点、关闭按钮、「广告」角标
  function minor(n) {
    if (/^(SCRIPT|STYLE|NOSCRIPT|LINK|META|BR|TEMPLATE)$/.test(n.tagName)) return true;
    var st = getComputedStyle(n), r = rect(n);
    if (st.display === 'none' || st.visibility === 'hidden' || r.width * r.height < 4) return true;
    return textLen(n) <= 8 && r.width <= 90 && r.height <= 60;
  }
  function overlaps(a, b) {
    var x = rect(a), y = rect(b);
    var w = Math.min(x.right, y.right) - Math.max(x.left, y.left);
    var h = Math.min(x.bottom, y.bottom) - Math.max(x.top, y.top);
    return w > 0 && h > 0 && w * h >= 0.6 * y.width * y.height;
  }
  // parent 除了 child 之外没有别的正经内容（轮播里叠在同一位置的其他素材也算同一广告位）
  function wrapsOnly(parent, child) {
    var i, n, own = '';
    for (i = 0; i < parent.childNodes.length; i++) {
      n = parent.childNodes[i];
      if (n.nodeType === 3) own += n.nodeValue;
    }
    if (own.replace(/\s+/g, '').length > 8) return false;
    for (i = 0; i < parent.children.length; i++) {
      n = parent.children[i];
      if (n !== child && !minor(n) && !overlaps(n, child)) return false;
    }
    return rect(parent).height <= rect(child).height * 1.5 + 48;
  }
  // 像弹窗 / 悬浮广告的定位层，而不是网站自己的导航栏、播放器
  function popupLike(n) {
    if (!floating(n) || textLen(n) > 300) return false;
    return !n.querySelector('nav,header,main,article,h1,video,textarea,input[type=password],input[type=search],input[type=text]');
  }

  function climb(start) {
    var target = start, p = start.parentElement, depth = 0;
    while (p && !isRoot(p) && depth++ < 12) {
      var huge = area(p) > vw * vh * 0.9;
      if (huge && !popupLike(p)) break;
      if (popupLike(p) || wrapsOnly(p, target) ||
          (adSignal(p) && textLen(p) < 120 && area(p) < vw * vh * 0.5)) {
        target = p; p = p.parentElement; continue;
      }
      break;
    }
    // 中间隔着标题 / 按钮等层时，仍要取到外层的弹窗本体
    for (var q = target.parentElement, d = 0; q && !isRoot(q) && d < 8; q = q.parentElement, d++) {
      if (popupLike(q)) target = q;
    }
    return target;
  }

  function stable(token) {
    if (!token || token.length < 2 || token.length > 40 || STATE.test(token)) return false;
    if (/\d{4,}/.test(token) || /^(css|sc|jsx|emotion|svelte)-/i.test(token) || /__[A-Za-z0-9_-]{5}$/.test(token) && /[A-Z0-9]/.test(token.slice(-5))) return false;
    // 字母数字交错多次、或长串里大小写混杂且带数字：多半是随机生成的
    if ((token.match(/[a-z]\d|\d[a-z]/gi) || []).length >= 3) return false;
    if (token.length >= 6 && /\d/.test(token) && /[a-z]/.test(token) && /[A-Z]/.test(token)) return false;
    // 不带分隔符又几乎没有元音的长串
    if (/^[a-z]{7,}$/i.test(token) && (token.match(/[aeiouy]/gi) || []).length <= 1) return false;
    return true;
  }
  function classesOf(n) {
    var c = typeof n.className === 'string' ? n.className.trim() : '';
    return c ? c.split(/\s+/).filter(stable) : [];
  }
  function all(sel) { try { return Array.prototype.slice.call(doc.querySelectorAll(sel)); } catch (e) { return []; } }
  function only(sel, node) { var m = all(sel); return m.length === 1 && m[0] === node; }
  function tagOf(n) { return CSS.escape(n.tagName.toLowerCase()); }
  function hook(n) {
    if (n.id && stable(n.id) && only('#' + CSS.escape(n.id), n)) return '#' + CSS.escape(n.id);
    for (var i = 0; i < AD_ATTRS.length; i++) {
      var v = n.getAttribute(AD_ATTRS[i]);
      if (v && v.length <= 80) {
        var a = tagOf(n) + '[' + AD_ATTRS[i] + '="' + CSS.escape(v) + '"]';
        if (all(a).length <= 8) return a;
      }
    }
    var cls = classesOf(n);
    if (!cls.length) return '';
    cls.sort(function (x, y) { return (AD.test(y) ? 1 : 0) - (AD.test(x) ? 1 : 0); });
    var sel = tagOf(n) + '.' + cls.slice(0, 3).map(function (c) { return CSS.escape(c); }).join('.');
    if (only(sel, n)) return sel;
    // 同一类广告位有好几个时，带广告字样的类名允许一起命中
    return AD.test(cls[0]) && all(sel).length <= 8 ? sel : '';
  }
  function step(n) {
    var seg = tagOf(n), cls = classesOf(n).slice(0, 2);
    for (var i = 0; i < cls.length; i++) seg += '.' + CSS.escape(cls[i]);
    var parent = n.parentElement;
    if (!parent) return seg;
    var same = Array.prototype.filter.call(parent.children, function (c) { try { return c.matches(seg); } catch (e) { return false; } });
    if (same.length > 1) {
      var k = 1;
      for (var s = n.previousElementSibling; s; s = s.previousElementSibling) if (s.tagName === n.tagName) k++;
      seg += ':nth-of-type(' + k + ')';
    }
    return seg;
  }
  // 返回 { sel, anchored }：anchored=false 表示只能靠从 body 数序号，刷新后未必还准
  function pathOf(node) {
    var h = hook(node);
    if (h) return { sel: h, anchored: true };
    var parts = [], cur = node;
    while (cur && cur !== body && cur !== html && parts.length < 8) {
      var anchor = cur !== node ? hook(cur) : '';
      if (anchor && only(anchor, cur)) {
        var joined = anchor + ' > ' + parts.join(' > ');
        if (only(joined, node)) return { sel: joined, anchored: true };
      }
      parts.unshift(step(cur));
      cur = cur.parentElement;
    }
    var full = (cur === body ? 'body > ' : '') + parts.join(' > ');
    return { sel: full, anchored: parts.some(function (s) { return s.indexOf('.') >= 0; }) };
  }

  // 点击跳去的第三方站点：素材和类名怎么换，落地域名通常不变
  function adHost(node) {
    var list = node.matches('a[href],iframe[src]') ? [node] : [];
    list = list.concat(Array.prototype.slice.call(node.querySelectorAll('a[href],iframe[src]')));
    var up = node.closest('a[href]');
    if (up) list.push(up);
    function site(h) { return h.split('.').slice(/\.(com|net|org|co)\.[a-z]{2}$/.test(h) ? -3 : -2).join('.'); }
    var COMMON = /(^|\.)(google|youtube|baidu|bing|github|wikipedia|weibo|qq|weixin|zhihu|bilibili|facebook|twitter|x|instagram|t|telegram|apple|microsoft|amazon|taobao|jd|tmall|cloudflare|jsdelivr|gstatic|googleapis)\.(com|org|net|me|cn)$/i;
    for (var i = 0; i < list.length; i++) {
      var e = list[i], attr = e.tagName === 'IFRAME' ? 'src' : 'href', u;
      try { u = new URL(e.getAttribute(attr), location.href); } catch (x) { continue; }
      var raw = e.getAttribute(attr) || '';
      if (!/^https?:$/.test(u.protocol) || raw.indexOf('//' + u.host) < 0) continue;
      if (site(u.hostname) === site(location.hostname) || COMMON.test(u.hostname)) continue;
      return { tag: e.tagName.toLowerCase(), attr: attr, match: '[' + attr + '*="//' + u.host + '"]' };
    }
    return null;
  }

  if (!el || el.nodeType !== 1 || el === body || el === html) return null;
  if (el.ownerSVGElement) el = el.ownerSVGElement;
  var target = climb(el);
  var path = pathOf(target);
  var selectors = [];
  var link = adHost(target);
  var overlay = floating(target);
  if (path.anchored) selectors.push(path.sel);
  // 没有稳定特征的弹窗 / 浮层：按「里面带这个广告链接」来认，不依赖序号和随机类名
  if (link) {
    selectors.push(link.tag + link.match);
    if (!path.anchored && target.parentElement === body && CSS.supports('selector(:has(a))')) {
      selectors.push('body > ' + tagOf(target) + ':has(' + link.tag + link.match + ')');
    }
  }
  if (!selectors.length) selectors.push(path.sel);
  // 弹窗配套的全屏遮罩一起处理
  if (overlay && target.parentElement) {
    Array.prototype.forEach.call(target.parentElement.children, function (s) {
      if (s === target || getComputedStyle(s).position !== 'fixed' || textLen(s) > 4) return;
      if (area(s) < vw * vh * 0.9 || s.querySelector('video,canvas,input')) return;
      var h = hook(s);
      if (h) selectors.push(h);
    });
  }
  return { target: target, selectors: selectors.filter(function (s, i) { return s && selectors.indexOf(s) === i; }).slice(0, 4) };
}
