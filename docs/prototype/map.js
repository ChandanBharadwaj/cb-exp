// A real street map of Bengaluru, drawn on a canvas, with pins that drop onto it.
// Map data: OpenStreetMap contributors and Overture Maps. Points are steps of 1e-5 degrees from the corner (see map/make-map.py).
const WIDE = 34000, TALL = 33000, LAT = 1.0262, CELL = 1000, MAPS = new Map(), cityData = { lines: {}, areas: {}, points: [], names: [], cells: new Map(), ready: false, failed: false, streets: null };
const MAP_INK = { land: "#f3f2ee", g: "#cde7c5", w: "#a8d4ee", edge: "#d3d1ca", a: "#f6bd60", b: "#fbdc8f", c: "#ffffff", d: "#ffffff", m: "#4f7d96", t: "#a7a49c" };
const onDegrees = (x, y) => `${(12.80 + y / 1e5).toFixed(5)},${(77.42 + x / 1e5).toFixed(5)}`;
/** Adds one line to a path and returns its points. */
function trace(path, a, shut) { let x = 0, y = 0; const pts = []; for (let i = 0; i < a.length; i += 2) { x += a[i]; y += a[i + 1]; pts.push([x, -y * LAT]); i ? path.lineTo(x, -y * LAT) : path.moveTo(x, -y * LAT); } if (shut) path.closePath(); return pts; }
const redrawAll = () => MAPS.forEach(m => m.el.isConnected && m.draw());
async function loadCity() {
  if (cityData.asked) return; cityData.asked = true;
  try {
    for (const [k, name, a, at] of await (await fetch("map/city.json")).json()) {
      if (k === "s" || k === "p" || k === "n") { cityData.points.push({ k, name, x: a[0], y: -a[1] * LAT }); continue; }
      const shut = k === "g" || k === "w", pts = trace((shut ? cityData.areas : cityData.lines)[k] ??= new Path2D(), a, shut);
      if (shut) { if (at) cityData.points.push({ k, name, x: at[0], y: -at[1] * LAT, size: Math.max(...pts.map(p => p[0])) - Math.min(...pts.map(p => p[0])) }); }
      else if (name && "abcd".includes(k)) { let long = 0; for (let i = 1; i < pts.length; i++) long += Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]); let go = long / 2, i = 1; for (; i < pts.length - 1; i++) { const d = Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]); if (d > go) break; go -= d; } const [p, q] = [pts[i - 1], pts[i]]; let turn = Math.atan2(q[1] - p[1], q[0] - p[0]); if (Math.abs(turn) > Math.PI / 2) turn += Math.PI; cityData.names.push({ k, name, x: (p[0] + q[0]) / 2, y: (p[1] + q[1]) / 2, turn, long }); }
    }
    cityData.names.sort((a, b) => a.k < b.k ? -1 : a.k > b.k ? 1 : b.long - a.long); cityData.ready = true;
  } catch { cityData.failed = true; }
  redrawAll();
}
/** Small streets are a second file, asked for only when someone zooms in. */
async function loadStreets() { if (cityData.streets) return; cityData.streets = "asked"; try { for (const [i, j, ls] of await (await fetch("map/streets.json")).json()) { const p = new Path2D(); for (const l of ls) trace(p, l); cityData.cells.set(i + "," + j, p); } redrawAll(); } catch { /* the main roads still show */ } }

/** One map. live: it can be moved. pins: [{ id, x, y, text, sub, colour, attr }] */
function makeMap(key, { live = false, name = "Map", room = [64, 30, 34, 34], most = 0.3 } = {}) {
  const el = document.createElement("div"), pins = new Map(); el.className = live ? "map live" : "map"; el.id = key;
  el.innerHTML = `<canvas aria-hidden="true"></canvas><div class="pins"></div><p class="wait" role="status">Loading the map</p>${live ? `<div class="tools"><button data-zoom="2" aria-label="Zoom in"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg></button><button data-zoom="0.5" aria-label="Zoom out"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14"/></svg></button><button data-zoom="all" aria-label="Show every pin"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5"/><circle cx="12" cy="12" r="2.200"/></svg></button></div>` : ""}<a class="credit" href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">© OpenStreetMap, Overture</a>`;
  const cv = el.querySelector("canvas"), g = cv.getContext("2d"), layer = el.querySelector(".pins"); let w = 0, h = 0, cam = null, due = 0, move = 0, touched = false;
  if (live) { el.tabIndex = 0; el.setAttribute("role", "group"); } el.setAttribute("aria-label", name);
  const least = () => Math.max(w / WIDE, h / (TALL * LAT)), hold = c => { c.s = Math.min(1.1, Math.max(least(), c.s)); const a = w / 2 / c.s, b = h / 2 / c.s; c.x = Math.min(WIDE - a, Math.max(a, c.x)); c.y = Math.min(-b, Math.max(b - TALL * LAT, c.y)); return c; };
  function fitted() { const a = [...pins.values()].filter(p => !p.gone); if (!a.length) return { x: 17500, y: -17000 * LAT, s: least() }; const xs = a.map(p => p.x), ys = a.map(p => -p.y * LAT), [t, r, b, l] = room, x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys), s = Math.min(most, (w - l - r) / Math.max(1, x1 - x0), (h - t - b) / Math.max(1, y1 - y0)); return { s, x: (x0 + x1) / 2 + (r - l) / 2 / s, y: (y0 + y1) / 2 + (b - t) / 2 / s }; }
  const draw = () => { if (!due) due = requestAnimationFrame(() => { due = 0; paintMap(); }); };
  function glideTo(to) { cancelAnimationFrame(move); to = hold({ ...to }); if (calm || !cam) { cam = to; return draw(); } const from = { ...cam }, t0 = performance.now(), step = now => { const t = Math.min(1, (now - t0) / 480), e = 1 - (1 - t) ** 3, s = from.s * (to.s / from.s) ** e, k = Math.abs(to.s - from.s) < 1e-9 ? e : (1 / from.s - 1 / s) / (1 / from.s - 1 / to.s); cam = hold({ s, x: from.x + (to.x - from.x) * k, y: from.y + (to.y - from.y) * k }); draw(); if (t < 1) move = requestAnimationFrame(step); }; move = requestAnimationFrame(step); }
  const zoomAt = (f, px = w / 2, py = h / 2, c = cam) => { const s = Math.min(1.1, Math.max(least(), c.s * f)), x = c.x + (px - w / 2) / c.s, y = c.y + (py - h / 2) / c.s; return { s, x: x - (px - w / 2) / s, y: y - (py - h / 2) / s }; };

  /** Each label sits on the side where it covers no other pin or label. */
  function sideTags(x, y, s) { const all = [...pins.values()].map(p => ({ p, a: (p.x - x) * s + w / 2, b: (-p.y * LAT - y) * s + h / 2 })), put = all.map(o => [o.a - 15, o.b - 44, o.a + 15, o.b, o.p]), hit = (q, p) => put.reduce((n, t) => n + (t[4] !== p && q[2] > t[0] && q[0] < t[2] && q[3] > t[1] && q[1] < t[3] ? 1 : 0), 0);
    for (const { p, a, b } of all) { const t = p.el.querySelector(".tag"), tw = p.tw ||= t.offsetWidth, th = p.th ||= t.offsetHeight, box = left => left ? [a - 17 - tw, b - 43, a - 17, b - 43 + th] : [a + 17, b - 43, a + 17 + tw, b - 43 + th], r = box(false), l = box(true), right = hit(r, p) + (r[2] > w ? 1 : 0), left = hit(l, p) + (l[0] < 0 ? 1 : 0), go = left < right; p.box = go ? l : r; if (p.left !== go) { p.left = go; t.classList.toggle("left", go); } put.push([...p.box, p]); } }

  function paintMap() {
    if (!cam || !w) return; const r = Math.min(3, devicePixelRatio || 1), { x, y, s } = cam, L = cityData.lines, A = cityData.areas, wait = el.querySelector(".wait");
    wait.hidden = cityData.ready; if (cityData.failed) wait.textContent = "The map did not load. Your places are listed below.";
    g.setTransform(1, 0, 0, 1, 0, 0); g.fillStyle = MAP_INK.land; g.fillRect(0, 0, cv.width, cv.height);
    for (const p of pins.values()) p.el.style.transform = `translate(${((p.x - x) * s + w / 2).toFixed(1)}px,${((-p.y * LAT - y) * s + h / 2).toFixed(1)}px)`;
    sideTags(x, y, s); if (!cityData.ready) return;
    g.setTransform(r * s, 0, 0, r * s, r * (w / 2 - x * s), r * (h / 2 - y * s)); g.lineJoin = g.lineCap = "round";
    const line = (p, colour, px) => { if (!p) return; g.strokeStyle = colour; g.lineWidth = px / s; g.stroke(p); }, big = Math.min(1, Math.max(0, Math.log2(s / 0.012) / 5)), wide = (lo, hi) => lo + (hi - lo) * big ** 1.6;
    g.fillStyle = MAP_INK.g; if (A.g) g.fill(A.g); g.fillStyle = MAP_INK.w; if (A.w) g.fill(A.w);
    if (s > 0.05) { loadStreets(); const near = []; for (let i = Math.floor((x - w / 2 / s) / CELL) - 1; i <= (x + w / 2 / s) / CELL + 1; i++) for (let j = Math.floor((-y - h / 2 / s) / LAT / CELL) - 1; j <= (-y + h / 2 / s) / LAT / CELL + 1; j++) { const p = cityData.cells.get(i + "," + j); if (p) near.push(p); } const px = Math.max(1, wide(0.5, 9)); if (s > 0.1) near.forEach(p => line(p, MAP_INK.edge, px + 1.6)); near.forEach(p => line(p, s > 0.1 ? "#fff" : "#e2e0d9", px)); }
    line(L.t, MAP_INK.t, 1.2);
    const roads = [["d", 0.9, 12], ["c", 1.6, 14], ["b", 2.3, 16], ["a", 3, 18]]; for (const [k, lo, hi] of roads) line(L[k], k === "d" && s < 0.03 ? "#dddbd4" : k === "a" ? "#dc9a35" : k === "b" ? "#dcb95e" : MAP_INK.edge, wide(lo, hi) + (k === "d" && s < 0.03 ? 0 : 1.4)); for (const [k, lo, hi] of roads) if (k !== "d" || s >= 0.03) line(L[k], MAP_INK[k], wide(lo, hi));
    line(L.m, MAP_INK.m, wide(1.6, 3.4)); g.setTransform(r, 0, 0, r, 0, 0);
    // Names, most useful first. A name that would touch another one, or a pin, is left out.
    const taken = [...pins.values()].filter(p => !p.gone).map(p => { const a = (p.x - x) * s + w / 2, b = (-p.y * LAT - y) * s + h / 2; return [Math.min(a - 17, p.box[0]), b - 46, Math.max(a + 17, p.box[2]), b + 5]; }), seen = [], clear = b => taken.every(t => b[2] < t[0] || b[0] > t[2] || b[3] < t[1] || b[1] > t[3]);
    const write = (o, size, weight, colour, turn = 0, mark) => { const a = (o.x - x) * s + w / 2, b = (o.y - y) * s + h / 2; if (a < -60 || b < -20 || a > w + 60 || b > h + 20) return; g.font = `${weight} ${size}px "Baloo 2",system-ui,sans-serif`; const tw = g.measureText(o.name).width, c = Math.abs(Math.cos(turn)), q = Math.abs(Math.sin(turn)), hw = tw / 2 * c + size / 2 * q + 3, hh = tw / 2 * q + size / 2 * c + 2, dy = mark ? 13 : 0, box = [a - hw, b - hh + dy, a + hw, b + hh + dy]; if (!clear(box)) return; taken.push(box); g.save(); if (mark) { g.fillStyle = "#fff"; g.strokeStyle = MAP_INK.m; g.lineWidth = 2; g.beginPath(); g.arc(a, b, 3.6, 0, 7); g.fill(); g.stroke(); } g.translate(a, b + dy); g.rotate(turn); g.textAlign = "center"; g.textBaseline = "middle"; g.lineWidth = 3.5; g.strokeStyle = "#ffffffe0"; g.strokeText(o.name, 0, 1); g.fillStyle = colour; g.fillText(o.name, 0, 1); g.restore(); return true; };
    const P = cityData.points, show = (k, ...a) => { for (const o of P) if (o.k === k) write(o, ...a); };
    if (s < 0.14) show("p", s < 0.03 ? 12 : 14, 600, "#4c4f58"); if (s > 0.06) for (const o of P) if (o.k === "s") write(o, 12, 600, "#2f5f7a", 0, true); if (s > 0.11 && s < 0.5) show("n", 13, 600, "#5b5e68");
    for (const o of P) if ((o.k === "w" || o.k === "g") && o.size * s > 60) write(o, 12, 600, o.k === "w" ? "#256a92" : "#3a7a35");
    if (s > 0.07) for (const o of cityData.names) { if (o.k === "d" && s < 0.16 || o.long * s < 90) continue; const a = (o.x - x) * s + w / 2, b = (o.y - y) * s + h / 2; if (seen.some(q => q[0] === o.name && Math.hypot(q[1] - a, q[2] - b) < 260)) continue; if (write(o, 12, 600, "#62594a", o.turn)) seen.push([o.name, a, b]); }
  }

  /** Lets a pin fall, squash as it lands, and push a ring out around it. */
  function dropPin(p, delay) { const body = p.el.querySelector(".fall"); play(body, [{ transform: "translateY(-340px) scale(.9,1.12)", opacity: 0, easing: "cubic-bezier(.5,0,.9,.6)" }, { opacity: 1, offset: 0.12, transform: "translateY(-300px) scale(.9,1.12)", easing: "cubic-bezier(.5,0,.9,.6)" }, { transform: "none", offset: 0.5, easing: "ease-out" }, { transform: "scale(1.22,.74)", offset: 0.58, easing: "ease-out" }, { transform: "translateY(-15px) scale(.95,1.07)", offset: 0.74, easing: "ease-in" }, { transform: "scale(1.07,.93)", offset: 0.88, easing: "ease-out" }, { transform: "none" }], 760, "linear", delay);
    play(p.el.querySelector(".ring"), [{ transform: "scale(.1)", opacity: 0 }, { transform: "scale(.1)", opacity: 0.55, offset: 0.01 }, { transform: "scale(1)", opacity: 0 }], 620, "ease-out", delay + 390); play(p.el.querySelector(".tag"), [{ opacity: 0, transform: "translateX(-10px) scale(.7)" }, { opacity: 1, transform: "none" }], 260, "cubic-bezier(.3,1.5,.5,1)", delay + 560); }
  const me = { el, draw, cam: () => cam && { ...cam }, pins, moving: () => !!due,
    /** New pins drop in. Pins that stay keep their place. */
    set(list, delay = 120) { const keep = new Set(list.map(p => p.id)); for (const [id, p] of pins) if (!keep.has(id)) { pins.delete(id); p.el.remove(); } let n = 0;
      for (const d of [...list].sort((a, b) => b.y - a.y)) { let p = pins.get(d.id); const fresh = !p; if (fresh) { const e = document.createElement(d.attr ? "button" : "span"); e.className = "drop"; if (d.attr) e.dataset[d.attr[0]] = d.attr[1]; e.innerHTML = '<i class="ring"></i><span class="fall"><svg viewBox="0 0 34 44" aria-hidden="true"><path d="M17 42.500C8 31.500 2 24.500 2 16.500a15 15 0 0 1 30 0c0 8-6 15-15 26z"/><circle cx="17" cy="16.500" r="5.600"/></svg></span><span class="tag"></span>'; p = { el: e }; pins.set(d.id, p); }
        const text = d.text + (d.sub || ""), changed = !fresh && p.was !== text; Object.assign(p, d, { was: text }); p.el.style.setProperty("--pin", d.colour); p.el.querySelector(".tag").innerHTML = `${esc(d.text)}${d.sub ? `<small>${esc(d.sub)}</small>` : ""}`; p.el.setAttribute("aria-label", d.say); layer.append(p.el); p.tw = p.th = 0; if (fresh) dropPin(p, delay + 110 * n++); else if (changed) dropPin(p, delay); }
      if (w && !touched) glideTo(fitted()); else draw(); },
    again() { touched = false; if (w) { cam = null; glideTo(fitted()); } let n = 0; for (const p of [...pins.values()].sort((a, b) => b.y - a.y)) dropPin(p, 160 + 110 * n++); }, fit() { touched = false; glideTo(fitted()); } };
  new ResizeObserver(() => { const a = el.clientWidth, b = el.clientHeight; if (!a || !b || a === w && b === h) return; w = a; h = b; const r = Math.min(3, devicePixelRatio || 1); cv.width = w * r; cv.height = h * r; if (!cam || !touched) { cancelAnimationFrame(move); cam = hold(fitted()); } else hold(cam); cancelAnimationFrame(due); due = 0; paintMap(); }).observe(el);
  document.fonts?.ready.then(draw);

  if (live) { const fingers = new Map(); let last = null, moved = 0, tapped = 0, v = [0, 0];
    const mid = () => { const a = [...fingers.values()], b = el.getBoundingClientRect(), x = a.reduce((t, f) => t + f[0], 0) / a.length - b.left, y = a.reduce((t, f) => t + f[1], 0) / a.length - b.top; return { x, y, d: a.length > 1 ? Math.hypot(a[0][0] - a[1][0], a[0][1] - a[1][1]) : 0, t: performance.now() }; };
    el.addEventListener("pointerdown", e => { if (e.button || e.target.closest(".tools,.credit")) return; cancelAnimationFrame(move); if (!fingers.size) { moved = 0; v = [0, 0]; } fingers.set(e.pointerId, [e.clientX, e.clientY]); last = mid(); });
    el.addEventListener("pointermove", e => { if (!fingers.has(e.pointerId) || !cam) return; fingers.set(e.pointerId, [e.clientX, e.clientY]); const m = mid(), dx = m.x - last.x, dy = m.y - last.y; if (moved < 7 && (moved = Math.max(moved, Math.hypot(dx, dy), Math.abs(m.d - last.d))) < 7) return; if (!el.hasPointerCapture(e.pointerId)) el.setPointerCapture(e.pointerId); touched = true; let c = { ...cam, x: cam.x - dx / cam.s, y: cam.y - dy / cam.s }; if (m.d && last.d) c = zoomAt(m.d / last.d, m.x, m.y, c); cam = hold(c); const t = Math.max(8, m.t - last.t); v = [v[0] * 0.6 + dx / t * 0.4, v[1] * 0.6 + dy / t * 0.4]; last = m; draw(); });
    const up = e => { if (!fingers.delete(e.pointerId)) return; if (fingers.size) { last = mid(); return; } const now = performance.now(); if (moved < 7) { if (now - tapped < 320 && !e.target.closest(".drop")) { const b = el.getBoundingClientRect(); touched = true; glideTo(zoomAt(2, e.clientX - b.left, e.clientY - b.top)); tapped = 0; } else tapped = now; return; } if (!calm && now - last.t < 60 && Math.hypot(...v) > 0.15) { let t = now; const coast = n => { const d = Math.min(40, n - t); t = n; cam = hold({ ...cam, x: cam.x - v[0] * d / cam.s, y: cam.y - v[1] * d / cam.s }); v = v.map(q => q * 0.995 ** d); draw(); if (Math.hypot(...v) > 0.02) move = requestAnimationFrame(coast); }; move = requestAnimationFrame(coast); } };
    el.addEventListener("pointerup", up); el.addEventListener("pointercancel", up); el.addEventListener("click", e => { if (moved >= 7) { e.stopPropagation(); e.preventDefault(); moved = 0; } }, true);
    el.addEventListener("wheel", e => { e.preventDefault(); if (!cam) return; cancelAnimationFrame(move); touched = true; const b = el.getBoundingClientRect(); cam = hold(zoomAt(Math.exp(-Math.max(-120, Math.min(120, e.deltaY)) * 0.0035), e.clientX - b.left, e.clientY - b.top)); draw(); }, { passive: false });
    el.querySelector(".tools").addEventListener("click", e => { const z = e.target.closest("button")?.dataset.zoom; if (!z) return; if (z === "all") me.fit(); else { touched = true; glideTo(zoomAt(+z)); } });
    el.addEventListener("keydown", e => { if (e.target !== el) return; const k = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key]; if (k) { touched = true; glideTo({ ...cam, x: cam.x + k[0] * 80 / cam.s, y: cam.y + k[1] * 80 / cam.s }); } else if (e.key === "+" || e.key === "=") { touched = true; glideTo(zoomAt(2)); } else if (e.key === "-") { touched = true; glideTo(zoomAt(0.5)); } else return; e.preventDefault(); }); }
  MAPS.set(key, me); loadCity(); return me;
}
/** Canvases come out blank when copied, so their picture is copied too. */
function copyPictures(from, to) { const a = from.querySelectorAll("canvas"), b = to.querySelectorAll("canvas"); a.forEach((c, i) => { if (c.width && b[i]) b[i].getContext("2d").drawImage(c, 0, 0); }); }
