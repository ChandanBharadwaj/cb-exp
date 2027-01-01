// Fluid motion for the plain part of the screen. Every move starts from where things are now, so it can be interrupted.
const calm = matchMedia("(prefers-reduced-motion: reduce)").matches, TABS = ["home", "spending", "bills", "payments"];
/** A real spring written as a CSS easing. ratio 1 never overshoots. */
function spring(ratio, speed = 8) {
  const at = t => { const w = speed, e = Math.exp(-ratio * w * t); if (ratio >= 1) return 1 - e * (1 + w * t); const d = w * Math.sqrt(1 - ratio * ratio); return 1 - e * (Math.cos(d * t) + ratio * w / d * Math.sin(d * t)); };
  const css = `linear(${Array.from({ length: 41 }, (_, i) => i === 40 ? 1 : +at(i / 40).toFixed(4)).join(",")})`; return CSS.supports("transition-timing-function", css) ? css : "cubic-bezier(.2,.8,.2,1)";
}
const GLIDE = spring(1, 9), BOUNCE = spring(0.72, 9); document.documentElement.style.setProperty("--glide", GLIDE); document.documentElement.style.setProperty("--spring", BOUNCE);
const play = (el, frames, ms, easing = GLIDE, delay = 0) => calm ? null : el.animate(frames, { duration: ms, easing, delay, fill: "backwards" });

/** The main number runs on a spring too, so a new target never makes it jump back. */
let num = null, goal = 0, pace = 0, rolling = false;
function roll(n) {
  goal = n; const out = document.querySelector("#sum b"), show = () => out.textContent = rs(num); if (num === null || calm) { num = n; return show(); } if (rolling) return; rolling = true; let last = performance.now();
  const step = now => { let t = Math.min(0.1, (now - last) / 1000); last = now; for (; t > 0; t -= 1 / 240) { const h = Math.min(t, 1 / 240); pace += ((goal - num) * 210 - pace * 29) * h; num += pace * h; } if (Math.abs(goal - num) < 0.5 && Math.abs(pace) < 20) { num = goal; pace = 0; rolling = false; } show(); if (rolling) requestAnimationFrame(step); }; requestAnimationFrame(step);
}

/** An inert copy of something that is leaving, kept in place while it fades. */
function ghostOf(el, cls) {
  const app = document.querySelector("#app"), a = app.getBoundingClientRect(), b = el.getBoundingClientRect(), g = el.cloneNode(true); g.removeAttribute("id"); g.classList.add(cls); g.inert = true; g.setAttribute("aria-hidden", "true");
  for (const x of [g, ...g.querySelectorAll("*")]) { x.removeAttribute("id"); for (const k of Object.keys(x.dataset)) delete x.dataset[k]; }
  Object.assign(g.style, { left: b.left - a.left - app.clientLeft + "px", top: b.top - a.top - app.clientTop + "px", width: b.width + "px", height: b.height + "px", transform: "none" }); app.insertBefore(g, document.querySelector("nav")); return g;
}
const keyed = () => { const seen = {}, map = new Map(); for (const el of document.querySelectorAll("#view > :not(#list), #list > *")) { const k = el.dataset.pay ? "p" + el.dataset.pay : el.id || el.className + "|" + (el.classList.contains("day") ? el.textContent : (el.querySelector("b")?.textContent ?? el.textContent).replace(/[\d,₹]/g, "")), n = seen[k] = (seen[k] || 0) + 1; map.set(k + "#" + n, el); } return map; };
/** Call before changing a list, then call the result. Rows travel to their new places; others fade in or out. */
function glide() {
  if (calm) return () => {}; const view = document.querySelector("#view"), box = view.getBoundingClientRect(), seen = r => r.bottom > box.top && r.top < box.bottom, old = new Map([...keyed()].map(([k, el]) => [k, { el, r: el.getBoundingClientRect() }])), copies = new Map();
  for (const [k, { el, r }] of old) if (r.height && r.top >= box.top && r.top < box.bottom && k !== "say#1") copies.set(k, () => ghostOf(el, "gone")); const made = new Map([...copies].map(([k, f]) => [k, f()]));
  return () => { const now = keyed(); for (const [k, g] of made) { if (now.has(k)) g.remove(); else play(g, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "scale(.96)" }], 200).onfinish = () => g.remove(); }
    for (const [k, el] of now) { const r = el.getBoundingClientRect(), was = old.get(k); if (was && (seen(r) || seen(was.r))) { const dy = was.r.top - r.top; if (Math.abs(dy) > 0.5) { const a = play(el, [{ transform: `translateY(${dy}px)` }, { transform: "none" }], 520); if (Math.abs(dy) > 90 && el.classList.contains("row")) { Object.assign(el.style, { position: "relative", zIndex: 1, background: "var(--bg)" }); a.onfinish = () => Object.assign(el.style, { position: "", zIndex: "", background: "" }); } } } else if (!was && seen(r)) play(el, [{ opacity: 0, transform: "translateY(14px)" }, { opacity: 1, transform: "none" }], 380, GLIDE, 60); } };
}
/** One page pushes the other out, carrying on from wherever a finger left it. */
let pulled = 0, peek = null;
function showPeek(view, dx) {
  const dir = dx < 0 ? 1 : -1, next = TABS[TABS.indexOf(ui.tab) + dir]; if (peek && peek.dir !== dir) { peek.g.remove(); peek = null; } if (!next) return;
  if (!peek) { const b = view.getBoundingClientRect(), g = peekAt(next); g.className = "leaving"; g.inert = true; g.setAttribute("aria-hidden", "true"); g.querySelectorAll("[id]").forEach(x => x.classList.add(x.id) || x.removeAttribute("id")); Object.assign(g.style, { left: 0, width: b.width + "px", top: view.offsetTop + "px", height: b.height + "px" }); view.parentNode.insertBefore(g, document.querySelector("nav")); peek = { g, dir }; }
  peek.g.style.transform = `translateX(${dir * view.clientWidth + dx}px)`;
}
function turnPage(dir) {
  const view = document.querySelector("#view"); document.querySelectorAll(".leaving,.gone").forEach(x => x.remove()); view.getAnimations().forEach(a => a.cancel()); peek = null; const from = pulled; pulled = 0; view.style.transform = ""; if (calm) return () => {};
  const w = view.clientWidth, top = view.scrollTop, g = ghostOf(view, "leaving"); g.scrollTop = top; play(g, [{ transform: `translateX(${from}px)` }, { transform: `translateX(${-dir * w}px)` }], 460).onfinish = () => g.remove();
  return () => { play(view, [{ transform: `translateX(${dir * w + from}px)` }, { transform: "none" }], 460); [...view.children].slice(0, 9).forEach((el, i) => play(el, [{ transform: `translateX(${dir * (10 + i * 9)}px)` }, { transform: "none" }], 620)); };
}
/** Pages follow a sideways swipe. Panels follow a pull down. */
function followFinger() {
  const view = document.querySelector("#view"), sheet = document.querySelector("#sheet"); let s = null; const speed = e => { const t = Math.max(1, e.timeStamp - s.t); if (t > 8) { s.v = (s.axis === "x" ? e.clientX - s.px : e.clientY - s.py) / t; s.px = e.clientX; s.py = e.clientY; s.t = e.timeStamp; } };
  const start = (axis, el) => e => { if (e.button || axis === "x" && e.target.closest("input")) return; s = { axis, el, id: e.pointerId, x: e.clientX, y: e.clientY, px: e.clientX, py: e.clientY, t: e.timeStamp, v: 0, on: false }; };
  const move = e => { if (!s || e.pointerId !== s.id) return; const dx = e.clientX - s.x, dy = e.clientY - s.y; if (!s.on) { const main = s.axis === "x" ? dx : dy, side = s.axis === "x" ? dy : dx; if (Math.abs(main) < 9 || Math.abs(main) < Math.abs(side) * 1.3) return; s.on = true; s.el.setPointerCapture(s.id); s.el.getAnimations().forEach(a => a.cancel()); if (s.axis === "y") sheet.classList.add("held"); } speed(e);
    if (s.axis === "x") { const i = TABS.indexOf(ui.tab), edge = dx > 0 ? i === 0 : i === TABS.length - 1; pulled = edge ? dx * 0.25 : dx; view.style.transform = `translateX(${pulled}px)`; showPeek(view, pulled); } else sheet.style.transform = `translateY(${dy > 0 ? dy : dy * 0.06}px)`; };
  const end = e => { if (!s || e.pointerId !== s.id) return; const g = s, far = g.axis === "x" ? e.clientX - g.x : e.clientY - g.y; s = null; if (!g.on) return; const quit = e.type === "pointercancel", fling = e.timeStamp - g.t < 90 ? g.v : 0;
    if (g.axis === "y") { sheet.classList.remove("held"); void sheet.offsetWidth; sheet.style.transform = ""; if (!quit && far > 0 && (far > 130 || fling > 0.5)) close(); return; }
    const next = TABS[TABS.indexOf(ui.tab) + (far < 0 ? 1 : -1)]; if (!quit && next && (Math.abs(far) > view.clientWidth * 0.3 || Math.abs(fling) > 0.4 && fling * far > 0)) go(next); else { const x = pulled; pulled = 0; if (peek) { const { g: p, dir } = peek, w = dir * view.clientWidth; peek = null; const a = play(p, [{ transform: `translateX(${w + x}px)` }, { transform: `translateX(${w}px)` }], 420); if (a) a.onfinish = () => p.remove(); else p.remove(); } view.style.transform = ""; play(view, [{ transform: `translateX(${x}px)` }, { transform: "none" }], 420); } };
  view.addEventListener("pointerdown", start("x", view)); sheet.addEventListener("pointerdown", e => { if (e.target.closest(".top")) start("y", sheet)(e); }); for (const el of [view, sheet]) { el.addEventListener("pointermove", move); el.addEventListener("pointerup", end); el.addEventListener("pointercancel", end); }
}
