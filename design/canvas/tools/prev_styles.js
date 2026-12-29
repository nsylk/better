const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
(async () => {
  const dir = process.argv[2], out = process.argv[3], imgdir = process.argv[4], fdir = process.argv[5];
  const map = { '2868e3f13b96cae258e0cd08ebcdb5f9': 'dilink-bar-light.png', 'e8ecd32cd4942968aa7db5ebeb1938a4': 'dilink-bar.png', 'e964a3367dadd4c75d21f298cb7df8fd': 'slot-music2.jpg', '7028fea3522ae60de76c29d81362806d': 'slot-nav2.jpg' };
  fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 1280, height: 720 }, deviceScaleFactor: 1 });
  for (const f of process.argv.slice(6)) {
    let s = fs.readFileSync(path.join(dir, f), 'utf8');
    const acc = (s.match(/"default":"(#[0-9A-Fa-f]{6})"/) || [])[1] || '#C8F560';
    const fam = (s.match(/css2\?family=([A-Za-z]+)/) || [])[1] || 'Inter';
    const css = fs.readFileSync(path.join(fdir, fam + '.css'), 'utf8');
    s = s.replace(/\{\{accent\}\}/g, acc).replace(/<script src="\.\/support\.js"><\/script>/, '').replace(/<\/?x-dc>/g, '').replace(/<\/?helmet>/g, '').replace(/<link[^>]*fonts[^>]*>/, '<style>' + css + '</style>');
    for (const k in map) { const d = fs.readFileSync(path.join(imgdir, map[k])).toString('base64'); const mime = map[k].endsWith('png') ? 'image/png' : 'image/jpeg'; s = s.split('/_blob/' + k).join('data:' + mime + ';base64,' + d); }
    await p.setContent(s); await p.evaluate(() => document.fonts.ready); await p.waitForTimeout(400); await p.screenshot({ path: path.join(out, f.replace('.dc.html', '.png')) });
  }
  await b.close();
})();
