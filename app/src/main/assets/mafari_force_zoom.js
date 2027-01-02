// 强制网页缩放（WebView）：解除 viewport 的 user-scalable=no / maximum-scale 限制。
// 只处理顶层页面；window.__mafariForceZoom.off() 还原网页原来的声明。
(function () {
  if (window !== window.top) return;
  if (window.__mafariForceZoom) { window.__mafariForceZoom.on(); return; }
  var originals = new Map();
  var observer = null;

  // 已经允许放大到 10 倍的声明原样返回（重复执行结果不变，不会和桌面模式脚本互相改写）
  function relax(content) {
    var blocked = false;
    var kept = [];
    content.split(/[,;]/).forEach(function (part) {
      var kv = part.split('=');
      var key = kv[0].trim().toLowerCase();
      var value = (kv[1] || '').trim().toLowerCase();
      if (key === 'user-scalable') {
        if (value === 'no' || value === '0') blocked = true;
      } else if (key === 'maximum-scale') {
        if (parseFloat(value) < 10) blocked = true;
      } else if (key) {
        kept.push(part.trim());
      }
    });
    if (!blocked) return content;
    kept.push('user-scalable=yes', 'maximum-scale=10');
    return kept.join(', ');
  }

  function fix() {
    var metas = document.querySelectorAll('meta[name="viewport" i]');
    for (var i = 0; i < metas.length; i++) {
      var content = metas[i].getAttribute('content') || '';
      var next = relax(content);
      if (next !== content) {
        originals.set(metas[i], content);
        metas[i].setAttribute('content', next);
      }
    }
  }

  function touchesViewport(records) {
    return records.some(function (r) {
      if (r.type === 'attributes') return r.target.tagName === 'META';
      return Array.prototype.some.call(r.addedNodes, function (n) {
        return n.tagName === 'META' || n.tagName === 'HEAD';
      });
    });
  }

  function on() {
    if (observer) return;
    observer = new MutationObserver(function (records) { if (touchesViewport(records)) fix(); });
    observer.observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ['content', 'name'] });
    fix();
  }

  function off() {
    if (observer) { observer.disconnect(); observer = null; }
    originals.forEach(function (content, meta) { meta.setAttribute('content', content); });
    originals.clear();
  }

  window.__mafariForceZoom = { on: on, off: off };
  on();
})();
