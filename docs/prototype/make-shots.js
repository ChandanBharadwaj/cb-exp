// Takes the picture of every screen shown in the "All screens" list.
// Usage: serve this folder, then: node make-shots.js http://127.0.0.1:8377/index.html [part] [parts] [width] [height] [folder]
const { chromium } = require("playwright"), [, , url, part = 0, parts = 1, w = 390, h = 844, dir = __dirname + "/shots"] = process.argv;
(async () => {
  const b = await chromium.launch(), c = await b.newContext({ viewport: { width: +w, height: +h }, reducedMotion: "reduce" }), p = await c.newPage(); let id = "start";
  p.on("pageerror", e => console.log("ERR", id, e.message)); await p.goto(url); await p.evaluate(() => document.fonts.ready);
  const ids = (await p.evaluate(() => LIST.map(x => x[0]))).filter((_, i) => i % parts == part);
  for (id of ids) {
    await p.evaluate(i => jump(i), id); await p.waitForTimeout(id === "map" ? 1200 : 220);
    const bad = await p.evaluate(() => { const el = ui.sheet ? $("#sheet") : ui.map ? $("#mapview") : ui.pages.length ? $("#page") : $("#app"), seen = [...el.querySelectorAll("button,summary,input:not([type=range])")].filter(e => e.offsetWidth && !e.closest("[hidden],.drop,.board")); return { small: seen.filter(e => e.offsetHeight < 43 || e.offsetWidth < 40).map(e => (e.textContent || e.id).trim().slice(0, 20) + " " + e.offsetWidth + "x" + e.offsetHeight), wide: [...el.querySelectorAll("*")].filter(e => !e.closest(".scroll,.chips,.filters,.map,svg") && e.getBoundingClientRect().right > innerWidth + 1).map(e => e.className || e.tagName).slice(0, 3), title: el.querySelector("h2")?.textContent, words: el.innerText.match(/undefined|NaN|null|\[object|function/g) }; });
    if (bad.small.length || bad.wide.length || bad.words) console.log(id, JSON.stringify(bad));
    await p.screenshot({ path: `${dir}/${id}.png` });
  }
  await b.close(); console.log("part", part, "done", ids.length);
})().catch(e => { console.log("FAIL", e.message.slice(0, 300)); process.exit(1); });
