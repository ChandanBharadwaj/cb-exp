// The moving picture: one block per payment. It draws only while something is moving, then stops.
{
  const T = THREE, el = $("#stage"), cv = el.querySelector("canvas"), marks = $("#marks"), MAX = 90, r = new T.WebGLRenderer({ canvas: cv, antialias: true }); r.shadowMap.enabled = true; r.shadowMap.type = T.PCFSoftShadowMap;
  const scene = new T.Scene(), cam = new T.OrthographicCamera(-1, 1, 1, -1, -900, 900); scene.background = new T.Color("#b6efcf"); scene.add(new T.HemisphereLight("#ffffff", "#9fd8ba", 2.3));
  const sun = new T.DirectionalLight("#ffffff", 2.1); sun.position.set(-130, 260, 170); sun.castShadow = true; Object.assign(sun.shadow.camera, { left: -240, right: 240, top: 240, bottom: -240, near: -300, far: 700 }); sun.shadow.mapSize.set(1024, 1024); sun.shadow.normalBias = 0.6; sun.shadow.radius = 4; scene.add(sun);
  const floor = new T.Mesh(new T.PlaneGeometry(3000, 3000), new T.ShadowMaterial({ color: "#0a5a3c", opacity: 0.2 })); floor.rotation.x = -Math.PI / 2; floor.receiveShadow = true; scene.add(floor);
  // A unit block with rounded upright edges, scaled to size.
  const shape = new T.Shape(); { const a = 0.5, b = 0.08; shape.moveTo(-a + b, -a); shape.lineTo(a - b, -a); shape.quadraticCurveTo(a, -a, a, -a + b); shape.lineTo(a, a - b); shape.quadraticCurveTo(a, a, a - b, a); shape.lineTo(-a + b, a); shape.quadraticCurveTo(-a, a, -a, a - b); shape.lineTo(-a, -a + b); shape.quadraticCurveTo(-a, -a, -a + b, -a); }
  const geo = new T.ExtrudeGeometry(shape, { depth: 1, bevelEnabled: false, curveSegments: 5 }); geo.rotateX(-Math.PI / 2);
  const mesh = new T.InstancedMesh(geo, new T.MeshStandardMaterial({ roughness: 0.55 }), MAX); mesh.castShadow = mesh.receiveShadow = true; mesh.frustumCulled = false; scene.add(mesh);
  // Slots: 0–30 days, 31–37 bills, 38 the block being tried, then one for each payment.
  const B = Array.from({ length: MAX }, () => ({ v: null, d: new Float32Array(10), want: null })), slot = new Map(); let W = 0, H = 0, yaw = -0.36, yawTo = -0.36, running = false, last = 0, mode = "", turn = 0, grip = 0, gripV = 0, at = 16, atTo = 16, ratio = Math.min(2, devicePixelRatio), slow = 0; const names = new Map();
  const col = c => { const k = new T.Color(c); return [k.r, k.g, k.b]; }, item = (x, y, z, w, h, d, c, tip = 0) => [x, y, z, w, h, d, ...col(c), tip], PALE = "#e6fbef";
  const pitch = () => (W - 52) / 31, X = d => (d - 16) * pitch();
  function layout() {
    const want = Array(MAX).fill(null), p = pitch(), tall = ui.tab === "spending" || ui.sheet?.type === "cat" ? Math.min(H * 0.4, H - 140) : Math.min(H * 0.49, H - 116, 165), lab = [], m = month(), pw = p * 0.82, dz = Math.min(26, p * 1.9), gone = new Set(slot.keys());
    for (const q of S.pays) { if (!slot.has(q.id)) { const used = new Set(slot.values()); let k = 39; while (used.has(k) && k < MAX - 1) k++; slot.set(q.id, k); B[k].v = null; B[k].fresh = true; } gone.delete(q.id); } for (const id of gone) { B[slot.get(id)].out = true; slot.delete(id); }
    const sheet = ui.sheet, cats = ui.tab === "spending" || sheet?.type === "cat", bills = ui.tab === "bills" && !sheet, find = ui.tab === "payments" && ui.find.trim() ? new Set(matches().map(q => q.id)) : null;
    const kind = cats ? "cats" : bills ? "bills" : "days", flow = ready && kind !== mode; mode = kind;
    yawTo = cats ? 0.34 : bills ? -0.2 : -0.36;
    if (cats) {
      const step = Math.min(86, (W - 44) / m.cats.length), w = step * 0.6, rest = sheet?.type === "cat", all = m.cats.map(c => c.spent + (rest ? c.rest : 0)), k = tall / Math.max(...all), at = {};
      m.cats.forEach((c, i) => { at[c.name] = { x: (i - (m.cats.length - 1) / 2) * step, y: 0 }; lab.push([c.name, at[c.name].x, 0, rest && c.name !== sheet.name ? 0.45 : 1, step - 4]); if (rest && c.name === sheet.name) { const h = c.rest * (1 - sheet.cut / 100) * k; want[i] = item(at[c.name].x, c.spent * k + 2, 0, w, Math.max(0.5, h), w * 0.8, PALE); } });
      for (const q of [...S.pays].sort((a, b) => a.day - b.day)) { const a = at[q.cat], h = q.amt * k; want[slot.get(q.id)] = item(a.x, a.y, 0, w, Math.max(1, h - 1.2), w * 0.8, COLOURS[q.cat]); a.y += h; }
    } else {
      const days = {}; for (const q of S.pays) days[q.day] = (days[q.day] || 0) + q.amt; const k = tall / Math.max(4000, ...Object.values(days), (days[TODAY] || 0) + ui.ghost), up = {};
      for (let d = 1; d <= DAYS; d++) want[d - 1] = item(X(d), -3, 0, pw, 3, dz, d === TODAY ? "#0d2b22" : d > TODAY ? PALE : "#8fd9b1");
      if (bills) { S.bills.forEach((b, i) => { const n = up[b.day] || 0; up[b.day] = n + 1; want[31 + i] = b.paid ? item(X(b.day), n * 9, 0, pw * 1.5, 7, dz * 1.3, "#5fae88") : item(X(b.day), 0, 0, pw * 1.7, tall * 0.72, dz, "#ff5331"); if (!b.paid) lab.push([`${b.day}`, X(b.day), 0, 1]); }); lab.push(["1", X(1), 0, 1], ["Today", X(TODAY) - 10, 0, 1]); }
      else { for (const q of S.pays) { const h = q.amt * k, y = up[q.day] || 0, hit = find ? find.has(q.id) : ui.lit ? ui.lit === q.id : ui.day ? ui.day === q.day : true; up[q.day] = y + h; want[slot.get(q.id)] = item(X(q.day), y, 0, pw, Math.max(1, h - 1.2), dz, hit ? COLOURS[q.cat] : "#9adbb8"); }
        if (ui.ghost) want[38] = item(X(TODAY), up[TODAY] || 0, 0, pw * 1.35, Math.max(2, ui.ghost * k), dz * 1.1, sheet?.type === "add" ? COLOURS[sheet.cat] : ui.ghost > m.left ? "#c2300f" : "#0d2b22"); lab.push(["1", X(1), 0, 1], [ui.day ? `${ui.day}` : "Today", X(ui.day || TODAY), 0, 1], ["31", X(31), 0, 1]); if (ui.day > 28 || ui.day < 4 && ui.day) lab.splice(ui.day > 28 ? 2 : 0, 1); }
    }
    // When the picture changes shape the blocks leave one after another, from left to right, like a wave.
    for (let i = 0; i < MAX; i++) { const b = B[i]; let w = want[i]; if (w) { if (!b.v) { b.v = w.slice(); if (b.fresh && ready) b.v[1] += H * 0.55; else if (ready || intro) b.v[4] = 0.01; b.d.fill(0); b.soft = b.fresh && ready; b.want = b.v.slice(); if (intro) b.wait = 0.1 + (w[0] + W / 2) / W * 0.45; } b.fresh = b.out = false; } else if (b.v) { w = b.v.slice(); w[3] = w[4] = w[5] = 0.01; } else continue;
      b.next = w; if (flow) b.wait = Math.max(0, (b.v[0] + W / 2) / W) * 0.16; if (calm) b.wait = 0; }
    intro = false; for (const n of names.values()) n.on = 0;
    for (const l of lab) { const k = l[4] ? l[0] : l[0] === "Today" || ui.day && l[0] === `${ui.day}` ? "now" : "d" + l[0]; let n = names.get(k); if (!n) { const s = document.createElement("span"); s.style.opacity = 0; marks.append(s); void s.offsetWidth; n = { s, x: l[1] }; names.set(k, n); } if (n.s.style.opacity === "0" || flow) n.x = l[1]; n.to = l[1]; n.on = l[3]; n.s.textContent = l[0]; n.s.style.whiteSpace = l[4] ? "normal" : ""; n.s.style.width = l[4] ? l[4] + "px" : ""; n.s.style.textAlign = "center"; }
    for (const n of names.values()) n.s.style.opacity = n.on;
  }
  let intro = !calm;
  let ready = false; const o = new T.Object3D(), c = new T.Color(), v = new T.Vector3();
  const STEP = 1 / 240, near = (a, b, e) => Math.abs(a - b) < e;
  function frame(now) {
    const dt = Math.min(0.1, Math.max(0.001, (now - last) / 1000)), steps = Math.max(1, Math.round(dt / STEP)), h = dt / steps, ease = k => 1 - Math.exp(-dt * k); last = now; let busy = false;
    // Draw fewer pixels on a phone that cannot keep up, rather than dropping frames.
    slow = dt > 0.024 ? slow + 1 : Math.max(0, slow - 1); if (slow > 12 && ratio > 1.25) { ratio = Math.max(1.25, ratio - 0.4); slow = 0; r.setPixelRatio(ratio); }
    const hold = ui.day ? 1 : 0; if (calm) { yaw = yawTo; grip = 0; } else for (let n = 0; n < steps; n++) { turn += ((yawTo - yaw) * 70 - turn * 15) * h; yaw += turn * h; gripV += ((hold - grip) * 260 - gripV * 26) * h; grip += gripV * h; } at += (atTo - at) * ease(28);
    if (!near(yaw, yawTo, 0.001) || Math.abs(turn) > 0.01 || !calm && (!near(grip, hold, 0.004) || Math.abs(gripV) > 0.05) || hold && !near(at, atTo, 0.01)) busy = true; const p = pitch();
    for (let i = 0; i < MAX; i++) { const b = B[i]; if (!b.v || !b.want) { o.rotation.z = 0; o.scale.set(0, 0, 0); o.updateMatrix(); mesh.setMatrixAt(i, o.matrix); continue; }
      if (b.wait > 0) { b.wait -= dt; busy = true; } if (!(b.wait > 0) && b.next) { b.want = b.next; b.next = null; }
      const k = 150 + (i * 37) % 50, damp = 2 * Math.sqrt(k) * (b.soft ? 0.58 : 0.86), still = b.wait > 0; let moving = false;
      if (calm) b.v = b.want.slice(); else { for (let j = 0; j < 6; j++) { for (let n = 0; n < steps; n++) { b.d[j] += ((b.want[j] - b.v[j]) * k - b.d[j] * damp) * h; b.v[j] += b.d[j] * h; } if (!near(b.v[j], b.want[j], 0.12) || Math.abs(b.d[j]) > 1.5) moving = true; } for (let j = 6; j < 9; j++) { b.v[j] += (b.want[j] - b.v[j]) * ease(11); if (!near(b.v[j], b.want[j], 0.008)) moving = true; } }
      if (moving) busy = true; else if (!still) b.soft = false; if (b.v[3] < 0.3 && b.want[3] < 0.3) { b.v = null; b.next = null; busy = true; continue; }
      // Blocks arc and lean while they travel, and spread apart under a finger.
      const go = b.d[0], lift = Math.min(34, Math.abs(go) * 0.07); let x = b.v[0], w = b.v[3]; if (grip > 0.002 && mode === "days") { const far = b.v[0] / p + 16 - at; x += Math.tanh(far / 1.3) * p * 1.15 * grip; w *= 1 + 0.75 * grip * Math.exp(-far * far / 1.6); }
      o.position.set(x, b.v[1] + lift, b.v[2]); o.rotation.z = Math.max(-0.3, Math.min(0.3, -go * 0.0009)); o.scale.set(Math.max(0.01, w), Math.max(0.01, b.v[4]), Math.max(0.01, b.v[5])); o.updateMatrix(); mesh.setMatrixAt(i, o.matrix); mesh.setColorAt(i, c.setRGB(b.v[6], b.v[7], b.v[8])); }
    mesh.instanceMatrix.needsUpdate = mesh.instanceColor.needsUpdate = true;
    const el2 = 0.36, off = H * 0.5 - 40; cam.position.set(Math.sin(yaw) * Math.cos(el2), Math.sin(el2), Math.cos(yaw) * Math.cos(el2)); cam.lookAt(0, 0, 0); cam.top = H - 40; cam.bottom = -40; cam.updateProjectionMatrix(); cam.updateMatrixWorld();
    for (const n of names.values()) { if (!n.on) continue; n.x += (n.to - n.x) * (calm ? 1 : ease(26)); if (!near(n.x, n.to, 0.3)) busy = true; const s = n.s; v.set(n.x, 0, 0).project(cam); const w = s.offsetWidth, x = Math.max(6, Math.min(W - w - 6, (v.x + 1) / 2 * W - w / 2)), y = (1 - v.y) / 2 * H + 13; s.style.transform = `translate(${x.toFixed(1)}px,${Math.min(y, H - s.offsetHeight - 2).toFixed(1)}px)`; }
    r.render(scene, cam); ready = true; window.picture.frames++; if (busy) requestAnimationFrame(frame); else running = false;
  }
  const wake = () => { if (!running) { running = true; last = performance.now(); requestAnimationFrame(frame); } };
  window.picture = { frames: 0, update() { if (W) { layout(); wake(); } }, get still() { return !running; } };
  const size = () => { W = el.clientWidth; H = el.clientHeight; r.setPixelRatio(ratio); r.setSize(W, H, false); cam.left = -W / 2; cam.right = W / 2; for (const b of B) b.v = null; ready = false; names.forEach(n => n.s.remove()); names.clear(); window.picture.update(); }; new ResizeObserver(size).observe(el); document.fonts?.ready.then(() => window.picture.update());
  // Slide across the month to read a day, or tap a column to open its category.
  const point = e => (e.clientX - el.getBoundingClientRect().left), dayAt = e => { atTo = Math.max(1, Math.min(31, (point(e) - W / 2) / (pitch() * Math.cos(yawTo)) + 16)); if (grip < 0.05) at = atTo; return Math.round(atTo); }; let on = false;
  el.addEventListener("pointerdown", e => { if (ui.sheet) return; if (ui.tab === "home" || ui.tab === "payments" && !ui.find) { on = true; el.setPointerCapture(e.pointerId); ui.day = dayAt(e); draw(); } });
  el.addEventListener("pointermove", e => { if (!on) return; const d = dayAt(e); if (ui.day !== d) { ui.day = d; draw(); } else wake(); });
  const up = () => { if (on) { on = false; ui.day = null; draw(); } }; el.addEventListener("pointerup", up); el.addEventListener("pointercancel", up);
  el.addEventListener("click", e => { if (ui.tab !== "spending" || ui.sheet) return; const a = month().cats, step = Math.min(86, (W - 44) / a.length), i = Math.round((point(e) - W / 2) / (step * Math.cos(yawTo)) + (a.length - 1) / 2); if (a[i]) openCat(a[i].name); });
}
