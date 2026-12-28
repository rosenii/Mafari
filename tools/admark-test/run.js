// 「标记为广告」取元素测试：模拟两次加载（广告素材 / 随机类名都换掉），第一次生成的规则第二次仍须隐藏广告、不误伤正文。
// 运行：node tools/admark-test/run.js（需要 playwright）
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const picker = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/mafari_admark.js'), 'utf8');

const img = (w, h) => `<img style="display:block;width:${w}px;height:${h}px" src="data:image/gif;base64,R0lGODlhAQABAAAAACw=">`;
const rnd = (s) => 'x' + ((s * 7919 + 13) % 99991).toString(36) + 'Q' + s + 'z7k';
const article = '<h1>标题</h1><p>' + '这是一段正文内容。'.repeat(40) + '</p>';
const cases = {
  '图片带广告类名，外层是广告位': (s) => `<main>${article}<div class="ad-slot"><a href="https://t${s}.adnet-example.com/c"><img class="ad-img" style="display:block;width:340px;height:100px"></a></div><p>${'后文'.repeat(100)}</p></main>`,
  '多层随机类名包装': (s) => `<div id="content">${article}<div class="post-extra"><div class="${rnd(s)}"><div class="${rnd(s + 1)}"><a href="https://go.adnet-example.com/?i=${s}">${img(340, 100)}</a><span>广告</span></div></div></div><p>${'后文'.repeat(100)}</p></div>`,
  '随机 id 弹窗 + 遮罩': (s) => `<div class="page-body">${article}</div><div class="mask" style="position:fixed;inset:0;background:#0008"></div><div id="${rnd(s)}" style="position:fixed;left:20px;top:150px;width:320px;z-index:9"><a href="https://p.adnet-example.com/${s}">${img(320, 300)}</a><div style="width:30px;height:30px">×</div></div>`,
  '弹窗带标题和按钮': (s) => `<div class="page-body">${article}</div><div class="${rnd(s)}" style="position:fixed;inset:0;z-index:9;background:#0008"><div style="margin:100px 20px;background:#fff"><p>限时福利</p><a href="https://p.adnet-example.com/${s}">${img(320, 220)}</a><button>立即领取</button></div></div>`,
  '轮播广告': (s) => `<div id="content">${article}<div class="swiper" style="position:relative;height:100px"><a href="https://a.adnet-example.com/${s}" style="position:absolute;top:0">${img(340, 100)}</a><a href="https://b.adnet-example.com/${s}" style="position:absolute;top:0">${img(340, 100)}</a></div><p>${'后文'.repeat(100)}</p></div>`,
  '列表里混的单张广告': (s) => `<ul class="feed"><li>${'新闻一'.repeat(20)}</li><li class="sponsored"><a href="https://a.adnet-example.com/${s}">${img(340, 100)}</a></li><li>${'新闻二'.repeat(20)}</li></ul><h1>标题</h1>`,
};

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 390, height: 800 } });
  let failed = 0;
  const load = async (html) => {
    await page.route('https://site.example.org/', (r) => r.fulfill({ contentType: 'text/html; charset=utf-8', body: `<!doctype html><meta charset="utf-8"><body style="margin:0">${html}` }));
    await page.goto('https://site.example.org/');
    await page.unrouteAll();
  };
  for (const [name, make] of Object.entries(cases)) {
    await load(make(1));
    const hit = await page.evaluate(`(() => { ${picker}
      const im = document.querySelector('img'); const r = im.getBoundingClientRect();
      const h = __mafariPick(document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2)); return h && h.selectors; })()`);
    await load(make(2));
    await page.addStyleTag({ content: hit.join(',') + '{display:none!important}' });
    const res = await page.evaluate(() => {
      const shown = (e) => e.getClientRects().length > 0;
      const slot = document.querySelector('.ad-slot,.post-extra,.swiper,li.sponsored');
      return {
        ads: [...document.querySelectorAll('img')].filter(shown).length,
        floating: [...document.querySelectorAll('body *')].filter((e) => shown(e) && getComputedStyle(e).position === 'fixed').length,
        slotHeight: slot ? slot.getBoundingClientRect().height : 0,
        text: [...document.querySelectorAll('h1')].every(shown),
      };
    });
    const ok = res.ads === 0 && res.floating === 0 && res.slotHeight < 1 && res.text;
    if (!ok) failed++;
    console.log(ok ? 'PASS' : 'FAIL', name, JSON.stringify(hit), ok ? '' : JSON.stringify(res));
  }
  await browser.close();
  process.exit(failed ? 1 : 0);
})();
