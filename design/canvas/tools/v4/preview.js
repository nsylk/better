// Локальный просмотр и проверка артбордов: node preview.js DIR OUT ASSETS [фильтр] [--audit] [--accent=#7CD4FF]
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const args = process.argv.slice(2); const flags = args.filter(a => a.startsWith('--')); const [dir, out, assets, filter = ''] = args.filter(a => !a.startsWith('--'));
const accent = (flags.find(f => f.startsWith('--accent=')) || '').split('=')[1] || '#C8F560';
const MAP = { '2868e3f13b96cae258e0cd08ebcdb5f9': 'dilink-bar-light.png', 'e8ecd32cd4942968aa7db5ebeb1938a4': 'dilink-bar.png', 'e964a3367dadd4c75d21f298cb7df8fd': 'slot-music2.jpg', '7028fea3522ae60de76c29d81362806d': 'slot-nav2.jpg' };
(async () => {
  fs.mkdirSync(out, { recursive: true });
  const files = fs.readdirSync(dir).filter(f => f.endsWith('.dc.html') && new RegExp(filter).test(f)).sort();
  const b = await chromium.launch(); const N = Math.min(6, require('os').cpus().length);
  const data = {}; for (const k in MAP) data[k] = 'data:image/' + (MAP[k].endsWith('png') ? 'png' : 'jpeg') + ';base64,' + fs.readFileSync(path.join(assets, MAP[k])).toString('base64');
  const problems = {};
  const queue = [...files];
  await Promise.all(Array.from({ length: N }, async () => { const page = await b.newPage({ viewport: { width: 1280, height: 720 }, deviceScaleFactor: 1 });
  for (let f; (f = queue.shift());) {
    let s = fs.readFileSync(path.join(dir, f), 'utf8');
    const inks = JSON.parse((s.match(/const INK = (\{.*?\});/) || [])[1] || '{}');
    s = s.replace(/\{\{accent\}\}/g, accent).replace(/\{\{accentInk\}\}/g, inks[accent.toUpperCase()] || '#3C4148')
      .replace('<script src="./support.js"></script>', '').replace(/<\/?x-dc>|<\/?helmet>/g, '').replace(/<link[^>]*fonts[^>]*>/, '');
    for (const k in data) s = s.split('/_blob/' + k).join(data[k]);
    const m = s.match(/"width": ?(\d+), "height": ?(\d+)/); if (m) await page.setViewportSize({ width: +m[1], height: +m[2] });
    await page.setContent(s); await page.waitForTimeout(60);
    if (!flags.includes('--noshot')) await page.screenshot({ path: path.join(out, f.replace('.dc.html', '.png')) });
    if (flags.includes('--audit')) problems[f] = await page.evaluate(() => {
      const r = []; const W = innerWidth, H = innerHeight; const vis = e => { const c = getComputedStyle(e); return c.visibility !== 'hidden' && c.display !== 'none'; };
      const t = e => (e.getAttribute('aria-label') || e.textContent || e.tagName).trim().slice(0, 40);
      for (const e of document.body.querySelectorAll('*')) {
        if (!vis(e) || e.closest('script,style,[data-audit-skip]')) continue; const b = e.getBoundingClientRect(); if (!b.width) continue;
        const own = [...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim());
        if (own) {
          const fs = parseFloat(getComputedStyle(e).fontSize); if (fs < 18 && !(e.getAttribute('aria-hidden'))) r.push(`шрифт ${fs}: ${t(e)}`);
          const rg = document.createRange(); rg.selectNodeContents(e); const q = rg.getBoundingClientRect();
          if (q.right > W + 1 || q.bottom > H + 1 || q.left < -1 || q.top < -1) r.push(`за рамкой: ${t(e)}`);
          let p = e; while (p && p !== document.body) { const c = getComputedStyle(p); const pb = p.getBoundingClientRect();
            if (c.overflow !== 'visible' && c.textOverflow !== 'ellipsis' && (q.right > pb.right + 1 || q.bottom > pb.bottom + 1 || q.left < pb.left - 1 || q.top < pb.top - 1)) { r.push(`обрезано: ${t(e)}`); break; }
            if (c.textOverflow === 'ellipsis' && p.scrollWidth > p.clientWidth + 1) r.push(`многоточие: ${t(e)}`);
            if (['BUTTON'].includes(p.tagName) && (q.right > pb.right + 1 || q.left < pb.left - 1)) { r.push(`текст шире кнопки: ${t(p)}`); break; }
            if (/SECTION/.test(p.tagName)) { if (q.right > pb.right - 12 || q.bottom > pb.bottom - 8) r.push(`у края листа: ${t(e)} ${Math.round(pb.bottom - q.bottom)}`); break; }
            p = p.parentElement; }
        }
        if (['BUTTON', 'A', 'INPUT'].includes(e.tagName) && !e.closest('[data-audit-skip]')) { if (b.width < 55.5 || b.height < 55.5) if (!/Погода|Заряд$/.test(t(e))) r.push(`зона ${Math.round(b.width)}x${Math.round(b.height)}: ${t(e)}`); }
      }
      // текст ближе 4 dp к правому краю своей карточки или кнопки либо за ним
      for (const e of document.body.querySelectorAll('section *')) { if (!vis(e) || ![...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim())) continue;
        const g = document.createRange(); g.selectNodeContents(e); const q = g.getBoundingClientRect(); let p = e.parentElement;
        while (p && p.tagName !== 'SECTION') { const c = getComputedStyle(p); if (parseFloat(c.borderTopLeftRadius) > 8 && (c.backgroundColor !== 'rgba(0, 0, 0, 0)' || c.backgroundImage !== 'none')) break; p = p.parentElement; }
        if (p && p.tagName !== 'SECTION' && q.right > p.getBoundingClientRect().right - 4 && getComputedStyle(e).textOverflow !== 'ellipsis') r.push(`текст выходит из карточки: ${t(e)}`);
        const nx = e.nextElementSibling; if (nx && (nx.tagName === 'BUTTON' || nx.querySelector('button')) && getComputedStyle(e.parentElement).display === 'flex' && getComputedStyle(e.parentElement).flexDirection === 'row') { const z = nx.getBoundingClientRect(); if (q.top < z.bottom && z.top < q.bottom && z.left - q.right < 3.5) r.push(`подпись упирается в контрол, ${Math.round(z.left - q.right)}: ${t(e)}`); } }
      for (const e of document.querySelectorAll('nav *')) { if (![...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim())) continue; const g = document.createRange(); g.selectNodeContents(e); const w = g.getBoundingClientRect().width; if (w > 68) r.push(`меню, текст ${Math.round(w)} из 68: ${t(e)}`); }
      // пересечения кнопок
      const bs = [...document.querySelectorAll('button')].filter(e => !e.closest('[data-audit-skip]')).map(e => [e, e.getBoundingClientRect(), e.closest('section,[role=menu]')]);
      for (let i = 0; i < bs.length; i++) for (let j = i + 1; j < bs.length; j++) { if (bs[i][2] !== bs[j][2]) continue; const a = bs[i][1], c = bs[j][1]; if (a.left < c.right - 1 && c.left < a.right - 1 && a.top < c.bottom - 1 && c.top < a.bottom - 1) r.push(`пересечение: ${t(bs[i][0])} / ${t(bs[j][0])}`); }
      // зазор между видимыми кнопками не меньше 8 dp. Меню и сегменты стыкуются по своим правилам
      const seen = e => { const c = getComputedStyle(e); return c.backgroundColor !== 'rgba(0, 0, 0, 0)' || c.backgroundImage !== 'none'; };
      const gs = bs.filter(([e]) => !e.closest('nav,[role=group],[role=radiogroup],[role=tablist]') && seen(e));
      for (let i = 0; i < gs.length; i++) for (let j = i + 1; j < gs.length; j++) { if (gs[i][2] !== gs[j][2]) continue; const a = gs[i][1], c = gs[j][1];
        const dx = Math.max(a.left, c.left) - Math.min(a.right, c.right), dy = Math.max(a.top, c.top) - Math.min(a.bottom, c.bottom);
        if ((dy < 0 && dx >= 0 && dx < 7.5) || (dx < 0 && dy >= 0 && dy < 7.5)) r.push(`зазор ${Math.round(Math.max(dx, dy))}: ${t(gs[i][0])} / ${t(gs[j][0])}`); }
      for (const s of document.querySelectorAll('section > div:last-child')) if (s.scrollHeight > s.clientHeight + 1) r.push(`лист переполнен на ${s.scrollHeight - s.clientHeight}`);
      for (const s of document.querySelectorAll('nav')) if (s.scrollHeight > s.clientHeight + 1) r.push(`меню переполнено на ${s.scrollHeight - s.clientHeight}`);
      return [...new Set(r)];
    });
  }
  }));
  if (flags.includes('--audit')) { const bad = Object.entries(problems).filter(([, v]) => v.length); for (const [f, v] of bad) console.log(f, '\n   ' + v.join('\n   ')); console.log(`проверено ${files.length}, с замечаниями ${bad.length}`); }
  await b.close();
})();
