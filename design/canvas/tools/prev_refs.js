const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
(async () => {
  const dir = process.argv[2], out = process.argv[3], imgdir = process.argv[4];
  const names = JSON.parse(fs.readFileSync(path.join(imgdir, 'order.json'))); const idx = JSON.parse(fs.readFileSync(path.join(dir, '..', 'refs-index.json')));
  fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch();
  for (const f of Object.keys(idx)) {
    let s = fs.readFileSync(path.join(dir, f), 'utf8');
    s = s.replace(/<script src="\.\/support\.js"><\/script>/, '').replace(/<\/?x-dc>/g, '').replace(/<\/?helmet>/g, '').replace(/<link[^>]*fonts[^>]*>/, '');
    for (const n of names) { const alt = s.match(new RegExp('/_blob/([0-9a-f]{32})" alt="[^"]*"', 'g')); }
    const ids = [...s.matchAll(/\/_blob\/([0-9a-f]{32})/g)].map(m => m[1]);
    const order = process.env.IDS.split(' ');
    for (const id of ids) { const n = names[order.indexOf(id)]; const d = fs.readFileSync(path.join(imgdir, n + '.jpg')).toString('base64'); s = s.split('/_blob/' + id).join('data:image/jpeg;base64,' + d); }
    const p = await b.newPage({ viewport: { width: idx[f][1], height: idx[f][2] }, deviceScaleFactor: 0.6 });
    await p.setContent(s); await p.waitForTimeout(300); await p.screenshot({ path: path.join(out, f.replace('.dc.html', '.png')) }); await p.close();
  }
  await b.close();
})();
