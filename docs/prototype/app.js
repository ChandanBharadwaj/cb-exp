// Kere prototype: money rules, screens and controls. The ink at the top lives in ink.js and is optional.
const $ = q => document.querySelector(q), TODAY = 19, DAYS = 31, LEFT = DAYS - TODAY + 1, DONE = TODAY - 1;
const COLOURS = { Groceries: "#00a76a", "Food delivery": "#ff3d1f", Shopping: "#2436ff", Transport: "#ffb300", "Eating out": "#ff5fa2", Health: "#00a8c6", Entertainment: "#96501f", Other: "#6b7487" };
const P = (day, payee, cat, amt, i) => ({ id: i + 1, day, payee, cat, amt });
let S = {
  income: 120000, savings: 25000, festival: 4000, back: 0, asked: false, plans: {}, next: 26,
  bills: [["Rent", 28000, 1, 1], ["EMI", 9500, 5, 1], ["Maintenance", 3000, 5, 1], ["Broadband", 1000, 10, 1], ["Electricity", 2300, 22, 0], ["Insurance", 3500, 25, 0], ["Mobile", 700, 28, 0]].map(([name, amt, day, paid]) => ({ name, amt, day, paid: !!paid })),
  pays: [[3, "BigBasket", "Groceries", 2450], [6, "Ramesh Kirana", "Groceries", 640], [8, "Nandini", "Groceries", 310], [11, "BigBasket", "Groceries", 1980], [15, "Ramesh Kirana", "Groceries", 720], [17, "Blinkit", "Groceries", 1150],
    [2, "Swiggy", "Food delivery", 720], [4, "Zomato", "Food delivery", 940], [7, "Swiggy", "Food delivery", 1180], [9, "Zomato", "Food delivery", 860], [13, "Swiggy", "Food delivery", 1420], [16, "Zomato", "Food delivery", 640], [18, "Swiggy", "Food delivery", 1080],
    [9, "Amazon", "Shopping", 1402], [12, "Myntra", "Shopping", 3299], [16, "Decathlon", "Shopping", 699], [2, "Namma Metro", "Transport", 1000], [5, "Uber", "Transport", 385], [10, "Uber", "Transport", 465], [14, "HP Petrol", "Transport", 1500], [17, "Uber", "Transport", 560],
    [4, "Vidyarthi Bhavan", "Eating out", 420], [9, "Toit", "Eating out", 1650], [11, "Third Wave Coffee", "Eating out", 330], [18, "Truffles", "Eating out", 500]].map((a, i) => P(...a, i)),
};
const rs = n => "₹" + Math.round(Math.abs(n)).toLocaleString("en-IN"), sum = a => a.reduce((t, x) => t + x.amt, 0), esc = t => t.replace(/[&<>"]/g, c => `&#${c.charCodeAt(0)};`);
/** The rules of spec section 4. Today's payments change what is left, but not the daily figure or the estimate. */
function month() {
  const pool = S.income - S.savings - S.festival - sum(S.bills), before = S.pays.filter(p => p.day < TODAY), spentToday = sum(S.pays.filter(p => p.day === TODAY)), start = pool - sum(before), rest = a => Math.round(sum(a) * LEFT / DONE);
  const names = [...new Set(S.pays.map(p => p.cat))], cats = names.map(name => { const all = S.pays.filter(p => p.cat === name); return { name, spent: sum(all), rest: rest(all.filter(p => p.day < TODAY)), count: all.length }; }).sort((a, b) => b.spent - a.spent);
  const saved = cats.reduce((t, c) => t + Math.round(c.rest * (S.plans[c.name] || 0) / 100), 0);
  return { pool, spent: sum(S.pays) - S.back, left: start - spentToday + S.back, perDay: Math.max(0, Math.floor(start / LEFT)), today: Math.max(0, Math.floor(start / LEFT)) - spentToday, gap: Math.round(pool * LEFT / DAYS) - start, end: start - rest(before) + saved, base: start - rest(before), cats };
}
const ui = { tab: "home", find: "", cat: null, sheet: null, ghost: 0, day: null, lit: null };
const endText = n => n < 0 ? `${rs(n)} short` : `${rs(n)} left`, when = d => d === TODAY ? "Today" : d === TODAY - 1 ? "Yesterday" : `${d} January`, dot = (c, k = 0.55) => `<svg class="dot" viewBox="-16 -16 32 32" aria-hidden="true"><path transform="rotate(${c.length * 41}) scale(${k.toFixed(3)})" fill="${COLOURS[c]}" d="M1-15C9-15 16-8 15 1C14 9 9 14 1 15C-7 16-15 10-15 1C-15-6-9-14 1-15Z"/></svg>`, chev = '<span class="chev" aria-hidden="true">›</span>';
const slider = a => `<div class="flow"><svg aria-hidden="true"><path/><path/></svg><input type="range" ${a}></div>`;
const payRow = p => `<button class="row" data-pay="${p.id}">${dot(p.cat)}<span><b>${esc(p.payee)}</b><small>${p.cat}</small></span><span class="amt">${rs(p.amt)}</span></button>`;
const latest = () => [...S.pays].sort((a, b) => b.day - a.day || b.id - a.id);

const VIEWS = {
  home(m) {
    const due = S.bills.filter(b => !b.paid), plan = Object.values(S.plans).some(Boolean);
    return `<h2 style="margin-top:16px"><label for="can">Can I spend it?</label></h2><div class="ask"><span>₹</span><input id="can" inputmode="numeric" autocomplete="off" maxlength="7" placeholder="0"></div>${slider('id="slide" min="0" step="50" value="0" aria-label="Amount to check" max="' + Math.max(0, Math.floor(m.left / 50) * 50) + '"')}<p class="say" id="say" aria-live="polite"></p>
    ${S.asked ? "" : `<h2>₹1,200 from Ravi. What is it?</h2><p class="hint">It came in today. Your answer changes what is left.</p><div class="opts">${["Paid back", "Extra income", "Refund", "Own transfer"].map(a => `<button data-answer="${a}">${a}</button>`).join("")}</div>`}
    <h2>${m.end < 0 ? `You may end ${rs(m.end)} short` : `You may end with ${rs(m.end)} left`}</h2><p class="hint">${plan ? "An estimate, if you keep to your plan." : "An estimate, if the rest of January goes like it has so far."}</p><button class="link" data-cat="${m.cats.find(c => c.name === "Food delivery") ? "Food delivery" : m.cats[0].name}">${plan ? "Change the plan" : "See what would help"}</button>
    <h2>${due.length ? "Bills coming up" : "No more bills this month"}</h2>${due.slice(0, 2).map(b => `<button class="row" data-tab="bills"><span><b>${b.name}</b><small>${b.day} January</small></span><span class="amt">${rs(b.amt)}</span>${chev}</button>`).join("")}${due.length > 2 ? `<button class="link" data-tab="bills">See all ${due.length}</button>` : ""}
    <h2>Latest payments</h2>${latest().slice(0, 3).map(payRow).join("")}<button class="link" data-tab="payments">See all payments</button><p class="hint" style="margin-top:12px">This is a made-up month.</p>`;
  },
  spending: m => `<h2 style="margin-top:16px">Where it went</h2><p class="hint">Tap one to see its payments or plan a cut.</p>${m.cats.map(c => `<button class="row" data-cat="${c.name}">${dot(c.name, Math.max(0.2, Math.sqrt(c.spent / m.cats[0].spent)))}<span><b>${c.name}</b><small>${S.plans[c.name] ? `Plan: ${rs(c.rest * (1 - S.plans[c.name] / 100))} more at most` : `${c.count} payment${c.count > 1 ? "s" : ""}`}</small></span><span class="amt">${rs(c.spent)}</span>${chev}</button>`).join("")}${S.back ? `<div class="row"><span><b>Money back</b><small>Takes ${rs(S.back)} off your spending</small></span><span class="amt">${rs(S.back)}</span></div>` : ""}`,
  bills() {
    const due = S.bills.filter(b => !b.paid), paid = S.bills.filter(b => b.paid), row = b => `<div class="row"><span><b>${b.name}</b><small>${b.paid ? "Paid" : `${b.day} Jan, in ${b.day - TODAY} days`}</small></span><span class="amt">${rs(b.amt)}</span>${b.paid ? "" : `<button class="side" data-paid="${b.name}" aria-label="Mark ${b.name} as paid">Mark paid</button>`}</div>`;
    return `<h2 style="margin-top:16px">${due.length ? "Still due" : "Everything is paid"}</h2><p class="hint">This money is already kept aside, so paying a bill does not change what is left.</p>${due.map(row).join("")}
    <h2>Ugadi, 7 April</h2><div class="bar"><svg viewBox="0 0 300 30" preserveAspectRatio="none" aria-hidden="true"><path d="M0 0H95C95 8 103 9 103 15S95 23 97 30H0Z" fill="#ffb300"/></svg></div><p>₹4,000 of ₹12,000 kept aside</p><p class="hint">₹4,000 more in February and in March gets you there.</p><h2>Paid</h2>${paid.map(row).join("")}`;
  },
  payments() {
    return `<input class="find" id="find" type="search" placeholder="Search by name or category" aria-label="Search payments" value="${esc(ui.find)}"><div id="list"></div>`;
  },
};
const matches = () => { const q = ui.find.trim().toLowerCase(); return latest().filter(p => !q || `${p.payee} ${p.cat}`.toLowerCase().includes(q)); };
function list(el = $("#list")) {
  if (!el) return; let day; const a = matches();
  el.innerHTML = (ui.find.trim() ? `<p class="hint" style="padding-top:12px">${a.length ? `${a.length} payment${a.length > 1 ? "s" : ""}, ${rs(sum(a))}` : "Nothing matches. Try a shorter word."}</p>` : "") + a.map(p => (p.day !== day ? `<h3 class="day">${when(day = p.day)}</h3>` : "") + payRow(p)).join("");
}
function head() {
  const m = month(), due = S.bills.filter(b => !b.paid); let n = m.left, t = "";
  if (ui.sheet?.type === "cat") { const c = ui.sheet, x = m.cats.find(k => k.name === c.name), end = m.end - Math.round(x.rest * (S.plans[c.name] || 0) / 100) + Math.round(x.rest * c.cut / 100); n = end; t = `${end < 0 ? "short" : "left"} on 31 January, estimate`; }
  else if (ui.sheet?.type === "add") { n = m.left - ui.ghost; t = ui.ghost ? `${n < 0 ? "over" : "left"} after this payment` : "left now"; }
  else if (ui.day) { const a = S.pays.filter(p => p.day === ui.day); n = sum(a); t = ui.day > TODAY ? `${when(ui.day)} is still to come` : a.length ? `${when(ui.day)}: ${a.map(p => p.payee).join(", ")}` : `nothing spent on ${when(ui.day)}`; }
  else if (ui.tab === "home" && ui.ghost && ui.ghost <= m.left) { n = m.left - ui.ghost; t = "would be left"; }
  else if (ui.tab === "home") t = m.left < 0 ? "over for January" : `left for ${LEFT} days. ${m.today >= 0 ? `${rs(m.today)} for today` : `${rs(m.today)} over for today`}`;
  else if (ui.tab === "spending") { n = m.spent; t = `spent of ${rs(m.pool)}`; }
  else if (ui.tab === "bills") { n = sum(due); t = due.length ? `due in ${due.length} bill${due.length > 1 ? "s" : ""}` : "due. All bills are paid"; }
  else { const a = matches(); n = sum(a); t = `in ${a.length} payment${a.length === 1 ? "" : "s"}`; }
  const old = $("#sum span"), plain = x => x.replace(/[\d,₹]/g, ""); if (plain(old.textContent) !== plain(t) && !ui.day) play(old, [{ opacity: 0, transform: "translateY(6px)" }, { opacity: 1, transform: "none" }], 260);
  old.textContent = t; roll(n); clearTimeout(speak); speak = setTimeout(() => $("#said").textContent = `${rs(n)} ${t}`, 700);
}
let speak = 0, lastTab = null;
/** Redraws the numbers and the picture. Pass true to rebuild the list as well. */
function draw(all) {
  if (all) { const moved = lastTab && lastTab !== ui.tab, finish = !lastTab ? () => {} : moved ? turnPage(TABS.indexOf(ui.tab) > TABS.indexOf(lastTab) ? 1 : -1) : glide(); lastTab = ui.tab; const kept = $("#view").scrollTop; $("#view").innerHTML = VIEWS[ui.tab](month()); if (ui.tab === "payments") list(); if (ui.tab === "home") { ui.ghost = 0; $("#say").textContent = idle(); } document.querySelectorAll("nav [data-tab]").forEach(b => b.dataset.tab === ui.tab ? b.setAttribute("aria-current", "page") : b.removeAttribute("aria-current")); moveBump(); const k = $("#slide"); if (k) liquid(k, INK); $("#view").scrollTop = moved ? 0 : kept; finish(); }
  head(); window.picture?.update();
}
/** The neighbouring page, drawn early so a swipe can pull it into view. */
function peekAt(tab) { const g = document.createElement("div"); g.innerHTML = VIEWS[tab](month()); list(g.querySelector("#list")); const s = g.querySelector("#say"); if (s) s.textContent = idle(); g.querySelectorAll("input[type=range]").forEach(x => { x.parentNode.style.opacity = 0.15; }); return g; }
let undo = null, timer = 0;
function change(text, f) { undo = JSON.stringify(S); f(); $("#toast span").textContent = text; $("#toast").classList.add("on"); clearTimeout(timer); timer = setTimeout(hide, 6000); draw(true); }
const hide = () => $("#toast").classList.remove("on");

let opener = null;
function open(sheet) { if (!ui.sheet) opener = document.activeElement; ui.sheet = sheet; hide(); const el = $("#sheet"); el.innerHTML = SHEETS[sheet.type](sheet); el.scrollTop = 0; el.setAttribute("aria-hidden", "false"); el.classList.add("open"); flood(true, sheet.type === "add" ? "#ff3d1f" : COLOURS[sheet.name || sheet.cat]); $("#view").inert = $("nav").inert = true; el.focus({ preventScroll: true }); draw(); }
function close() { if (!ui.sheet) return; ui.sheet = null; ui.ghost = 0; ui.lit = null; $("#sheet").classList.remove("open"); flood(false); $("#sheet").setAttribute("aria-hidden", "true"); $("#view").inert = $("nav").inert = false; if (opener?.isConnected) opener.focus({ preventScroll: true }); draw(); }
const titleBar = (t, c = "Close") => `<div class="top"><h2>${t}</h2><button class="close" data-do="close">${c}</button></div>`, chips = on => `<div class="chips">${Object.keys(COLOURS).map(c => `<button data-chip="${c}" aria-pressed="${c === on}">${dot(c)}${c}</button>`).join("")}</div>`;
const SHEETS = {
  add: s => `${titleBar("Add a payment", "Cancel")}<p class="hint extra">Cards and UPI come in by themselves. Use this for cash.</p><p class="big" id="typed">₹0</p>${`<div class="chips" style="flex-wrap:nowrap;overflow-x:auto;margin:8px -20px;padding:2px 20px;flex:none">${Object.keys(COLOURS).map(c => `<button data-chip="${c}" aria-pressed="${c === s.cat}" style="flex:none">${dot(c)}${c}</button>`).join("")}</div>`}
    <div class="keys">${[1, 2, 3, 4, 5, 6, 7, 8, 9, "00", 0, "⌫"].map(k => `<button class="key" data-key="${k}"${k === "⌫" ? ' aria-label="Delete last digit"' : ""}>${k}</button>`).join("")}</div><button class="main" data-do="save" disabled style="flex:none">Add payment</button>`,
  pay: s => { const p = S.pays.find(x => x.id === s.id); return `${titleBar(esc(p.payee), "Done")}<p class="big">${rs(p.amt)}</p><p class="hint">${when(p.day)}</p><h2>Category</h2>${chips(s.cat)}<button class="switch" role="switch" aria-checked="${s.always}" data-do="always"><span>Always use this for ${esc(p.payee)}</span><i></i></button><button class="link" data-do="remove" style="color:#ff8a73">Delete this payment</button><div style="height:70px"></div>`; },
  cat: s => { const m = month(), c = m.cats.find(x => x.name === s.name); return `${titleBar(c.name)}<p><b>${rs(c.spent)}</b> so far. About <b>${rs(c.rest)}</b> more at this rate.</p><h2><label for="cut">Spend less for the rest of January</label></h2>${slider(`id="cut" min="0" max="100" step="1" value="${s.cut}"`)}<p class="say" id="cutSay" aria-live="polite"></p><button class="main" data-do="plan" style="flex:none">Keep this plan</button><h2>Payments</h2>${latest().filter(p => p.cat === s.name).map(p => `<div class="row"><span><b>${esc(p.payee)}</b><small>${when(p.day)}</small></span><span class="amt">${rs(p.amt)}</span></div>`).join("")}`; },
};
function cutSay() { const s = ui.sheet, c = month().cats.find(x => x.name === s.name), el = $("#cutSay"); el.innerHTML = s.cut ? `<b>${s.cut}% less:</b> spend ${rs(c.rest * (1 - s.cut / 100))} more at most, and keep ${rs(c.rest * s.cut / 100)}.` : "Move the slider to try a cut."; $("#cut").setAttribute("aria-valuetext", `${s.cut}% less`); }
const openCat = name => { open({ type: "cat", name, cut: S.plans[name] || 0 }); liquid($("#cut"), COLOURS[name]); cutSay(); };
const idle = () => { const n = month().today; return n > 0 ? `Up to ${rs(n)} fits in today’s money.` : "Today’s money is used up."; };
function say(v) {
  const el = $("#say"), m = month(), after = m.left - v, finish = glide(); ui.ghost = v; if (!v) el.textContent = idle();
  else if (after < 0) el.innerHTML = `<b class="no">No.</b> That is ${rs(after)} more than you have left.`;
  else { const next = Math.floor(after / (LEFT - 1)); el.innerHTML = v <= m.today ? `<b>Yes.</b> It fits in today’s money. You keep ${rs(after)}.` : `<b>${m.end - v + m.perDay < 0 ? "You can, but it will be tight." : "Yes."}</b> It is over today’s money, and leaves ${rs(next)} a day after today.`; }
  finish(); head(); const k = $("#slide"); if (k && +k.value !== Math.min(v, +k.max)) { k.value = v; k.flow?.(); }
  window.picture?.update();
}
const ACTIONS = {
  add: () => open({ type: "add", amt: "", cat: "Food delivery" }), close, undo() { if (undo) { S = JSON.parse(undo); undo = null; close(); hide(); draw(true); } },
  save() { const s = ui.sheet, amt = +s.amt; if (!amt) return; close(); ui.tab = "home"; change(`${rs(amt)} added to ${s.cat}`, () => S.pays.push({ id: S.next++, day: TODAY, payee: "Cash", cat: s.cat, amt })); $("#view").scrollTop = 0; },
  always() { const s = ui.sheet; s.always = !s.always; $("#sheet .switch").setAttribute("aria-checked", s.always); },
  remove() { const id = ui.sheet.id, p = S.pays.find(x => x.id === id); close(); change(`${p.payee} deleted`, () => S.pays = S.pays.filter(x => x.id !== id)); },
  plan() { const { name, cut } = ui.sheet; close(); change(cut ? `Plan kept: ${cut}% less on ${name}` : `No cut planned for ${name}`, () => S.plans[name] = cut); },
};
function go(tab) { const same = ui.tab === tab; ui.tab = tab; ui.ghost = 0; ui.day = null; hide(); if (!same) ui.find = ""; draw(true); if (same) $("#view").scrollTo({ top: 0, behavior: calm ? "auto" : "smooth" }); }
document.addEventListener("click", e => {
  const b = e.target.closest("button"); if (!b) return; const d = b.dataset;
  if (d.tab) go(d.tab); else if (d.do) ACTIONS[d.do](); else if (d.cat) openCat(d.cat);
  else if (d.pay) { const p = S.pays.find(x => x.id === +d.pay); ui.lit = p.id; open({ type: "pay", id: p.id, cat: p.cat, always: true }); }
  else if (d.paid) change(`${d.paid} marked as paid`, () => S.bills.find(x => x.name === d.paid).paid = true);
  else if (d.answer) { const a = d.answer; change(a === "Own transfer" ? "Own transfer. Nothing changes" : a === "Extra income" ? "₹1,200 added to this month’s income" : "₹1,200 taken off your spending", () => { S.asked = true; if (a === "Extra income") S.income += 1200; else if (a !== "Own transfer") S.back += 1200; }); }
  else if (d.key) { const s = ui.sheet; s.amt = d.key === "⌫" ? s.amt.slice(0, -1) : (s.amt + d.key).replace(/^0+/, "").slice(0, 6); ui.ghost = +s.amt; $("#typed").textContent = rs(+s.amt); $("#sheet .main").disabled = !+s.amt; draw(); }
  else if (d.chip) { const s = ui.sheet; s.cat = d.chip; document.querySelectorAll("#sheet [data-chip]").forEach(c => c.setAttribute("aria-pressed", c.dataset.chip === s.cat));
    if (s.type === "pay") { const p = S.pays.find(x => x.id === s.id), same = S.pays.filter(x => x.id === p.id || (s.always && x.payee === p.payee)); if (p.cat !== s.cat) { change(same.length > 1 ? `${same.length} ${p.payee} payments moved to ${s.cat}` : `Moved to ${s.cat}`, () => same.forEach(x => S.pays.find(y => y.id === x.id).cat = s.cat)); } } else window.picture?.update(); }
});
document.addEventListener("input", e => { const t = e.target; if (t.id === "slide") { t.flow(); $("#can").value = +t.value ? (+t.value).toLocaleString("en-IN") : ""; say(+t.value); } else if (t.id === "can") { const v = t.value.replace(/\D/g, ""); t.value = v ? (+v).toLocaleString("en-IN") : ""; say(+v); } else if (t.id === "find") { ui.find = t.value; const finish = glide(); list(); finish(); draw(); } else if (t.id === "cut") { ui.sheet.cut = +t.value; t.flow(); cutSay(); draw(); } });
document.addEventListener("keydown", e => { if (e.key === "Escape") close(); if (e.key === "Enter" && e.target.id === "can") e.target.blur(); });
followFinger();
draw(true);
