// 沉浸脚本回归（桌面 Chromium，不等于 Android WebView）：node tools/immersive-test/test.js
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '../../app/src');
const read = (p) => fs.readFileSync(path.join(root, p), 'utf8');
const safeTop = read('main/assets/mafari_safe_top.js');
const gecko = read('gecko/assets/mafari-reader-ext/safe-top.js');
const watch = read('main/assets/mafari_immersive_watch.js');
let failed = 0;
const check = (name, ok, info = '') => { console.log(`${ok ? 'PASS' : 'FAIL'} ${name} ${info}`); if (!ok) failed++; };

(async () => {
  // 两份 safe-top 的主体（从 h 声明到 start() 调用）必须一致
  const body = (s) => s.slice(s.indexOf('var h = 0'), s.indexOf('  start();\n'));
  check('safe-top copies match', body(safeTop).length > 100 && body(safeTop) === body(gecko));

  const browser = await chromium.launch();
  const page = await browser.newPage();

  await page.setContent('<meta name="viewport" content="width=device-width,viewport-fit=cover"><body><header style="position:fixed;top:0;width:100%;height:40px;background:#000">x</header></body>');
  await page.evaluate(safeTop.split('__MAFARI_DP__').join('24').split('__MAFARI_W__').join('0'));
  await page.waitForTimeout(1500);
  const n = await page.evaluate(() => new Promise((res) => {
    let count = 0;
    new MutationObserver((l) => { count += l.length; }).observe(document.documentElement, { childList: true, subtree: true, attributes: true });
    setTimeout(() => res(count), 5000);
  }));
  check('idle cover page has no mutations', n === 0, `(${n})`);
  await page.evaluate(() => window.__mafariSafeTop.off());
  check('off() removes probe', await page.evaluate(() => !document.documentElement.querySelector(':scope > div')));

  await page.setContent(`<body><div id="nprogress"><div class="bar" style="position:fixed;top:0;left:0;width:50%;height:3px">
    <i id="a" style="visibility:hidden">a</i><i id="b" style="visibility:visible !important">b</i><i id="c">c</i></div></div></body>`);
  const styles = () => page.evaluate(() => ['.bar', '#a', '#b', '#c'].map((q) => {
    const s = document.querySelector(q).style;
    return s.getPropertyValue('visibility') + '/' + s.getPropertyPriority('visibility');
  }).join());
  const before = await styles();
  await page.evaluate(watch);
  for (const mode of ['off()', 'start(false)', 'off()']) {
    await page.evaluate(() => window.__mafariImm.start(true));
    await page.waitForTimeout(300);
    check('bar is hidden', (await styles()).startsWith('hidden/important'));
    await page.evaluate(`window.__mafariImm.${mode}`);
    const after = await styles();
    check(`styles restored by ${mode}`, after === before, after === before ? '' : after);
  }

  // 后加入的子元素，以及被摘下后复用的节点
  await page.evaluate(() => window.__mafariImm.start(true));
  await page.evaluate(() => { const i = document.createElement('i'); i.id = 'late'; document.querySelector('.bar').appendChild(i); });
  await page.waitForTimeout(400);
  await page.evaluate(() => { window.gone = document.querySelector('#late'); window.gone.remove(); });
  await page.waitForTimeout(400);
  check('detached node restored', await page.evaluate(() => window.gone.style.visibility === ''));

  // 桌面模式：布局宽 1280、screen.width 被伪装成 1280，真实窗口宽 400dp → 留白按 3.2 倍换算
  const desk = await browser.newPage({ viewport: { width: 1280, height: 800 }, screen: { width: 1280, height: 800 } });
  await desk.setContent('<body><p>x</p></body>');
  await desk.evaluate(safeTop.split('__MAFARI_DP__').join('40').split('__MAFARI_W__').join('400'));
  const pad = await desk.evaluate(() => getComputedStyle(document.documentElement).paddingTop);
  check('desktop mode scales status height', pad === '128px', pad);

  await browser.close();
  process.exit(failed ? 1 : 0);
})();
