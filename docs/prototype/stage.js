// The moving picture: an isometric month made of glass. Money spent is ink inside the glass; anything else is empty.
// One block per payment. It draws only while something is moving, then stops.
{
  const T = THREE; T.ColorManagement.enabled = false;
  const el = $("#stage"), cv = el.querySelector("canvas"), marks = $("#marks"), MAX = 90, FIRST = 4 /* 1 January 2027 is a Friday */, RIGHT = Math.SQRT1_2, DOWN = 1 / Math.sqrt(6), UP = Math.sqrt(2 / 3), INK = "#0b1a33", EMPTY = "#8fb0c4";
  const r = new T.WebGLRenderer({ canvas: cv, antialias: true, alpha: true }); r.outputColorSpace = T.LinearSRGBColorSpace;
  const scene = new T.Scene(), cam = new T.OrthographicCamera(-1, 1, 1, -1, -2000, 2000); cam.position.set(1, 1, 1); cam.lookAt(0, 0, 0);
  const attr = n => new T.InstancedBufferAttribute(new Float32Array(MAX * n), n).setUsage(T.DynamicDrawUsage), geo = new T.BoxGeometry(1, 1, 1).translate(0, 0.5, 0), aDim = attr(3), aCol = attr(3), aInk = attr(1), flow = { value: 0 };
  geo.setAttribute("aDim", aDim); geo.setAttribute("aCol", aCol); geo.setAttribute("aInk", aInk);
  const vertexShader = `attribute vec3 aDim, aCol; attribute float aInk; varying vec3 vP, vD, vC, vN, vW; varying float vI;
    void main(){ vP = position - vec3(0., .5, 0.); vD = aDim; vC = aCol; vI = aInk; vN = normal; vec4 w = instanceMatrix * vec4(position, 1.); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`;
  const fragmentShader = `uniform float flow; varying vec3 vP, vD, vC, vN, vW; varying float vI;
    float h(vec3 p){ p = fract(p * .3183 + .1); p *= 17.; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
    float n(vec3 x){ vec3 i = floor(x), f = fract(x); f = f * f * (3. - 2. * f); return mix(mix(mix(h(i), h(i + vec3(1,0,0)), f.x), mix(h(i + vec3(0,1,0)), h(i + vec3(1,1,0)), f.x), f.y), mix(mix(h(i + vec3(0,0,1)), h(i + vec3(1,0,1)), f.x), mix(h(i + vec3(0,1,1)), h(i + 1.), f.x), f.y), f.z); }
    void main(){
      vec3 d = (.5 - abs(vP)) * vD; float a = min(d.x, min(d.y, d.z)), c = max(d.x, max(d.y, d.z)), e = d.x + d.y + d.z - a - c, px = fwidth(e) + .001;
      float pen = .75 + .55 * n(vW * .16), line = 1. - smoothstep(pen - px * .5, pen + px, e), rim = smoothstep(pen + .4, pen + 1.2, e) * (1. - smoothstep(pen + 1.6, pen + 3.6, e));
      vec3 q = vW * vec3(.055, .04, .055) + vec3(flow * .35, -flow, flow * .2); float cloud = n(q + 1.7 * n(q * 1.9 + flow * .5)), top = step(.5, vN.y), side = step(.5, vN.x);
      float body = (.52 + .42 * cloud + .16 * (.5 - vP.y)) * mix(mix(.86, 1.08, side), .66, top);
      vec3 ink = mix(vec3(1.), vC, clamp(body, 0., 1.)) * mix(1., .9, side), glass = mix(vec3(.93, .97, .99), vec3(.72, .83, .9), side * .7 + .1);
      float t = vP.y * vD.y * .55 + (vP.x - vP.z) * (vD.x + vD.z) * .5, shine = (1. - top) * (1. - side) * (smoothstep(-5., -3.5, t) - smoothstep(0., 1.5, t) + .6 * (smoothstep(3.5, 4.5, t) - smoothstep(5.5, 6.5, t)));
      vec3 col = mix(glass, ink, vI); float al = mix(mix(.3, .5, top), .8, vI);
      #ifdef BACK
        al *= .45; line *= .4; rim = 0.; shine = 0.;
      #endif
      col = mix(col, vec3(1.), clamp(rim * .6 + shine * .3, 0., .85)); al = max(al, clamp(rim * .6 + shine * .25, 0., 1.));
      vec3 edge = mix(vec3(.28, .4, .52), mix(vec3(.043, .1, .2), vC * .4, .35), vI); col = mix(col, edge, line); al = mix(al, mix(.62, .95, vI), line); gl_FragColor = vec4(col, al); }`;
  const glass = back => { const m = new T.InstancedMesh(geo, new T.ShaderMaterial({ vertexShader, fragmentShader, uniforms: { flow }, defines: back ? { BACK: 1 } : {}, transparent: true, depthTest: false, depthWrite: false, side: back ? T.BackSide : T.FrontSide }), MAX); m.frustumCulled = false; m.renderOrder = back ? 1 : 2; scene.add(m); return m; }, rear = glass(true), front = glass(false); rear.instanceMatrix = front.instanceMatrix;
  // Light passing through the ink leaves its colour on the ground.
  const flat = new T.PlaneGeometry(1, 1).rotateX(-Math.PI / 2), sDim = attr(2), sCol = attr(4); flat.setAttribute("sDim", sDim); flat.setAttribute("sCol", sCol);
  const stain = new T.InstancedMesh(flat, new T.ShaderMaterial({ transparent: true, depthTest: false, depthWrite: false, vertexShader: `attribute vec2 sDim; attribute vec4 sCol; varying vec2 vP, vD; varying vec4 vC; void main(){ vP = position.xz; vD = sDim; vC = sCol; gl_Position = projectionMatrix * viewMatrix * instanceMatrix * vec4(position, 1.); }`, fragmentShader: `varying vec2 vP, vD; varying vec4 vC; void main(){ vec2 d = (.5 - abs(vP)) * vD; gl_FragColor = vec4(vC.rgb, vC.a * smoothstep(0., 9., d.x) * smoothstep(0., 9., d.y)); }` }), MAX); stain.frustumCulled = false; scene.add(stain);

  // Slots: 0–30 days, 31–37 bills, 38 the amount being tried, then one for each payment. Values: x y z, width height depth, r g b, ink.
  const B = Array.from({ length: MAX }, () => ({ v: null, d: new Float32Array(6), want: null, next: null, wait: 0 })), slot = new Map(), names = new Map();
  let W = 0, H = 0, running = false, last = 0, mode = "", ready = false, intro = !calm, grip = 0, gripV = 0, stir = 0, ratio = Math.min(2, devicePixelRatio), slow = 0, cell = 20, tops = {}; const at = { x: 0, z: 0, tx: 0, tz: 0 };
  const rgb = c => { const k = new T.Color(c); return [k.r, k.g, k.b]; }, item = (x, y, z, w, h, c, ink = 1) => [x, y, z, w, h, w, ...rgb(c), ink];
  /** The ground point that appears at this place on the screen. */
  const ground = (sx, sy) => { const a = (sx - W / 2) / RIGHT, b = (sy - H / 2) / DOWN; return [(a + b) / 2, (b - a) / 2]; }, screen = (x, z) => [W / 2 + (x - z) * RIGHT, H / 2 + (x + z) * DOWN];
  const spot = d => { const i = d - 1 + FIRST, [gx, gz] = ground(W - 15 - 6 * cell * RIGHT, H - 15 - 6 * cell * DOWN); return [gx + (i % 7 - 3) * cell, gz + (Math.floor(i / 7) - 2) * cell]; };
  const column = (i, n) => { const step = Math.min(74, (W - 28) / n), side = step * 0.58, sx = W / 2 + (i - (n - 1) / 2) * step, sy = H - 37 - side * DOWN; return { step, side, sx, sy, at: ground(sx, sy) }; };

  function layout() {
    const want = Array(MAX).fill(null), lab = [], m = month(), sheet = ui.sheet, small = H < 210, gone = new Set(slot.keys()); cell = Math.min((W * 0.68) / (12 * RIGHT), (H - (small ? 82 : 104)) / (12 * DOWN));
    for (const q of S.pays) { if (!slot.has(q.id)) { const used = new Set(slot.values()); let k = 39; while (used.has(k) && k < MAX - 1) k++; slot.set(q.id, k); B[k].v = null; B[k].fresh = true; } gone.delete(q.id); } for (const id of gone) slot.delete(id);
    const cats = ui.tab === "spending" || sheet?.type === "cat", bills = ui.tab === "bills" && !sheet, find = ui.tab === "payments" && ui.find.trim() ? new Set(matches().map(q => q.id)) : null, kind = cats ? "cats" : bills ? "bills" : "days", wave = ready && kind !== mode; mode = kind; $("#sum").dataset.kind = kind; tops = {};
    if (cats) {
      const n = m.cats.length, rest = sheet?.type === "cat", c0 = column(0, n), tall = (c0.sy - c0.side * DOWN - (small ? 78 : 94)) / UP, k = tall / Math.max(...m.cats.map(c => c.spent + (rest ? c.rest : 0))), up = {};
      m.cats.forEach((c, i) => { const g = column(i, n), [x, z] = g.at; up[c.name] = { ...g, x, z, y: 0 }; lab.push({ key: c.name, text: c.name, x, z, drop: g.side * DOWN + 3, on: rest && c.name !== sheet.name ? 0.5 : 1, width: g.step - 2 }); if (rest && c.name === sheet.name) want[i] = item(x, c.spent * k + 1, z, g.side, Math.max(0.5, c.rest * (1 - sheet.cut / 100) * k), EMPTY, 0); });
      for (const q of [...S.pays].sort((a, b) => a.day - b.day)) { const a = up[q.cat], h = q.amt * k; want[slot.get(q.id)] = item(a.x, a.y, a.z, a.side, Math.max(1.5, h - 1), COLOURS[q.cat], rest && q.cat !== sheet.name ? 0.35 : 1); a.y += h; }
    } else {
      const days = {}, side = cell * 0.74, tall = Math.min(H * 0.43, 120), up = {}; for (const q of S.pays) days[q.day] = (days[q.day] || 0) + q.amt; const k = tall / Math.max(3600, ...Object.values(days), (days[TODAY] || 0) + ui.ghost);
      for (let d = 1; d <= DAYS; d++) { const [x, z] = spot(d); want[d - 1] = item(x, -3, z, cell * 0.88, 3, d === TODAY ? INK : EMPTY, d === TODAY ? 1 : d < TODAY ? 0.3 : 0); }
      if (bills) { S.bills.forEach((b, i) => { const [x, z] = spot(b.day), y = up[b.day] || 0, h = b.paid ? tall * 0.16 : tall * 0.6; up[b.day] = y + h + 1; want[31 + i] = item(x, y, z, side, h, b.paid ? EMPTY : "#e8401c", b.paid ? 0.15 : 1); if (!b.paid) lab.push({ key: "d" + b.day, text: `${b.day}`, x, z, drop: cell * DOWN - 2, on: 1 }); }); }
      else { for (const q of S.pays) { const [x, z] = spot(q.day), h = q.amt * k, y = up[q.day] || 0, hit = find ? find.has(q.id) : ui.lit ? ui.lit === q.id : ui.day ? ui.day === q.day : true; up[q.day] = y + h; want[slot.get(q.id)] = item(x, y, z, side, Math.max(1.5, h - 1), COLOURS[q.cat], hit ? 1 : 0.1); }
        if (ui.ghost) { const [x, z] = spot(TODAY); want[38] = item(x, up[TODAY] || 0, z, side * 1.15, Math.max(2, ui.ghost * k), sheet?.type === "add" ? COLOURS[sheet.cat] : ui.ghost > m.left ? "#e8401c" : INK); up[TODAY] = (up[TODAY] || 0) + ui.ghost * k; } tops = up; }
      const d = ui.day || TODAY, [x, z] = spot(d); lab.push({ key: "now", text: ui.day ? `${d}` : "Today", x, z, drop: cell * DOWN - 2, on: 1 });
    }
    // When the picture changes shape the blocks leave one after another, from left to right, like a wave.
    const across = v => Math.max(0, Math.min(1, screen(v[0], v[2])[0] / W));
    for (let i = 0; i < MAX; i++) { const b = B[i]; let w = want[i];
      if (w) { if (!b.v) { b.v = w.slice(); if (b.fresh && ready) { b.v[1] += H * 0.75; b.soft = true; stir = 1; } else if (ready || intro) b.v[4] = 0.01; b.d.fill(0); b.want = b.v.slice(); if (intro) b.wait = 0.1 + across(w) * 0.45; } b.fresh = false; } else if (b.v) { w = b.v.slice(); w[3] = w[4] = w[5] = 0.01; } else continue;
      b.next = w; if (wave) b.wait = across(b.v) * 0.16; if (calm) b.wait = 0; }
    intro = false; for (const n of names.values()) n.on = 0;
    for (const l of lab) { let n = names.get(l.key); if (!n) { const s = document.createElement("span"); s.style.opacity = 0; marks.append(s); void s.offsetWidth; n = { s, x: l.x, z: l.z }; names.set(l.key, n); } if (n.s.style.opacity === "0" || wave) { n.x = l.x; n.z = l.z; } n.tx = l.x; n.tz = l.z; n.on = l.on; n.drop = l.drop; n.s.textContent = l.text; n.s.style.whiteSpace = l.width ? "normal" : ""; n.s.style.width = l.width ? l.width + "px" : ""; }
    for (const n of names.values()) n.s.style.opacity = n.on;
  }
  const o = new T.Object3D(), g = new T.Object3D(), near = (a, b, e) => Math.abs(a - b) < e, order = [];
  function frame(now) {
    const dt = Math.min(0.1, Math.max(0.001, (now - last) / 1000)), steps = Math.max(1, Math.round(dt * 240)), h = dt / steps, ease = k => 1 - Math.exp(-dt * k); last = now; let busy = false, speed = 0;
    // Draw fewer pixels on a phone that cannot keep up, rather than dropping frames.
    slow = dt > 0.024 ? slow + 1 : Math.max(0, slow - 1); if (slow > 12 && ratio > 1.25) { ratio = Math.max(1.25, ratio - 0.4); slow = 0; r.setPixelRatio(ratio); }
    const hold = ui.day ? 1 : 0; if (calm) grip = 0; else for (let n = 0; n < steps; n++) { gripV += ((hold - grip) * 240 - gripV * 24) * h; grip += gripV * h; } at.x += (at.tx - at.x) * ease(18); at.z += (at.tz - at.z) * ease(18);
    if (!calm && (!near(grip, hold, 0.004) || Math.abs(gripV) > 0.05) || hold && !calm && (!near(at.x, at.tx, 0.1) || !near(at.z, at.tz, 0.1))) busy = true; order.length = 0;
    for (let i = 0; i < MAX; i++) { const b = B[i]; if (!b.v || !b.want) continue; if (b.wait > 0) { b.wait -= dt; busy = true; } if (!(b.wait > 0) && b.next) { b.want = b.next; b.next = null; }
      const k = 140 + (i * 37) % 50, damp = 2 * Math.sqrt(k) * (b.soft ? 0.58 : 0.86); let moving = false;
      if (calm) b.v = b.want.slice(); else { for (let j = 0; j < 6; j++) { for (let n = 0; n < steps; n++) { b.d[j] += ((b.want[j] - b.v[j]) * k - b.d[j] * damp) * h; b.v[j] += b.d[j] * h; } if (!near(b.v[j], b.want[j], 0.12) || Math.abs(b.d[j]) > 1.5) moving = true; } for (let j = 6; j < 10; j++) { b.v[j] += (b.want[j] - b.v[j]) * ease(9); if (!near(b.v[j], b.want[j], 0.006)) moving = true; } }
      if (moving) { busy = true; speed += Math.abs(b.d[0]) + Math.abs(b.d[1]) + Math.abs(b.d[4]); } else { b.v = b.want.slice(); b.d.fill(0); if (!(b.wait > 0)) b.soft = false; } if (b.v[3] < 0.3 && b.want[3] < 0.3) { b.v = b.next = null; busy = true; continue; }
      // Blocks arc and lean while they travel. Under a finger they part and the chosen day rises.
      let [x, y, z, w, tall] = b.v; y += Math.min(36, Math.hypot(b.d[0], b.d[2]) * 0.06); if (grip > 0.002 && mode === "days") { const ax = (x - at.x) / cell, az = (z - at.z) / cell, q = ax * ax + az * az, push = cell * 0.42 * grip * Math.exp(-q / 3); x += ax * push; z += az * push; y += cell * 0.34 * grip * Math.exp(-q * 2.2); w *= 1 + 0.16 * grip * Math.exp(-q * 2); }
      order.push({ b, x, y, z, w: Math.max(0.01, w), h: Math.max(0.01, tall), lean: Math.max(-0.3, Math.min(0.3, (b.d[2] - b.d[0]) * 0.0006)), key: Math.round(x + z) * 1000 + y }); }
    // The ink stirs when blocks move and settles soon after.
    stir = calm ? 0 : Math.max(stir * Math.exp(-dt * 2.2), Math.min(1, speed / 1500)); if (stir > 0.02) { flow.value += dt * stir * 1.5; busy = true; }
    order.sort((a, b) => a.key - b.key); order.forEach((t, i) => { const v = t.b.v; o.position.set(t.x, t.y, t.z); o.rotation.set(-t.lean * 0.7, 0, t.lean * 0.7); o.scale.set(t.w, t.h, t.w); o.updateMatrix(); front.setMatrixAt(i, o.matrix); aDim.setXYZ(i, t.w, t.h, t.w); aCol.setXYZ(i, v[6], v[7], v[8]); aInk.setX(i, v[9]);
      const long = t.h * 0.3 + t.w + 10, wide = t.w + 8; g.position.set(t.x + (t.y + t.h / 2) * 0.3, 0, t.z); g.scale.set(long, 1, wide); g.updateMatrix(); stain.setMatrixAt(i, g.matrix); sDim.setXY(i, long, wide); sCol.setXYZW(i, v[6], v[7], v[8], t.y < -1 ? 0 : 0.3 * v[9] * Math.max(0, 1 - t.y / 260)); });
    front.count = rear.count = stain.count = order.length; for (const a of [front.instanceMatrix, stain.instanceMatrix, aDim, aCol, aInk, sDim, sCol]) a.needsUpdate = true;
    for (const n of names.values()) { if (!n.on) continue; const f = calm ? 1 : ease(24); n.x += (n.tx - n.x) * f; n.z += (n.tz - n.z) * f; if (!near(n.x, n.tx, 0.3) || !near(n.z, n.tz, 0.3)) busy = true; const [sx, sy] = screen(n.x, n.z), w = n.s.offsetWidth; n.s.style.transform = `translate(${Math.max(4, Math.min(W - w - 4, sx - w / 2)).toFixed(1)}px,${Math.min(sy + n.drop, H - n.s.offsetHeight - 1).toFixed(1)}px)`; }
    r.render(scene, cam); ready = true; window.picture.frames++; if (busy) requestAnimationFrame(frame); else running = false;
  }
  const wake = () => { if (!running) { running = true; last = performance.now(); requestAnimationFrame(frame); } };
  window.picture = { frames: 0, update() { if (W) { layout(); wake(); } }, get still() { return !running; } };
  new ResizeObserver(() => { W = el.clientWidth; H = el.clientHeight; r.setPixelRatio(ratio); r.setSize(W, H, false); cam.left = -W / 2; cam.right = W / 2; cam.top = H / 2; cam.bottom = -H / 2; cam.updateProjectionMatrix(); for (const b of B) b.v = null; ready = false; names.forEach(n => n.s.remove()); names.clear(); window.picture.update(); }).observe(el); document.fonts?.ready.then(() => window.picture.update());

  // Slide over the month to read a day, or tap a column to open its category.
  const place = e => { const b = el.getBoundingClientRect(); return [e.clientX - b.left, e.clientY - b.top]; };
  function dayAt(e) { const [px, py] = place(e); let best = 1e9, day = 1; for (let d = 1; d <= DAYS; d++) { const [x, z] = spot(d), [sx, sy] = screen(x, z), top = sy - (tops[d] || 0) * UP, dy = py > sy ? py - sy : py < top ? top - py : 0, far = Math.hypot(px - sx, dy * 1.5) - d * 0.02; if (far < best) { best = far; day = d; } } [at.tx, at.tz] = spot(day); if (grip < 0.05) { at.x = at.tx; at.z = at.tz; } return day; }
  let on = false;
  el.addEventListener("pointerdown", e => { if (ui.sheet || !(ui.tab === "home" || ui.tab === "payments" && !ui.find)) return; on = true; el.setPointerCapture(e.pointerId); ui.day = dayAt(e); draw(); });
  el.addEventListener("pointermove", e => { if (!on) return; const d = dayAt(e); if (d !== ui.day) { ui.day = d; draw(); } });
  const up = () => { if (on) { on = false; ui.day = null; draw(); } }; el.addEventListener("pointerup", up); el.addEventListener("pointercancel", up);
  el.addEventListener("click", e => { if (ui.tab !== "spending" || ui.sheet) return; const a = month().cats, c = column(0, a.length), i = Math.round((place(e)[0] - c.sx) / c.step); if (a[i]) openCat(a[i].name); });
}
