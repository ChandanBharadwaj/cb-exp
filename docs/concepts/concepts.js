const CONCEPTS = {};

/* 1. Blocks: the month is one solid stack. Diving takes it apart. */
CONCEPTS.blocks = s => {
  const col = ["#ff5a36", "#1f5eff", "#0fa968", "#ffffff", "#ff9ec2"], ink = "#14171c", K = 10000, W = 2.5, D = 2.0;
  const slab = (h, c, o) => { const m = new T.Mesh(roundBox(W, h, D, 0.07), gloss({ color: c, ...o })); m.castShadow = m.receiveShadow = true; s.scene.add(m); return m; };
  const spentCats = [...DATA.cats].reverse();
  const cats = spentCats.map(([n, a], i) => ({ n, a, h: a / K * 1.25, m: slab(a / K * 1.25, col[i]) }));
  const leftH = 16700 / K * 1.25, left = slab(leftH, ink, { roughness: 0.18, clearcoat: 1 }); let shrink = 1, want = 1;
  const pace = new T.Mesh(roundBox(W + 0.1, 0.035, D + 0.1, 0.015), matte({ color: "#fff" })); s.scene.add(pace);
  const BY = -11, MY = -21;
  let y = BY - 2.3; const bills = [...DATA.bills].sort((a, b) => b[3] - a[3] || b[1] - a[1]).map(([n, a, d, paid], i) => {
    const h = Math.max(0.13, a / K * 0.72), m = slab(h, paid ? ink : col[0], {}); y += h / 2; const o = { n, a, d, paid, m, h, y: y + (paid ? 0 : 0.35 * (i - 3)) }; y += h / 2 + 0.03; return o; });
  const months = DATA.months.map(([n, a], i) => { const h = a / K * 0.85, m = new T.Mesh(roundBox(0.82, h, 0.82, 0.06), gloss({ color: i === 3 ? col[0] : i === 2 ? col[1] : "#fff" })); m.castShadow = m.receiveShadow = true;
    m.position.set((i - 1.5) * 1.05, MY + h / 2, 0); s.scene.add(m); return { n, a, h, m }; });
  floor(s, MY, "#7a4a00", 0.25); floor(s, BY - 2.32, "#7a4a00", 0.25);
  const more = slab(0.05, "#ff5a36"); let added = 0;
  const ys = e => { let b = -2.9 - e * 0.5; return cats.map(c => { b += c.h / 2; const at = b; b += c.h / 2 + 0.02 + e * 0.34; return at; }).concat(b); };
  cats.forEach((c, i) => s.label(1, tag(c.n, rs(c.a)), () => [i % 2 ? -1.45 : 1.45, c.m.position.y + 0.12, 0.9], i % 2 ? -1 : 1, "chip"));
  s.label(0, tag("Steady pace", "would end here"), () => [1.5, pace.position.y - 0.25, 1.0], 1, "chip");
  bills.forEach((b, i) => s.label(2, tag(b.n, rs(b.a), b.paid ? "" : `due ${b.d} Jan`), [b.paid ? -1.4 : 1.4, b.n === "Broadband" ? b.y - .05 : b.y + 0.1, 0.9], b.paid ? -1 : 1, "chip"));
  months.forEach(m => s.label(3, tag(m.n, rs(m.a)), [m.m.position.x, MY + m.h + 0.55, 0], 0, "plain"));
  return {
    exposure: 0.95, ground: "#ffc414", fill: "#a9a9a6", sun: 1.9, sway: 0.5, sunFrom: [-5, 11, 7], spend(x) { want = (16700 - x) / 16700; },
    cams: [{ from: [5.2, 5.0, 12.6], at: [0, 0.35, 0], w: 4.5 }, { from: [3.0, 3.6, 15.5], at: [0, -0.3, 0], w: 4.9 }, { from: [-3.2, BY + 4.4, 15], at: [0, BY + 0.3, 0], w: 5 }, { from: [2.4, MY + 5.2, 13.5], at: [0, MY + 2.1, 0], w: 5.6 }],
    update(t, dt, time) {
      const e = ease(clamp(t)) * (1 - ease(clamp(t - 1))), y = ys(e); shrink = mix(shrink, want, 1 - Math.exp(-dt * 6));
      cats.forEach((c, i) => { c.m.position.y = y[i]; c.m.rotation.y = e * 0.16 * (i % 2 ? 1 : -1); });
      // The stack keeps its height: what is spent is added below the black block.
      added = leftH * (1 - shrink); more.scale.y = Math.max(0.001, added / 0.05); more.position.y = y[5] + added / 2; more.visible = added > 0.005;
      left.scale.y = shrink; left.position.y = y[5] + added + leftH * shrink / 2 + e * 3.6; left.rotation.y = e * 0.2;
      pace.position.y = y[0] - cats[0].h / 2 + 24968 / K * 1.25 + 0.08; pace.visible = e < 0.05;
      bills.forEach((b, i) => { b.m.position.y = b.y + (b.paid ? 0 : Math.sin(time * 1.3 + i) * 0.05); });
    },
  };
};

/* 2. Days: a calendar in relief. Every payment is a block standing on its day. */
CONCEPTS.days = s => {
  const col = ["#00a676", "#ff4b3e", "#2a5bff", "#ffb700", "#00b5d8"], X = d => ((d + 4) % 7 - 3) * 0.66, Z = d => (Math.floor((d + 4) / 7) - 2.3) * 0.92, H = 1 / 1700;
  const tile = new Flock(s, roundBox(0.6, 0.12, 0.86, 0.035), matte({ roughness: 0.6 }), 31 * 4);
  const T4 = d => [X(d), 0, Z(d)], one = c => [1, c, 1];
  const mini = (m, d) => { const x = (m % 2 ? 1 : -1) * 1.22, z = (m < 2 ? -1 : 1) * 1.85 + 0.1; return [x + X(d) * 0.48, 0, z + Z(d) * 0.48]; };
  const face = d => d === 19 ? "#14202b" : d < 19 ? "#ffffff" : "#eaf1f5";
  const now = [], spend = [], bill = [], mon = [];
  for (let d = 1; d <= 31; d++) { now.push({ p: T4(d), s: [1, d === 19 ? 1.5 : 1, 1], c: face(d) }); spend.push({ p: T4(d), s: [1, 0.3, 1], c: "#e4edf2" }); bill.push({ p: T4(d), s: [1, 1, 1], c: d === 19 ? "#14202b" : "#ffffff" }); mon.push({ p: mini(3, d), s: [0.48, 0.6, 0.48], c: d > 19 ? "#eaf1f5" : "#fff" }); }
  for (let m = 0; m < 3; m++) for (let d = 1; d <= 31; d++) { const k = 31 + m * 31 + d - 1, far = [X(d) * 2 + (m - 1) * 9, -0.2, Z(d) * 2 - 9]; now[k] = spend[k] = bill[k] = { p: far, s: [0, 0, 0], c: "#fff" }; mon[k] = { p: mini(m, d), s: [0.48, 0.6, 0.48], c: "#fff" }; }
  tile.layouts([now, spend, bill, mon]);
  const n = DATA.pays.length + 6, blocks = new Flock(s, roundBox(0.5, 1, 0.66, 0.03), gloss(), n + 93);
  const on = {}, inCat = [0, 0, 0, 0, 0], A = [], B = [], C = [], M = []; let extras = 0;
  const catX = i => (i - 2) * 0.94;
  const put = ([d, c, a]) => { const h = a * H, y = on[d] || 0.07, q = inCat[c]; on[d] = y + h + 0.015; inCat[c] = q + a * H + 0.02;
    A.push({ p: [X(d), y + h / 2, Z(d)], s: [1, h, 1], c: col[c] }); B.push({ p: [catX(c), q + 0.03 + a * H / 2, 0.3], s: [1.35, a * H, 1.1], c: col[c], hop: 1.6 });
    C.push({ p: [X(d), 0.08, Z(d)], s: [0.7, 0.03, 0.7], c: col[c] }); const m = mini(3, d); M.push({ p: [m[0], m[1] + 0.05 + (y + h / 2) * 0.6, m[2]], s: [0.4, h * 0.6, 0.4], c: col[c] }); };
  DATA.pays.forEach(put);
  const base = A.length; for (let i = 0; i < 6; i++) { const z = { p: [X(19), 4, Z(19)], s: [0, 0, 0], c: col[1] }; A.push(z); B.push({ ...z }); C.push({ ...z }); M.push({ ...z }); }
  const rnd = i => { const x = Math.sin(i * 91.7) * 4375.5; return x - Math.floor(x); };
  for (let m = 0; m < 3; m++) for (let d = 1; d <= 31; d++) { const q = mini(m, d), r = rnd(m * 40 + d), h = r > 0.45 ? r * r * 1.1 * DATA.months[m][1] / 41000 : 0.01, z = { p: [q[0], -0.3, q[2] - 6], s: [0, 0, 0], c: "#fff" }; A.push(z); B.push(z); C.push(z); M.push({ p: [q[0], 0.04 + h / 2, q[2]], s: [0.4, h, 0.4], c: m === 2 ? "#ff4b3e" : "#14202b" }); }
  blocks.layouts([A, B, C, M]);
  const stack = {}, bl = DATA.bills.map(([nm, a, d, paid]) => { const h = 0.25 + Math.sqrt(a) / 95, y = stack[d] || 0; stack[d] = y + h + 0.02; const m = new T.Mesh(roundBox(0.5, h, 0.5, 0.04), gloss({ color: paid ? "#14202b" : "#ff4b3e" })); m.castShadow = true; s.scene.add(m);
    s.label(2, tag(nm, rs(a), paid ? "" : `due ${d} Jan`), () => [X(d) + (nm === "EMI" ? -0.35 : nm === "Maintenance" ? 0.4 : 0), y + h + (nm === "EMI" ? 0.05 : 0.5), Z(d)], nm === "EMI" ? -1 : nm === "Maintenance" ? 1 : 0, "pill" + (paid ? "" : " hot")); return { m, h, y, d }; });
  floor(s, -0.07, "#1d4a66", 0.2);
  // Dates printed on the tiles that are still free.
  const nums = new T.Group(); for (let d = 20; d <= 31; d++) { const c = document.createElement("canvas"); c.width = c.height = 96; const g = c.getContext("2d"); g.fillStyle = "#5b7282"; g.font = "700 54px Archivo, system-ui, sans-serif"; g.textAlign = "center"; g.textBaseline = "middle"; g.fillText(d, 48, 52);
    const m = new T.Mesh(new T.PlaneGeometry(0.46, 0.46), new T.MeshBasicMaterial({ map: new T.CanvasTexture(c), transparent: true, toneMapped: false })); m.rotation.x = -Math.PI / 2; m.position.set(X(d), 0.064, Z(d)); nums.add(m); } s.scene.add(nums);
  DATA.cats.forEach(([nm, a], i) => s.label(1, tag(nm, rs(a)), [catX(i), a * H + 0.5 + [0.5, 0, 0.1, 0.45, 0][i], 0.3], 0, "plain"));
  s.label(0, tag("Today", "19 Jan"), [X(19), 0.5, Z(19)], 0, "pill dark"); s.label(0, tag("Shopping, 12 Jan", rs(3299)), [X(12), 3299 * H + 0.55, Z(12)], 0, "pill");
  DATA.months.forEach(([m, a], i) => s.label(3, tag(m, rs(a)), [(i % 2 ? 1 : -1) * 1.22, 0.1, (i < 2 ? -1 : 1) * 1.85 + 1.62], 0, "plain"));
  return {
    exposure: 0.84, ground: "#cfe3ee", fill: "#b4bcc2", sun: 2.1, sway: 0.3, sunFrom: [-7, 10, 3],
    cams: [{ from: [2.2, 10.4, 9.6], at: [0.05, 0.1, -0.1], w: 6.2 }, { from: [0.6, 4.4, 12.2], at: [0, 1.9, 0], w: 5.9 }, { from: [-2.0, 9.4, 10], at: [0, 0.4, -0.3], w: 5.9 }, { from: [0, 12.5, 7.4], at: [0, 0, -0.15], w: 5.7 }],
    spend(x) { const k = base + extras++; if (extras > 6) return; const h = 500 * H, y = 0.1 + (extras - 1) * (h + 0.015); A[k] = { p: [X(19), y + h / 2, Z(19)], s: [1, h, 1], c: col[1] }; B[k] = { p: [catX(1), inCat[1] + h / 2, 0.3], s: [1.35, h, 1.1], c: col[1] }; inCat[1] += h + 0.02; },
    update(t, dt) { tile.update(t, dt); blocks.update(t, dt); const u = clamp(1 - Math.abs(t - 2)); nums.children.forEach(m => { m.material.opacity = Math.max(clamp(1 - t * 4), clamp(1 - Math.abs(t - 2) * 4)); m.visible = m.material.opacity > 0; }); bl.forEach((b, i) => { const g = ease(clamp(u * 1.6 - i * 0.08)); b.m.visible = g > 0.01; b.m.scale.set(1, Math.max(g, 0.01), 1); b.m.position.set(X(b.d), 0.07 + (b.y + b.h / 2) * g, Z(b.d)); }); },
  };
};

/* 3. Abacus: one bead is ₹100. One row is one day. */
CONCEPTS.abacus = s => {
  const col = ["#ffd23f", "#ff5d3b", "#3fc1ff", "#ff9fb5", "#a6e34a"], R = 0.148, STEP = 0.272, ROW = 0.43;
  const prof = [[0.05, -0.8], [0.36, -0.8], [0.44, -0.76], [0.94, -0.12], [0.99, -0.04], [0.99, 0.04], [0.94, 0.12], [0.44, 0.76], [0.36, 0.8], [0.05, 0.8]].map(p => new T.Vector2(p[0], p[1]));
  const sp = prof, geo = new T.LatheGeometry(sp, 24); geo.rotateZ(Math.PI / 2); geo.scale(R * 1.12, R * 1.25, R * 1.25); geo.computeVertexNormals();
  const beads = new Flock(s, geo, gloss({ roughness: 0.22, clearcoat: 1, clearcoatRoughness: 0.08 }), 430);
  const rodG = new T.CylinderGeometry(0.028, 0.028, 1, 10); rodG.rotateZ(Math.PI / 2); const rods = new Flock(s, rodG, new T.MeshStandardMaterial({ color: "#fff", metalness: 1, roughness: 0.28 }), 24);
  const L = 4.3, rowY = (i, n, g = ROW) => ((n - 1) / 2 - i) * g - 0.75, x0 = -L / 2 + 0.2; let taken = 0;
  const off = (k, c, y) => ({ p: [7 + (k % 20) * STEP, y, 0], s: [1, 1, 1], c, hop: 0 });
  const catOf = []; DATA.cats.forEach(([, a], c) => { for (let i = 0; i < Math.round(a / 100 + (c < 1 ? 0.01 : 0)); i++) catOf.push(c); }); while (catOf.length > 263) catOf.pop();
  const make = () => {
    const A = [], B = [], C = [], D = [], gone = taken;
    for (let k = 0; k < 430; k++) {
      if (k < 167) { const per = k < 143 ? 13 : 12, i = k < 143 ? Math.floor(k / 13) : 11 + Math.floor((k - 143) / 12), j = k < 143 ? k % 13 : (k - 143) % 12, used = i === 0 && j >= 13 - gone;
        const over = Math.max(0, gone - 13), u2 = i === 1 && j >= 13 - over;
        A.push({ p: [used || u2 ? x0 + j * STEP + 4.2 : x0 + j * STEP, rowY(i, 13), 0], s: [1, 1, 1], c: i === 0 ? "#ffffff" : "#ffd23f", hop: 0 }); }
      else A.push(off(k, col[catOf[k - 167]], rowY(k % 13, 13)));
    }
    // Spending: coloured beads in full rows, a fresh row for each category.
    let row = 0; const rows = [], start = []; DATA.cats.forEach(([, a], c) => { start[c] = row; const n = catOf.filter(x => x === c).length; for (let i = 0; i < n; i += 16) { rows.push([c, Math.min(16, n - i)]); row++; } });
    const N = rows.length, gap = 0.3, yy = i => rowY(i, N, gap) - rows.slice(0, i + 1).reduce((g, r, q, all) => g + (q && all[q - 1][0] !== r[0] ? 0.16 : 0), 0) + 0.42; let k = 167;
    for (let i = 0; i < 167; i++) B.push({ p: [-8 - (i % 13) * STEP, A[i].p[1], 0], s: [1, 1, 1], c: "#ffd23f", hop: 0 });
    rows.forEach(([c, n], i) => { for (let j = 0; j < n; j++) B[k++] = { p: [x0 + j * 0.178, yy(i), 0], s: [0.65, 0.74, 0.74], c: col[c], hop: 0 }; });
    make.yy = yy; make.start = start; make.rows = rows;
    // Bills: one bead is ₹500.
    const bills = [...DATA.bills].sort((a, b) => a[3] - b[3] || b[1] - a[1]); k = 0; let r = 0; make.bill = [];
    bills.forEach(([n, a, d, paid]) => { const q = Math.max(1, Math.round(a / 500)); make.bill.push([n, a, d, paid, r]); for (let j = 0; j < q; j++) C[k++] = { p: [x0 + (j % 15) * 0.187, 2.05 - (r + Math.floor(j / 15)) * 0.365, 0], s: [0.68, 0.8, 0.8], c: paid ? "#d3ece2" : "#ff5d3b" }; r += Math.ceil(q / 15); r += 0.75; });
    for (let i = k; i < 430; i++) C[i] = { p: [-8 - (i % 20) * 0.3, (i % 17 - 8) * 0.4, 0], s: [1, 1, 1], c: col[i % 5], hop: 0 };
    // Months: one bead is ₹1,000.
    k = 0; DATA.months.forEach(([, a], m) => { const q = Math.round(a / 1000); for (let j = 0; j < q; j++) D[k++] = { p: [x0 + (j % 15) * 0.187, 2.1 - m * 1.5 - Math.floor(j / 15) * 0.325, 0], s: [0.68, 0.8, 0.8], c: m === 3 ? "#ffd23f" : m === 2 ? "#ff5d3b" : "#ffffff" }; });
    for (let i = k; i < 430; i++) D[i] = { p: [8 + (i % 20) * 0.3, (i % 17 - 8) * 0.4, 0], s: [1, 1, 1], c: col[i % 5], hop: 0 };
    beads.layouts([A, B, C, D]);
    const rod = y => ({ p: [0, y, 0], s: [L + 0.6, 1, 1], c: "#cfe2da", hop: 0 }), pad = l => { while (l.length < 24) l.push({ p: [0, -9, 0], s: [L, 0, 0], c: "#cfe2da", hop: 0 }); return l; };
    rods.layouts([pad([...Array(13)].map((_, i) => rod(rowY(i, 13)))), pad(rows.map((_, i) => rod(yy(i)))), pad([...new Set(C.slice(0, 96).map(o => o.p[1]))].map(rod)), pad([...new Set(D.slice(0, 154).map(o => o.p[1]))].map(rod))]);
  }; make();
  const wood = matte({ color: "#08382b", roughness: 0.7 }); { const m = new T.Mesh(roundBox(L + 0.68, 0.24, 0.5, 0.08), wood); m.position.set(0, 2.98, 0); m.castShadow = true; s.scene.add(m); } for (const x of [-1, 1]) { const m = new T.Mesh(roundBox(0.24, 9, 0.5, 0.08), wood); m.position.set(x * (L / 2 + 0.22), -1.5, 0); m.castShadow = true; s.scene.add(m); }
  const back = new T.Mesh(new T.PlaneGeometry(40, 40), matte({ color: "#12664f", roughness: 0.95 })); back.position.z = -0.75; back.receiveShadow = true; s.scene.add(back);
  s.label(0, "<b>Today</b>", [1.9, rowY(0, 13), 0.2], 0, "mini");
  s.label(0, "<span>One bead is ₹100.<br>One row is one day.</span>", [-2.1, rowY(12, 13) - 0.62, 0.2], 1, "note");
  DATA.cats.forEach(([n, a], c) => s.label(1, tag(n, rs(a)), () => [2.12, make.yy(make.start[c] + (make.rows.filter(r => r[0] === c).length - 1) / 2), 0.25], -1, "chip"));
  make.bill.forEach(([n, a, d, paid, r]) => s.label(2, tag(paid ? n : `${n}, ${d} Jan`, rs(a)), [2.12, 2.05 - (r + (n === "Rent" ? 1.5 : n === "EMI" ? 0.5 : 0)) * 0.365, 0.25], -1, "chip"));
  DATA.months.forEach(([n, a], m) => s.label(3, tag(n, rs(a)), [2.12, 2.1 - m * 1.5 - (Math.ceil(a / 15000) - 1) * 0.325 / 2, 0.25], -1, "chip"));
  s.label(2, "<span>One bead is ₹500 here</span>", [-2.1, -4.35, 0.2], 1, "note"); s.label(3, "<span>One bead is ₹1,000 here</span>", [-2.1, -4.0, 0.2], 1, "note");
  return {
    ground: "#12664f", fill: "#a8b8b2", soft: 1.5, sun: 1.7, sway: 0.7, sunFrom: [-5, 8, 11], shadow: 8,
    cams: [{ from: [1.6, 1.4, 18], at: [0, 0, 0], w: 5.35 }, { from: [-2, 1.2, 18], at: [0, 0, 0], w: 5.35 }, { from: [2, 1.4, 18], at: [0, 0, 0], w: 5.35 }, { from: [-1.6, 1.2, 18], at: [0, 0, 0], w: 5.35 }],
    spend(x) { taken = x / 100; make(); }, update(t, dt) { beads.update(t, dt); rods.update(t, dt); },
  };
};

/* 4. Ribbon: what is left is still on the roll. Spending has come off it. */
CONCEPTS.ribbon = s => {
  const col = ["#ff3d2e", "#ffc400", "#00c2a8", "#3d7bff", "#ff8fb1"];
  const strip = (pts, w, c, o = {}) => { // A flat band of width w along points, standing across x.
    const cv = new T.CatmullRomCurve3(pts), N = 160, pos = [], idx = []; for (let i = 0; i <= N; i++) { const p = cv.getPointAt(i / N); pos.push(p.x - w / 2, p.y, p.z, p.x + w / 2, p.y, p.z); if (i < N) { const a = i * 2; idx.push(a, a + 1, a + 2, a + 1, a + 3, a + 2); } }
    const g = new T.BufferGeometry(); g.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); g.setIndex(idx); g.computeVertexNormals();
    const m = new T.Mesh(g, new T.MeshPhysicalMaterial({ color: c, side: T.DoubleSide, roughness: 0.42, sheen: 1, sheenColor: new T.Color(c).lerp(new T.Color("#fff"), 0.5), sheenRoughness: 0.35, ...o })); m.castShadow = m.receiveShadow = true; s.scene.add(m); return m; };
  const coil = (r0, r1, w, c, turns = 9) => { const pts = []; const SEG = 64, N = turns * SEG; for (let i = 0; i <= N; i++) { const a = i / SEG * Math.PI * 2, r = mix(r0, r1, i / N); pts.push(v3(0, Math.cos(a) * r, Math.sin(a) * r)); }
    const g = new T.Group(), pos = [], idx = [], n = pts.length; pts.forEach((p, i) => { pos.push(-w / 2, p.y, p.z, w / 2, p.y, p.z); if (i < n - 1) { const a = i * 2; idx.push(a, a + 1, a + 2, a + 1, a + 3, a + 2); } });
    const b = new T.BufferGeometry(); b.setAttribute("position", new T.Float32BufferAttribute(pos, 3)); b.setIndex(idx); b.computeVertexNormals();
    const band = new T.Mesh(b, new T.MeshPhysicalMaterial({ color: c, side: T.DoubleSide, roughness: 0.4, sheen: 1, sheenRoughness: 0.3 })); band.castShadow = band.receiveShadow = true; g.add(band);
    for (const x of [-1, 1]) { const shape = new T.Shape(); shape.absarc(0, 0, r1 - (r1 - r0) / turns, 0, 7); const h = new T.Path(); h.absarc(0, 0, r0, 0, 7); shape.holes.push(h); const d = new T.Mesh(new T.ShapeGeometry(shape, 60), matte({ color: new T.Color(c).multiplyScalar(0.82), side: T.DoubleSide })); d.rotation.y = Math.PI / 2; d.position.x = x * (w / 2 - 0.015); d.receiveShadow = true; g.add(d);
      const edge = pts.filter((_, i) => i % 3 === 0).map(p => v3(x * w / 2, p.y, p.z)), e = new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(edge), edge.length, 0.011, 5), matte({ color: new T.Color(c).multiplyScalar(0.5) })); g.add(e); }
    const core = new T.Mesh(new T.CylinderGeometry(r0, r0, w + 0.16, 40, 1, true), matte({ color: "#f3f3f0", side: T.DoubleSide })); core.rotation.z = Math.PI / 2; g.add(core); s.scene.add(g); return g; };
  const W = 2.35, R = 1.45, roll = coil(0.42, R, W, "#ff3d2e", 11); roll.position.set(0, 0.55, 0); let k = 1, want = 1;
  const total = 26300; let x = -W / 2; const cats = DATA.cats.map(([n, a], i) => { const w = W * a / total, cx = x + w / 2; x += w; const to = (i - 2) * 0.88, lean = (i % 2 ? 0.5 : -0.2);
    const pts = [v3(cx, 0.55, R), v3(cx, -0.5, R + 0.08), v3(cx, -2.0, R), v3(mix(cx, to, 0.25), -3.2, 1.2), v3(to, -5.0, 0.6), v3(to, -6.6, 1.1 + lean), v3(to, -8.0, 0.5), v3(to, -8.7 - a / 5200, 1.2 + lean)];
    strip(pts, w * 0.985, col[i]); s.label(1, tag(n, rs(a)), [to, -7.15 - (i % 2) * 0.95, 1.6 + lean], 0, "chip"); return 0; });
  const BY = -18, bills = [...DATA.bills].sort((a, b) => b[3] - a[3] || b[1] - a[1]); let bx = -2.15; bills.forEach(([n, a, d, paid], i) => { const w = Math.max(0.17, 2.55 * Math.sqrt(a / 28000) * 0.52), cx = bx + w / 2; bx += w + 0.1; const drop = paid ? 5.2 : 2.9, c = paid ? "#e9ecef" : "#ff3d2e";
    const pts = [v3(cx, BY + 4.5, -0.6)]; for (let q = 0; q <= 8; q++) pts.push(v3(cx, BY + 4 - drop * q / 8, Math.sin(q * 1.1 + i) * 0.22)); if (!paid) for (let q = 1; q < 14; q++) pts.push(v3(cx, BY + 4 - drop - Math.sin(q * 0.62) * 0.42 * (1 - q / 16) - 0.1, 0.45 - Math.cos(q * 0.62) * 0.45 * (1 - q / 16)));
    strip(pts, w, c); s.label(2, tag(n, rs(a), paid ? "" : `due ${d} Jan`), [cx, BY + [3.1, 2.2, 1.3, -1.7, -0.15, -1.25, -2.35][i], 0.6], paid ? (n === "Broadband" ? -1 : 0) : 1, "chip"); });
  const bar = new T.Mesh(new T.CylinderGeometry(0.07, 0.07, 9, 20), new T.MeshStandardMaterial({ color: "#d8dde2", metalness: 1, roughness: 0.25 })); bar.rotation.z = Math.PI / 2; bar.position.set(0, BY + 4.5, -0.6); s.scene.add(bar);
  const MY = -29; DATA.months.forEach(([n, a], i) => { const r = 0.25 + Math.sqrt(a / 47600) * 0.72, g = coil(0.25, r, 1.15, i === 2 ? "#ffc400" : i === 3 ? "#ff3d2e" : "#3d7bff", 7); g.rotation.y = -0.5; g.position.set((i % 2 ? 1 : -1) * 1.15, MY + (i < 2 ? 1.5 : -1.35), 0); s.label(3, tag(n, rs(a)), [(i % 2 ? 1 : -1) * 1.15, MY + (i < 2 ? 1.5 : -1.35) - 1.38, 0.3], 0, "chip"); });
  const wall = new T.Mesh(new T.PlaneGeometry(60, 90), matte({ color: "#1b2430", roughness: 1 })); wall.position.set(0, -14, -2.6); wall.receiveShadow = true; s.scene.add(wall);
  return {
    ground: "#1b2430", fill: "#8f98a3", soft: 1.9, sun: 2.0, sway: 0.5, sunFrom: [-6, 7, 10], shadow: 8,
    cams: [{ from: [-4.6, 2.4, 12.8], at: [-0.1, -0.5, 0], w: 4.6 }, { from: [1.6, -4.0, 14.8], at: [0, -5.3, 0.6], w: 5.7 }, { from: [-1.6, BY + 2.6, 14.6], at: [0.05, BY + 2.1, 0], w: 5.9 }, { from: [1.6, MY + 1.6, 15], at: [0, MY + 0.35, 0], w: 5.3 }],
    spend(v) { want = Math.sqrt((16700 - v) / 16700); roll.turn = (roll.turn || 0) + 1.6; },
    update(t, dt, time) { k = mix(k, want, 1 - Math.exp(-dt * 5)); roll.scale.set(1, k, k); roll.position.z = R * (1 - k); roll.rotation.x = mix(roll.rotation.x, roll.turn || 0, 1 - Math.exp(-dt * 4)); },
  };
};

/* 5. Stepwell: walk down through a carved well. The pool at the bottom is what is left. */
CONCEPTS.stepwell = s => {
  const stone = "#ff8a5c", lit = "#ffb27d", deep = "#c8432f", teal = "#00b3a4", mat = c => matte({ color: c, roughness: 0.9 });
  const boxes = []; const add = (x, y, z, w, h, d, c) => boxes.push([x, y, z, w, h, d, c]);
  // Four terraces, each with the criss-cross stairs of a real stepwell.
  const tiers = 6, TH = 0.62;
  for (let i = 0; i < tiers; i++) { const r = 3.3 - i * 0.42, y = -i * TH, t = 0.42; add(0, y - TH / 2, -r - t / 2, 2 * r + 2 * t, TH, t, stone); add(-r - t / 2, y - TH / 2, 0, t, TH, 2 * r, lit); add(r + t / 2, y - TH / 2, 0, t, TH, 2 * r, deep); add(0, y - TH / 2, r + t / 2, 2 * r + 2 * t, TH, t, stone);
    const n = 3; for (let j = 0; j < n; j++) for (const dir of [-1, 1]) for (let q = 0; q < 5; q++) { const h = TH * (q + 1) / 6, along = ((j + 0.5) / n - 0.5) * 2 * (r - 0.25) + dir * (0.07 + (4 - q) * 0.085); add(along, y - TH + h / 2, -r + 0.07, 0.085, h, 0.15, q % 2 ? lit : stone); add(-r + 0.07, y - TH + h / 2, along, 0.15, h, 0.085, q % 2 ? "#ffc79a" : lit); add(r - 0.07, y - TH + h / 2, along, 0.15, h, 0.085, q % 2 ? "#d9553c" : deep); } }
  add(0, -0.15, -4.72, 30, 0.3, 2, lit); add(-9.22, -0.15, 0, 11, 0.3, 7.44, lit); add(9.22, -0.15, 0, 11, 0.3, 7.44, lit); add(0, -0.15, 5.0, 30, 0.3, 2.56, lit);
  const pav = (x, z, k = 1) => { for (const a of [-1, 1]) for (const b of [-1, 1]) add(x + a * 0.3 * k, 0.45 * k, z + b * 0.3 * k, 0.1 * k, 0.9 * k, 0.1 * k, "#fff1e2"); add(x, 0.95 * k, z, 0.95 * k, 0.12 * k, 0.95 * k, "#fff1e2"); add(x, 1.06 * k, z, 0.66 * k, 0.12 * k, 0.66 * k, teal); add(x, 1.17 * k, z, 0.36 * k, 0.12 * k, 0.36 * k, "#fff1e2"); }; pav(0, -4.4, 1.25); pav(-3.7, -4.3, 0.8); pav(3.7, -4.3, 0.8);
  const wy = l => -tiers * TH + 0.12 + 2.2 * l; let level = 0.3884, want = level;
  const pool = new T.Mesh(new T.BoxGeometry(1, 1, 1), new T.MeshPhysicalMaterial({ color: teal, roughness: 0.06, metalness: 0, clearcoat: 1, transparent: true, opacity: 0.93 })); pool.receiveShadow = true; s.scene.add(pool);
  const line = new T.Mesh(new T.BoxGeometry(1, 0.045, 0.05), mat("#fff")); s.scene.add(line);
  // The gallery: a doorway for each category, as tall as its share.
  const GY = -13, arch = (x, h, w, c) => { const o = new T.Shape(); o.moveTo(-w / 2, 0); o.lineTo(-w / 2, h - w / 2); o.quadraticCurveTo(-w / 2, h - 0.02, 0, h + 0.08); o.quadraticCurveTo(w / 2, h - 0.02, w / 2, h - w / 2); o.lineTo(w / 2, 0); return o; };
  const wall = new T.Shape(); wall.moveTo(-3.6, -0.6); wall.lineTo(3.6, -0.6); wall.lineTo(3.6, 4.3); wall.lineTo(-3.6, 4.3); const doors = [], glow = ["#ffd23f", "#00b3a4", "#ffe9d2", "#2f6bff", "#ff5a7a"];
  DATA.cats.forEach(([n, a], i) => { const x = (i - 2) * 0.9, h = 0.55 + a / 7250 * 2.5, o = arch(x, h, 0.66), pts = o.getPoints(14).map(p => new T.Vector2(p.x + x, p.y)); wall.holes.push(new T.Path(pts.slice().reverse())); const m = new T.Mesh(new T.ShapeGeometry(new T.Shape(pts)), new T.MeshBasicMaterial({ color: glow[i] })); m.position.set(0, GY, -0.95); s.scene.add(m);
    for (let q = 0; q < 3; q++) add(x, GY - 0.05 - q * 0.14, 0.3 + q * 0.2, 0.72 + q * 0.07, 0.14, 0.3, q % 2 ? lit : "#ffc79a"); s.label(1, tag(n, rs(a)), [x, GY + h + (i ? 0.45 : 0.85), 0.1], 0, "plain"); });
  const wg = new T.ExtrudeGeometry(wall, { depth: 1, bevelEnabled: false }); const wm = new T.Mesh(wg, mat(stone)); wm.position.set(0, GY, -0.95); wm.castShadow = wm.receiveShadow = true; s.scene.add(wm); add(0, GY + 4.45, -0.35, 7.4, 0.3, 1.5, lit); add(0, GY + 4.7, -0.45, 7.4, 0.2, 1.2, deep); add(0, GY - 0.9, 0, 9, 0.7, 4, lit);
  // The hall: bills are its columns. Those still due are not built yet.
  const HY = -25; add(0, HY - 2.75, 1, 14, 0.5, 7, lit); const bills = [...DATA.bills].sort((a, b) => b[1] - a[1]), spot = [[-1.9, -0.6], [-0.5, -0.6], [0.8, -0.6], [2.0, -0.6], [-1.25, 2.9], [0.2, 2.9], [1.55, 2.9]];
  bills.forEach(([n, a, d, paid], i) => { const w = 0.3 + Math.sqrt(a / 28000) * 0.75, h = 0.9 + Math.sqrt(a / 28000) * 3.2, [x, z] = spot[i], c = paid ? "#fff1e2" : teal; if (paid) { add(x, HY - 2.5 + 0.12, z, w * 1.35, 0.24, w * 1.35, deep); add(x, HY - 2.5 + h / 2, z, w, h, w, c); add(x, HY - 2.5 + h, z, w * 1.3, 0.2, w * 1.3, deep); } else for (let q = 0; q < 5; q++) add(x, HY - 2.5 + h * (q + 0.5) / 5, z, w, h / 9, w, c);
    s.label(2, tag(n, rs(a), paid ? "" : `due ${d} Jan`), [x, HY - 2.5 + h + 0.42, z], 0, "plain"); });
  // The floor: each month is a carved ziggurat.
  const MY = -37; add(0, MY - 1.7, 0, 11, 0.4, 8, lit); DATA.months.forEach(([n, a], i) => { const x = (i % 2 ? 1 : -1) * 1.15, z = i < 2 ? -2.0 : 1.7, steps = Math.round(a / 5000); for (let q = 0; q < steps; q++) { const w = 1.75 - q * 0.15; add(x, MY - 1.5 + (q + 0.5) * 0.2, z, w, 0.2, w, i === 3 ? (q % 2 ? "#00cdbb" : teal) : q % 2 ? "#fff1e2" : i === 2 ? deep : stone); } s.label(3, tag(n, rs(a)), [x, MY - 1.5 + steps * 0.2 + 0.4, z], 0, "plain"); });
  const inst = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), matte({ roughness: 0.92 }), boxes.length), o = new T.Object3D(), c = new T.Color(); inst.castShadow = inst.receiveShadow = true; inst.frustumCulled = false; boxes.forEach((b, i) => { o.position.set(b[0], b[1], b[2]); o.scale.set(b[3], b[4], b[5]); o.updateMatrix(); inst.setMatrixAt(i, o.matrix); inst.setColorAt(i, c.set(b[6])); }); s.scene.add(inst);
  s.label(0, tag("Steady pace", rs(18032)), () => [0, line.position.y + 0.45, line.position.z], 0, "plain");
  return {
    exposure: 0.74, ground: "#ffcf9f", fill: "#b9a79c", soft: 0.7, under: "#e08a6a", sun: 1.55, sunColour: "#ffeedd", sway: 0.6, sunFrom: [7, 10, 5], shadow: 8, spend(x) { want = (16700 - x) / 43000; },
    cams: [{ from: [0.8, 21, 15.5], at: [0, -1.2, -0.9], fov: 25, w: 8.6 }, { from: [1.8, GY + 3.4, 17], at: [0, GY + 2.2, 0], fov: 25, w: 5.5 }, { from: [-1.4, HY + 7.5, 17], at: [0, HY - 0.7, 0.6], fov: 25, w: 6.1 }, { from: [1.0, MY + 11, 14], at: [0, MY - 0.2, -0.1], fov: 25, w: 5.7 }],
    update(t, dt, time) { level = mix(level, want, 1 - Math.exp(-dt * 4)); const at = l => { const y = wy(l); return [y, 2 * (3.3 - 0.42 * clamp(Math.floor(-y / TH + 1e-4), 0, 5))]; }; const [y, w] = at(level), b = -tiers * TH - 0.1; pool.scale.set(w, y - b, w); pool.position.y = (y + b) / 2 + 0.006 * Math.sin(time); const [py, pw] = at(0.4194); line.position.set(0, py + 0.03, -pw / 2 + 0.2); line.scale.x = pw - 0.1; },
  };
};
