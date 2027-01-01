// Shared by all five prototypes: one small 3D stage per phone, four layers, labels that follow objects.
const T = THREE;
const DATA = {
  cats: [["Groceries", 7250], ["Food delivery", 6840], ["Shopping", 5400], ["Transport", 3910], ["Eating out", 2900]],
  // [day, category index, rupees]
  pays: [[3,0,2450],[6,0,640],[8,0,310],[11,0,1980],[15,0,720],[17,0,1150],[2,1,720],[4,1,940],[7,1,1180],[9,1,860],[13,1,1420],[16,1,640],[18,1,1080],
    [9,2,1402],[12,2,3299],[16,2,699],[2,3,1000],[5,3,385],[10,3,465],[14,3,1500],[17,3,560],[4,4,420],[9,4,1650],[11,4,330],[18,4,500]],
  // [name, rupees, due day, paid]
  bills: [["Rent", 28000, 1, 1], ["EMI", 9500, 5, 1], ["Insurance", 3500, 25, 0], ["Maintenance", 3000, 5, 1], ["Electricity", 2300, 22, 0], ["Broadband", 1000, 10, 1], ["Mobile", 700, 28, 0]],
  months: [["Oct", 41200], ["Nov", 38900], ["Dec", 47600], ["Jan", 26300]],
};
const rs = n => "₹" + Math.round(n).toLocaleString("en-IN");
const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
const mix = (a, b, t) => a + (b - a) * t;
const ease = t => t * t * (3 - 2 * t);
const v3 = (x, y, z) => new T.Vector3(x, y, z);
const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;

function roundBox(w, h, d, r = 0.06) {
  r = Math.min(r, h / 2.01, w / 2.01, d / 2.01);
  const s = new T.Shape(), c = Math.min(0.14, w / 3, d / 3), x = w / 2 - r, y = d / 2 - r;
  s.moveTo(-x + c, -y); s.lineTo(x - c, -y); s.quadraticCurveTo(x, -y, x, -y + c); s.lineTo(x, y - c); s.quadraticCurveTo(x, y, x - c, y);
  s.lineTo(-x + c, y); s.quadraticCurveTo(-x, y, -x, y - c); s.lineTo(-x, -y + c); s.quadraticCurveTo(-x, -y, -x + c, -y);
  const g = new T.ExtrudeGeometry(s, { depth: Math.max(0.001, h - 2 * r), bevelThickness: r, bevelSize: r, bevelSegments: 4, curveSegments: 6 });
  g.translate(0, 0, r - h / 2); g.rotateX(-Math.PI / 2); return g;
}

/** Many copies of one shape that glide between layouts. A layout is a list of {p, s, r, c}. */
class Flock {
  constructor(stage, geo, mat, n) {
    this.m = new T.InstancedMesh(geo, mat, n); this.m.castShadow = this.m.receiveShadow = true; this.m.frustumCulled = false;
    this.n = n; this.now = []; this.o = new T.Object3D(); this.c = new T.Color(); stage.scene.add(this.m);
  }
  layouts(list) { this.l = list; }
  update(t, dt) {
    const i = Math.min(2, Math.floor(t)), f = t - i, A = this.l[i], B = this.l[i + 1];
    for (let k = 0; k < this.n; k++) {
      const a = A[k] || Flock.none(B[k]), b = B[k] || Flock.none(a), g = ease(clamp(f * 1.5 - 0.5 * ((k * 0.618) % 1)));
      const want = [0, 1, 2].map(j => mix(a.p[j], b.p[j], g)).concat([0, 1, 2].map(j => mix(a.s[j], b.s[j], g)), mix(a.r || 0, b.r || 0, g));
      want[1] += (b.hop ?? 0.5) * Math.sin(Math.PI * g) * (a === b ? 0 : 1);
      const old = this.now[k], q = old && !calm ? 1 - Math.exp(-dt * (9 + 5 * ((k * 0.37) % 1))) : 1;
      const w = this.now[k] = old ? old.map((x, j) => mix(x, want[j], q)) : want;
      this.o.position.set(w[0], w[1], w[2]); this.o.scale.set(Math.max(1e-4, w[3]), Math.max(1e-4, w[4]), Math.max(1e-4, w[5])); this.o.rotation.set(0, w[6], 0);
      this.o.updateMatrix(); this.m.setMatrixAt(k, this.o.matrix);
      this.m.setColorAt(k, this.c.set(a.c).lerp(Flock.tmp.set(b.c), g));
    }
    this.m.instanceMatrix.needsUpdate = true; this.m.instanceColor.needsUpdate = true;
  }
  static none(o) { return { p: o ? o.p : [0, 0, 0], s: [0, 0, 0], r: o && o.r, c: o ? o.c : "#000" }; }
}
Flock.tmp = new T.Color();

const HEAD = x => [
  [rs(16700 - x), "left for 13 days", `${rs(Math.floor((16700 - x) / 13))} a day · ${rs(1332 + x)} behind pace`],
  [rs(26300 + x), `spent of ${rs(43000)}`, x ? `${rs(x)} not sorted yet` : ""],
  [rs(6500), "still due", `${rs(41500)} already paid`],
  [rs(41200), "is your usual month", "January has 13 days to go"],
];
const LAYERS = ["Now", "Spending", "Bills", "Months"];

// Every phone shares one renderer and copies its picture out, because phones allow only a few at once.
let shared = null;
const renderer = () => { if (shared) return shared; const r = shared = new T.WebGLRenderer({ antialias: true });
  r.shadowMap.enabled = true; r.shadowMap.type = T.PCFSoftShadowMap; r.toneMapping = T.LinearToneMapping; r.localClippingEnabled = true; return r; };

class Stage {
  constructor(el, make) {
    this.el = el; this.t = this.to = 0; this.extra = 0; this.labels = [];
    el.innerHTML = `<canvas aria-hidden="true"></canvas><div class="labels"></div><div class="head" aria-live="polite"><b></b><span></span><small></small></div>
      <div class="tabs" role="tablist">${LAYERS.map((l, i) => `<button role="tab" data-i="${i}">${l}</button>`).join("")}</div>
      <button class="pay">Spend ₹500</button>`;
    this.r = renderer(); this.cv = el.querySelector("canvas"); this.pen = this.cv.getContext("2d");
    this.scene = new T.Scene(); this.cam = new T.PerspectiveCamera(30, 0.5, 0.1, 200);
    this.def = make(this);
    this.scene.background = new T.Color(this.def.ground); if (this.def.fog) this.scene.fog = new T.Fog(this.def.ground, ...this.def.fog);
    this.room(this.def.room || 1);
    const sun = this.sun = new T.DirectionalLight(this.def.sunColour || "#fff", this.def.sun ?? 2.2); sun.castShadow = true; this.scene.add(new T.HemisphereLight("#ffffff", this.def.under || "#c9ccd0", this.def.soft ?? 0.5));
    const k = this.def.shadow || 9; Object.assign(sun.shadow.camera, { left: -k, right: k, top: k, bottom: -k, near: 1, far: 60 });
    sun.shadow.mapSize.set(2048, 2048); sun.shadow.normalBias = 0.03; sun.shadow.radius = 5; this.scene.add(sun, sun.target);
    el.querySelectorAll("[data-i]").forEach(b => b.onclick = () => this.go(+b.dataset.i));
    el.querySelector(".pay").onclick = () => { if (this.extra < 3000) { this.extra += 500; this.def.spend?.(this.extra); this.go(0); this.head(0, true); } };
    let x0 = null, t0 = 0;
    el.addEventListener("pointerdown", e => { if (e.target.closest("button")) return; x0 = e.clientX; t0 = this.t; el.setPointerCapture(e.pointerId); });
    el.addEventListener("pointermove", e => { if (x0 !== null) this.to = clamp(t0 + (x0 - e.clientX) / (el.clientWidth * 0.8), 0, 3); });
    const up = e => { if (x0 === null) return; const d = x0 - e.clientX; x0 = null; this.go(clamp(Math.abs(d) > 30 ? Math.round(t0) + Math.sign(d) : Math.round(t0), 0, 3)); };
    el.addEventListener("pointerup", up); el.addEventListener("pointercancel", up);
    const size = new ResizeObserver(() => this.size()); size.observe(el); this.size();
    this.head(0); this.seen = false; this.last = 0;
    const eye = new IntersectionObserver(es => { this.seen = es[0].isIntersecting; if (this.seen) requestAnimationFrame(n => this.frame(n)); }, { rootMargin: "80px" }); eye.observe(el);
  }
  go(i) { this.to = i; }
  size() {
    const w = this.el.clientWidth, h = this.el.clientHeight; this.w = w; this.h = h;
    const q = Math.min(2, devicePixelRatio); this.cv.width = Math.round(w * q); this.cv.height = Math.round(h * q); this.cam.aspect = w / h; this.cam.updateProjectionMatrix();
  }
  /** Soft panels of light around the scene, for reflections. */
  room(power) {
    const s = new T.Scene(), box = new T.BoxGeometry(1, 1, 1);
    const add = (p, z, c, i) => { const m = new T.Mesh(box, new T.MeshBasicMaterial({ color: new T.Color(c).multiplyScalar(i) })); m.position.set(...p); m.scale.set(...z); s.add(m); };
    const sky = new T.Mesh(box, new T.MeshBasicMaterial({ color: new T.Color(this.def.fill || "#b9c2c8").multiplyScalar(0.62), side: T.BackSide })); sky.scale.set(30, 30, 30); s.add(sky);
    add([0, 13, 0], [12, 0.2, 9], "#ffffff", 7 * power); add([-13, 4, 4], [0.2, 9, 5], "#ffffff", 4 * power); add([12, 2, 8], [0.2, 5, 4], "#ffffff", 2 * power);
    const pm = new T.PMREMGenerator(this.r); this.scene.environment = pm.fromScene(s, 0.02).texture; pm.dispose();
  }
  /** A label tied to a 3D point. side: -1 left of it, 0 centred, 1 right of it. */
  label(layer, html, at, side = 0, cls = "") {
    const d = document.createElement("div"); d.className = "label " + cls; d.innerHTML = html; this.el.querySelector(".labels").append(d); this.labels.push({ layer, d, at, side });
    return d;
  }
  head(i, force) {
    if (this.hi === i && !force) return; this.hi = i;
    const h = HEAD(this.extra)[i], el = this.el.querySelector(".head"); ["b", "span", "small"].forEach((q, k) => el.querySelector(q).textContent = h[k]);
    this.el.querySelectorAll("[data-i]").forEach((b, k) => b.setAttribute("aria-selected", k === i));
  }
  frame(now) {
    if (!this.seen) return;
    const dt = Math.min(0.05, (now - this.last) / 1000 || 0.016); this.last = now;
    this.t = calm ? this.to : mix(this.t, this.to, 1 - Math.exp(-dt * 5.5)); if (Math.abs(this.t - this.to) < 0.0005) this.t = this.to;
    this.draw(now / 1000, dt); requestAnimationFrame(n => this.frame(n));
  }
  draw(time, dt) {
    const t = this.t, i = Math.min(2, Math.floor(t)), g = ease(t - i), a = this.def.cams[i], b = this.def.cams[i + 1];
    const sway = calm ? 0 : Math.sin(time * 0.35) * (this.def.sway ?? 0.25);
    const at = a.at.map((x, k) => mix(x, b.at[k], g)), aim = a.from.map((x, k) => mix(x - a.at[k], b.from[k] - b.at[k], g)), wide = mix(a.w, b.w, g);
    this.cam.fov = mix(a.fov || 30, b.fov || 30, g); this.cam.updateProjectionMatrix();
    // Stand back just far enough for the wanted width to fill the phone.
    const dir = v3(aim[0], aim[1], aim[2]).normalize().multiplyScalar(wide / (2 * Math.tan(this.cam.fov * Math.PI / 360) * this.cam.aspect));
    this.cam.position.set(at[0] + dir.x + sway, at[1] + dir.y, at[2] + dir.z); this.cam.lookAt(...at);
    const sd = this.def.sunFrom || [-6, 12, 8]; this.sun.position.set(at[0] + sd[0], at[1] + sd[1], at[2] + sd[2]); this.sun.target.position.set(...at);
    this.def.update(t, dt, calm ? 0 : time); this.head(Math.round(t)); this.el.classList.toggle("deep", t > 0.3);
    const { width, height } = this.cv, c = this.r.domElement; if (!width) return; if (c.width !== width || c.height !== height) { this.r.setPixelRatio(1); this.r.setSize(width, height, false); }
    this.r.toneMappingExposure = this.def.exposure || 0.95; this.r.render(this.scene, this.cam); this.pen.drawImage(c, 0, 0);
    const p = v3(), boxes = [], top = this.h * (this.def.top || 0.225), low = this.h - 84;
    for (const l of this.labels) {
      const o = clamp(1 - Math.abs(t - l.layer) * 3.2); l.d.style.opacity = o; l.d.style.visibility = o ? "visible" : "hidden"; if (!o) continue;
      p.set(...(typeof l.at === "function" ? l.at() : l.at)).project(this.cam);
      const w = l.d.offsetWidth, x = (p.x + 1) / 2 * this.w + (l.side < 0 ? -w : l.side > 0 ? 0 : -w / 2);
      const h = l.d.offsetHeight; boxes.push({ l, w, h, x: clamp(x, 10, this.w - w - 10), y: clamp((1 - p.y) / 2 * this.h - h / 2, top, low - h) });
    }
    // Lift labels until none touch. If that runs into the heading, push the rest down instead.
    const hit = (a, b) => a.l.layer === b.l.layer && a.x < b.x + b.w + 4 && b.x < a.x + a.w + 4 && a.y < b.y + b.h + 4 && b.y < a.y + a.h + 4;
    const settle = (list, move) => list.forEach((b, i) => { for (let q = 0; q < 9; q++) { const a = list.slice(0, i).find(a => hit(a, b)); if (!a) break; move(a, b); } });
    settle(boxes.sort((a, b) => b.y - a.y), (a, b) => { b.y = a.y - b.h - 4.5; });
    for (const b of boxes) b.y = Math.max(b.y, top);
    settle(boxes.sort((a, b) => a.y - b.y), (a, b) => { b.y = a.y + a.h + 4.5; });
    for (const b of boxes) b.l.d.style.transform = `translate(${b.x.toFixed(1)}px,${b.y.toFixed(1)}px)`;
  }
}
const tag = (n, a, more = "") => `<i>${n}</i><b>${a}</b>${more ? `<small>${more}</small>` : ""}`;
const gloss = (o = {}) => new T.MeshPhysicalMaterial({ roughness: 0.32, metalness: 0, clearcoat: 0.6, clearcoatRoughness: 0.25, ...o });
const matte = (o = {}) => new T.MeshStandardMaterial({ roughness: 0.85, metalness: 0, ...o });
function floor(stage, y, colour, opacity = 0.16) {
  const m = new T.Mesh(new T.PlaneGeometry(80, 80), new T.ShadowMaterial({ opacity, color: colour })); m.rotation.x = -Math.PI / 2; m.position.y = y; m.receiveShadow = true; stage.scene.add(m);
}
