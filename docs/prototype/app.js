// Kere prototype: money rules, screens and controls.
// Screens beyond the four tabs are in screens.js.
const $ = q => document.querySelector(q), TODAY = 19, DAYS = 31, LEFT = DAYS - TODAY + 1, DONE = TODAY - 1;
const COLOURS = { Groceries: "#00a76a", "Food delivery": "#ff3d1f", Shopping: "#2436ff", Transport: "#ffb300", "Eating out": "#ff5fa2", Health: "#00a8c6", Entertainment: "#96501f", Other: "#6b7487", Uncategorised: "#a3a9b5" }, TYPES = Object.keys(COLOURS).filter(c => c !== "Uncategorised");
const P = (day, payee, cat, amt, i) => ({ id: i + 1, day, payee, cat, amt });
let S = {
  track: true, ask: null, places: [["home", "Home", "Jayanagar", 16320, 12790], ["office", "Office", "MG Road", 18640, 17500], ["p0", "", "Indiranagar", 22070, 17920], ["p1", "", "Banashankari", 12700, 12500], ["p2", "", "Yeshwanthpur", 13600, 21800], ["p3", "", "Basavanagudi", 15160, 14510]].map(([id, name, area, x, y]) => ({ id, name, area, x, y })),
  income: 120000, savings: 25000, back: 0, reading: true, sheet: false, saved: false, set: { vibrate: true, hide: true, backupDue: true },
  fests: [["Makara Sankranti", 15, 1], ["Maha Shivaratri", 6, 3], ["Holi", 22, 3, "Some lists show 23 March."], ["Ugadi", 7, 4], ["Varamahalakshmi Vrata", 13, 8], ["Gowri Habba", 3, 9], ["Ganesh Chaturthi", 4, 9], ["Dussehra", 9, 10, "One Karnataka list shows 10 October."], ["Deepavali", 29, 10, "Karnataka’s holiday list shows 30 October."]].map(([name, d, m, note]) => ({ name, d, m, note, on: name === "Ugadi", target: name === "Ugadi" ? 12000 : 0 })),
  accounts: [{ name: "HDFC 1234", kind: "Bank" }],
  sources: [["Google Messages", "Bank SMS. People and phone numbers are always asked about first.", "Count"], ["Gmail", "Only mail that names a bank or card.", "Count"], ["PhonePe", "May not tell you about your own payments.", "Count"], ["Google Pay", "May not tell you about your own payments.", "Count"], ["HDFC Bank", "The bank’s own app.", "Count"], ["CRED", "Card bills and offers.", "Ask me"]].map(([name, note, mode]) => ({ name, note, mode })),
  alerts: [["wait", "Google Messages", "18 January, 8:40 pm", "Sent Rs 150 to you know who, check once", "It came from a phone number, not a bank.", 150, "Unknown", 18, "Uncategorised"], ["wait", "CRED", "16 January, 11:05 am", "Rs 199 paid for Spotify on ICICI card 5678", "You asked Kere to check this app with you.", 199, "Spotify", 16, "Entertainment"], ["skip", "Gmail", "17 January, 9:00 am", "Your electricity bill of Rs 2,300 is due on 22 January", "Bill or reminder."], ["skip", "Google Pay", "12 January, 7:31 pm", "Payment of ₹500 to Suresh failed", "Payment failed or was reversed."], ["skip", "Google Messages", "9 January, 10:12 am", "Get a pre-approved loan up to ₹5,00,000", "Looks like an offer."], ["same", "PhonePe", "15 January, 6:22 pm", "₹720 paid to Ramesh Kirana", "HDFC Bank told Kere about the same payment.", 720, "Ramesh Kirana", 15, "Groceries"]].map(([state, from, when, text, why, amt, payee, day, cat], id) => ({ id, state, from, when, text, why, amt, payee, day, cat })),
   asked: false, plans: {}, next: 26,
  bills: [["Rent", 28000, 1, 1], ["EMI", 9500, 5, 1], ["Maintenance", 3000, 5, 1], ["Broadband", 1000, 10, 1], ["Electricity", 2300, 22, 0], ["Insurance", 3500, 25, 0], ["Mobile", 700, 28, 0]].map(([name, amt, day, paid]) => ({ name, amt, day, paid: !!paid })),
  pays: [[3, "BigBasket", "Groceries", 2450], [6, "Ramesh Kirana", "Groceries", 640], [8, "Nandini", "Groceries", 310], [11, "BigBasket", "Groceries", 1980], [15, "Ramesh Kirana", "Groceries", 720], [17, "Blinkit", "Groceries", 1150],
    [2, "Swiggy", "Food delivery", 720], [4, "Zomato", "Food delivery", 940], [7, "Swiggy", "Food delivery", 1180], [9, "Zomato", "Food delivery", 860], [13, "Swiggy", "Food delivery", 1420], [16, "Zomato", "Food delivery", 640], [18, "Swiggy", "Food delivery", 1080],
    [9, "Amazon", "Shopping", 1402], [12, "Myntra", "Shopping", 3299], [16, "Decathlon", "Shopping", 699], [2, "Namma Metro", "Transport", 1000], [5, "Uber", "Transport", 385], [10, "Uber", "Transport", 465], [14, "HP Petrol", "Transport", 1500], [17, "Uber", "Transport", 560],
    [4, "Vidyarthi Bhavan", "Eating out", 420], [9, "Toit", "Eating out", 1650], [11, "Third Wave Coffee", "Eating out", 330], [18, "Truffles", "Eating out", 500]].map((a, i) => P(...a, i)),
};
// Where the phone was when each alert came. Payments made online keep no place.
{ const at = { "Ramesh Kirana": "home", Nandini: "home", "Namma Metro": "office", "Third Wave Coffee": "office", Truffles: "office", Toit: "p0", "HP Petrol": "p1", Decathlon: "p2", "Vidyarthi Bhavan": "p3" }; S.pays.forEach(p => p.at = at[p.payee] || "online");
  // The exact spots, in the map's own steps (see map.js). Every payment to one shop shares a spot.
  const spot = { "Ramesh Kirana": [16265, 12835], Nandini: [16395, 12735], "Namma Metro": [18679, 17553], "Third Wave Coffee": [18530, 17620], Truffles: [18590, 17380] }; S.pays.forEach(p => { const q = S.places.find(x => x.id === p.at); if (q) [p.x, p.y] = spot[p.payee] || [q.x, q.y]; }); }
const FIRST = JSON.stringify(S), rs = n => "₹" + Math.round(Math.abs(n)).toLocaleString("en-IN"), sum = a => a.reduce((t, x) => t + x.amt, 0), esc = t => t.replace(/[&<>"]/g, c => `&#${c.charCodeAt(0)};`);
/** The rules of spec section 4. Today's payments change what is left, but not the daily figure or the estimate. */
function month() {
  const pool = S.income - S.savings - festTotal() - sum(S.bills), before = S.pays.filter(p => p.day < TODAY), steady = before.filter(p => !p.once), spentToday = sum(S.pays.filter(p => p.day === TODAY)), start = pool - sum(before), rest = a => Math.round(sum(a) * LEFT / DONE);
  const names = [...new Set(S.pays.map(p => p.cat))], cats = names.map(name => { const all = S.pays.filter(p => p.cat === name); return { name, spent: sum(all), rest: rest(all.filter(p => p.day < TODAY && !p.once)), count: all.length }; }).sort((a, b) => b.spent - a.spent);
  const saved = cats.reduce((t, c) => t + Math.round(c.rest * (S.plans[c.name] || 0) / 100), 0);
  return { pool, spent: sum(S.pays) - S.back, left: start - spentToday + S.back, perDay: Math.max(0, Math.floor(start / LEFT)), today: Math.max(0, Math.floor(start / LEFT)) - spentToday, gap: Math.round(pool * LEFT / DAYS) - start, end: start - rest(steady) + saved, base: start - rest(steady), cats };
}
const ui = { tab: "home", find: "", cat: null, sheet: null, ghost: 0, by: "type", filter: "All" };
const endText = n => n < 0 ? `${rs(n)} short` : `${rs(n)} left`, when = d => d === TODAY ? "Today" : d === TODAY - 1 ? "Yesterday" : `${d} January`, dot = (c, k = 0.55) => `<svg class="dot" viewBox="-16 -16 32 32" aria-hidden="true"><path transform="rotate(${c.length * 41}) scale(${k.toFixed(3)})" fill="${COLOURS[c] || COLOURS.Other}" d="M1-15C9-15 16-8 15 1C14 9 9 14 1 15C-7 16-15 10-15 1C-15-6-9-14 1-15Z"/></svg>`, chev = '<span class="chev" aria-hidden="true">›</span>';
const slider = a => `<div class="flow"><svg aria-hidden="true"><path/><path/></svg><input type="range" ${a}></div>`;
const pin = '<svg class="pin" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21c4.500-5 7-8.300 7-11.500a7 7 0 0 0-14 0C5 12.700 7.500 16 12 21z"/><circle cx="12" cy="9.500" r="2.300"/></svg>';
const web = '<svg class="pin" viewBox="0 0 24 24" aria-hidden="true"><rect x="7" y="3" width="10" height="18" rx="2.500"/><path d="M11 17.800h2"/></svg>';
const place = id => S.places.find(p => p.id === id), placeName = id => id === "online" ? "Online" : place(id) ? place(id).name || place(id).area : "No place saved";
/** Totals for each place, largest first. The categories at a place are ordered by how often they happen there. */
function byPlace() { const m = new Map(); for (const p of S.pays) { const k = place(p.at) || p.at === "online" ? p.at : "none"; if (!m.has(k)) m.set(k, []); m.get(k).push(p); } return [...m].map(([id, pays]) => ({ id, pays, spent: sum(pays) })).sort((a, b) => b.spent - a.spent); }
const usual = id => { const n = {}; for (const p of S.pays) if (p.at === id && p.cat !== "Uncategorised") n[p.cat] = (n[p.cat] || 0) + 1; return Object.keys(n).sort((a, b) => n[b] - n[a]); };
const unplace = p => { p.at = null; delete p.x; delete p.y; };
/** Pins for the maps: one for each place, or one for each shop at a place. */
const placePins = () => byPlace().filter(g => place(g.id)).map(g => { const p = place(g.id); return { id: g.id, x: p.x, y: p.y, text: rs(g.spent), colour: COLOURS[usual(g.id)[0] || "Uncategorised"], attr: ["map", g.id], say: `${placeName(g.id)}, ${rs(g.spent)}` }; });
const shopPins = pays => { const m = new Map(); for (const p of pays) if (p.x) { const o = m.get(p.payee) || m.set(p.payee, { id: p.payee, x: p.x, y: p.y, text: p.payee, n: 0, colour: COLOURS[p.cat] }).get(p.payee); o.n += p.amt; o.sub = rs(o.n); o.say = `${p.payee}, ${o.sub}`; } return [...m.values()]; };
const SEE = id => `<button class="link" data-map="${id}">See on map</button>`;
/** The map is a screen of its own. With a place it zooms in there and shows each shop. */
function showMap(id) {
  const first = !ui.map, m = MAPS.get("cityMap") || makeMap("cityMap", { live: true, name: "Map of where you paid", all: () => showMap(null) }); if (first) ui.map = { from: id }; ui.map.id = id;
  if (first) { ui.back = document.activeElement; const el = $("#mapview"); el.hidden = false; if (!m.el.isConnected) $("#mapcard").before(m.el); hush(); play(el, [{ clipPath: `circle(0px at ${spot.x}px ${spot.y}px)` }, { clipPath: `circle(1100px at ${spot.x}px ${spot.y}px)` }], 620, "cubic-bezier(.4,0,.2,1)"); el.focus({ preventScroll: true }); m.set([]); }
  fillMap(first ? 420 : 60, true);
}
function fillMap(delay = 60, fit) {
  const m = MAPS.get("cityMap"), p = place(ui.map.id), pays = p ? paysAt(p.id) : byPlace().filter(g => place(g.id)).flatMap(g => g.pays), many = (n, w) => `${n} ${w}${n === 1 ? "" : "s"}`; if (!p) ui.map.id = null;
  $("#mapview h2").textContent = p ? placeName(p.id) : "Where you paid"; $("#mapview header p").textContent = p ? `${rs(sum(pays))} in ${many(pays.length, "payment")}` : `${rs(sum(pays))} at ${many(new Set(pays.map(x => x.at)).size, "place")}`;
  $("#mapcard").innerHTML = p ? `<button class="main" data-place="${p.id}">See payments</button>` : `<p>${pays.length ? "Tap a pin to look closer. Online payments have no place." : "No places saved yet."}</p>`;
  if (fit) m.fit(true, p ? 0.8 : 0.3); m.set(p ? shopPins(pays) : placePins(), delay);
}
/** Back goes from one place to all of them, then out. */
function leaveMap() { if (ui.map.id && !ui.map.from) return showMap(null); const el = $("#mapview"), done = () => { if (!ui.map) el.hidden = true; }; ui.map = null; hush(); const a = play(el, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "translateY(28px)" }], 220, "ease-in"); if (a) a.onfinish = done; else done(); if (ui.back?.isConnected) ui.back.focus({ preventScroll: true }); }
/** Only the top layer can be used. */
const hush = () => { $("#view").inert = $("nav").inert = $("#stage").inert = !!(ui.sheet || ui.map || ui.pages.length); $("#mapview").inert = !!(ui.sheet || ui.pages.length); $("#page").inert = !!ui.sheet; };
const payRow = p => `<button class="row" data-pay="${p.id}">${dot(p.cat)}<span><b>${esc(p.payee)}</b><small>${p.check ? "To check. " : ""}${p.cat}${place(p.at) ? `, ${esc(placeName(p.at))}` : ""}</small></span><span class="amt">${rs(p.amt)}</span></button>`;
const latest = () => [...S.pays].sort((a, b) => b.day - a.day || b.id - a.id);

const VIEWS = {
  home(m) {
    const due = S.bills.filter(b => !b.paid), plan = Object.values(S.plans).some(Boolean), asks = ASKS(), none = !S.pays.length, help = m.cats.find(c => c.name === "Food delivery") || m.cats[0];
    const off = S.reading ? "" : `<div class="tell"><p><b>Kere is not reading alerts.</b> New payments are not counted.</p>${act("reading", "Turn it on", "side")}</div>`;
    if (!S.income) return `${off}<h2 style="margin-top:18px">How much comes in each month?</h2><p class="hint">Kere needs your income to work out what you can spend.</p><button class="main" data-page="income" style="margin-top:12px">Add your income</button>${none ? "" : `<h2>Latest payments</h2>${latest().slice(0, 3).map(payRow).join("")}`}`;
    return `${off}<h2 style="margin-top:16px"><label for="can">Can I spend it?</label></h2><div class="ask"><span>₹</span><input id="can" inputmode="numeric" autocomplete="off" maxlength="7" placeholder="0"></div>${slider('id="slide" min="0" step="50" value="0" aria-label="Amount to check" max="' + Math.max(0, Math.floor(m.left / 50) * 50) + '"')}<p class="say" id="say" aria-live="polite"></p>
    ${asks[0]?.[0] === "ask" ? payAsk(asks[0][1]) : ""}${S.asked ? "" : raviAsk()}${asks.some(a => a[0] === "big") ? `<button class="link" data-page="questions">${asks.length > 1 ? `See all ${asks.length} questions` : "1 question waiting"}</button>` : ""}
    ${none ? "" : `<h2>${m.end < 0 ? `You may end ${rs(m.end)} short` : `You may end with ${rs(m.end)} left`}</h2><p class="hint">${m.left < 0 ? `${help.name} is the easiest to reduce.` : plan ? "An estimate, if you keep to your plan." : "An estimate, if the rest of January goes like it has so far."}</p><button class="link" data-cat="${help.name}">${plan ? "Change the plan" : "See what would help"}</button>`}
    <h2>${due.length ? "Bills coming up" : "No more bills this month"}</h2>${due.slice(0, 2).map(b => `<button class="row" data-page="bill:${esc(b.name)}"><span><b>${esc(b.name)}</b><small>${b.day < TODAY ? `${TODAY - b.day} days late` : `${b.day} January`}</small></span><span class="amt">${rs(b.amt)}</span>${chev}</button>`).join("")}${due.length > 2 ? `<button class="link" data-tab="bills">See all ${due.length}</button>` : ""}
    <h2>Latest payments</h2>${none ? '<p class="hint">Payments will appear here as alerts arrive.</p>' : `${latest().slice(0, 3).map(payRow).join("")}<button class="link" data-tab="payments">See all payments</button>`}<button class="row" data-page="month-end:0" style="margin-top:14px"><span><b>December is done</b><small>₹41,870 spent, ₹1,130 left over</small></span>${MORE}</button><p class="hint" style="margin-top:12px">This is a made-up month.</p>${S.ask ? "" : `<button class="link" data-do="sample">Try a payment alert</button><br>`}<button class="link" data-page="index">All screens, in order</button>`;
  },
  spending(m) {
    const tabs = `<h2 style="margin-top:16px">Where it went</h2><div class="pair" role="group" aria-label="Show spending">${[["type", "By type"], ["place", "By place"]].map(([k, t]) => `<button data-by="${k}" aria-pressed="${ui.by === k}">${t}</button>`).join("")}</div>`;
    if (!S.pays.length) return `<h2 style="margin-top:16px">Where it went</h2><p class="hint">Nothing spent yet this month.</p><button class="link" data-page="months">Earlier months</button>`; if (ui.by === "place") return `${tabs}<p class="hint">${S.track ? "Where your phone was when each alert came." : "Kere has stopped saving new places."}</p>${S.places.length ? SEE("") : ""}${byPlace().map(g => `<button class="row" data-place="${g.id}">${g.id === "online" ? web : pin}<span><b>${esc(placeName(g.id))}</b><small>${place(g.id)?.name ? `${place(g.id).area}, ` : ""}${g.pays.length} payment${g.pays.length > 1 ? "s" : ""}</small></span><span class="amt">${rs(g.spent)}</span></button>`).join("")}`;
    return tabs + `<p class="hint">Tap one to see its payments or plan a cut.</p>${m.cats.map(c => `<button class="row" data-cat="${c.name}">${dot(c.name, Math.max(0.2, Math.sqrt(c.spent / m.cats[0].spent)))}<span><b>${c.name}</b><small>${S.plans[c.name] ? `Plan: ${rs(c.rest * (1 - S.plans[c.name] / 100))} more at most` : `${c.count} payment${c.count > 1 ? "s" : ""}`}</small></span><span class="amt">${rs(c.spent)}</span>${chev}</button>`).join("")}${S.back ? `<div class="row"><span><b>Money back</b><small>Takes ${rs(S.back)} off your spending</small></span><span class="amt">${rs(S.back)}</span></div>` : ""}<button class="link" data-page="months">Earlier months</button>`;
  },
  bills() {
    const due = S.bills.filter(b => !b.paid), paid = S.bills.filter(b => b.paid), f = nextFest(), row = b => `<div class="row"><button class="wide" data-page="bill:${esc(b.name)}"><b>${esc(b.name)}</b><small>${b.paid ? "Paid" : b.day < TODAY ? `${TODAY - b.day} days late` : `${b.day} Jan, in ${b.day - TODAY} days`}</small></button><span class="amt">${rs(b.amt)}</span>${b.paid ? "" : `<button class="side" data-paid="${esc(b.name)}" aria-label="Mark ${esc(b.name)} as paid">Mark paid</button>`}</div>`;
    return `<h2 style="margin-top:16px">${due.length ? "Still due" : S.bills.length ? "Everything is paid" : "No bills yet"}</h2><p class="hint">This money is already kept aside, so paying a bill does not change what is left.</p>${due.map(row).join("")}<button class="link" data-page="edit-bill:">Add a bill</button>
    ${f ? `<h2>${f.name}, ${festDay(f)}</h2>${festBar(f)}<p>${rs(festShare(f))} of ${rs(f.target)} kept aside</p><p class="hint">${festLeft(f) > 1 ? `${rs(festShare(f))} a month until ${MON[f.m - 2]} gets you there.` : ""}</p>` : "<h2>Festivals</h2><p class=\"hint\">None planned.</p>"}<button class="link" data-page="festivals:">All festivals</button>${paid.length ? `<h2>Paid</h2>${paid.map(row).join("")}` : ""}`;
  },
  payments() {
    return `<input class="find" id="find" type="search" placeholder="Name, category or place" aria-label="Search payments" value="${esc(ui.find)}"><div class="pills filters" role="group" aria-label="Show">${["All", ...(S.pays.some(p => p.check) ? ["To check"] : []), ...new Set(S.pays.map(ACCOUNT))].map(f => `<button data-filter="${esc(f)}" aria-pressed="${ui.filter === f}">${esc(f)}</button>`).join("")}</div><div class="tools2"><button data-page="upload">Upload sheet</button><button data-page="alerts-check">Alerts to check${S.alerts.some(a => a.state === "wait") ? `<i>${S.alerts.filter(a => a.state === "wait").length}</i>` : ""}</button></div><div id="list"></div>`;
  },
};
const matches = () => { const q = ui.find.trim().toLowerCase(); const f = ui.filter; return latest().filter(p => f === "All" || (f === "To check" ? p.check : ACCOUNT(p) === f)).filter(p => !q || `${p.payee} ${p.cat} ${p.at ? placeName(p.at) : ""}`.toLowerCase().includes(q)); };
function list(el = $("#list")) {
  if (!el) return; let day; const a = matches();
  el.innerHTML = (ui.find.trim() ? `<p class="hint" style="padding-top:12px">${a.length ? `${a.length} payment${a.length > 1 ? "s" : ""}, ${rs(sum(a))}` : "Nothing matches. Try a shorter word."}</p>` : a.length ? "" : '<p class="hint" style="padding-top:12px">No payments here.</p>') + a.map(p => (p.day !== day ? `<h3 class="day">${when(day = p.day)}</h3>` : "") + payRow(p)).join("");
}
const paysAt = id => byPlace().find(g => g.id === id)?.pays || [];
function head() {
  const m = month(), due = S.bills.filter(b => !b.paid); let n = m.left, t = "";
  if (ui.sheet?.type === "cat") { const c = ui.sheet, x = m.cats.find(k => k.name === c.name), end = m.end - Math.round(x.rest * (S.plans[c.name] || 0) / 100) + Math.round(x.rest * c.cut / 100); n = end; t = `${end < 0 ? "short" : "left"} on 31 January, estimate`; }
  else if (ui.sheet?.type === "place") { const a = paysAt(ui.sheet.id); n = sum(a); t = ui.sheet.id === "online" ? "spent online this month" : ui.sheet.id === "none" ? "with no place saved" : "spent here this month"; }
  else if (ui.sheet?.type === "add") { n = m.left - ui.ghost; t = ui.ghost ? `${n < 0 ? "over" : "left"} after this payment` : "left now"; }
  else if (ui.tab === "home" && ui.ghost && ui.ghost <= m.left) { n = m.left - ui.ghost; t = "would be left"; }
  else if (ui.tab === "home" && !S.income) { n = m.spent; t = "spent so far"; }
  else if (ui.tab === "home") t = m.left < 0 ? "over for January" : `left for ${LEFT} days. ${m.today >= 0 ? `${rs(m.today)} for today` : `${rs(m.today)} over for today`}`;
  else if (ui.tab === "spending") { n = m.spent; t = `spent of ${rs(m.pool)}`; }
  else if (ui.tab === "bills") { n = sum(due); t = due.length ? `due in ${due.length} bill${due.length > 1 ? "s" : ""}` : "due. All bills are paid"; }
  else { const a = matches(); n = sum(a); t = `in ${a.length} payment${a.length === 1 ? "" : "s"}`; }
  const old = $("#sum span"), plain = x => x.replace(/[\d,₹]/g, ""); if (plain(old.textContent) !== plain(t)) play(old, [{ opacity: 0, transform: "translateY(6px)" }, { opacity: 1, transform: "none" }], 260);
  old.textContent = t; roll(n); clearTimeout(speak); speak = setTimeout(() => $("#said").textContent = `${rs(n)} ${t}`, 700);
}
let speak = 0, lastTab = null;
/** Redraws the main number. Pass true to rebuild the list as well. */
function draw(all) {
  if (all) { const moved = lastTab && lastTab !== ui.tab, finish = !lastTab ? () => {} : moved ? turnPage(TABS.indexOf(ui.tab) > TABS.indexOf(lastTab) ? 1 : -1) : glide(); lastTab = ui.tab; const kept = $("#view").scrollTop; $("#view").innerHTML = VIEWS[ui.tab](month()); if (ui.tab === "payments") list(); if (ui.tab === "home") { ui.ghost = 0; if ($("#say")) $("#say").textContent = idle(); } document.querySelectorAll("nav [data-tab]").forEach(b => b.dataset.tab === ui.tab ? b.setAttribute("aria-current", "page") : b.removeAttribute("aria-current")); moveBump(); const k = $("#slide"); if (k) liquid(k, INK); $("#view").scrollTop = moved ? 0 : kept; finish(); if (ui.map) fillMap(); if (ui.pages.length) drawPage(); }
  head();
}
/** The neighbouring page, drawn early so a swipe can pull it into view. */
function peekAt(tab) { const g = document.createElement("div"); g.innerHTML = VIEWS[tab](month()); list(g.querySelector("#list")); const s = g.querySelector("#say"); if (s) s.textContent = idle(); g.querySelectorAll("input[type=range]").forEach(x => { x.parentNode.style.opacity = 0.15; }); return g; }
let undo = null, timer = 0;
function change(text, f) { undo = JSON.stringify(S); $("#toast button").style.visibility = ""; f(); $("#toast span").textContent = text; $("#toast").classList.add("on"); clearTimeout(timer); timer = setTimeout(hide, 6000); draw(true); }
const hide = () => $("#toast").classList.remove("on");

let opener = null;
function open(sheet) { if (!ui.sheet) opener = document.activeElement; ui.sheet = sheet; hide(); const el = $("#sheet"); el.innerHTML = SHEETS[sheet.type](sheet); el.scrollTop = 0; el.setAttribute("aria-hidden", "false"); el.classList.add("open"); flood(true, COLOURS[sheet.type === "cat" ? sheet.name : sheet.type === "pay" ? sheet.cat : "Food delivery"]); hush(); el.focus({ preventScroll: true }); draw(); }
function close() { if (!ui.sheet) return; ui.sheet = null; ui.ghost = 0; $("#sheet").classList.remove("open"); flood(false); $("#sheet").setAttribute("aria-hidden", "true"); hush(); if (opener?.isConnected) opener.focus({ preventScroll: true }); draw(); }
const titleBar = (t, c = "Close") => `<div class="top"><h2>${t}</h2><button class="close" data-do="close">${c}</button></div>`, chips = on => `<div class="chips">${TYPES.map(c => `<button data-chip="${c}" aria-pressed="${c === on}">${dot(c)}${c}</button>`).join("")}</div>`;
const alertOf = p => p.sheet ? "From your January sheet." : ACCOUNT(p) === "Cash" ? "You added this yourself." : ACCOUNT(p) === "ICICI 5678" ? `INR ${p.amt.toLocaleString("en-IN")}.00 spent using ICICI Bank Card XX5678 at ${p.payee.toUpperCase()}` : `Rs.${p.amt.toLocaleString("en-IN")}.00 debited from HDFC Bank A/c XX1234 to ${p.payee.toUpperCase()}`;
const SHEETS = {
  add: s => `${titleBar("Add a payment", "Cancel")}<p class="hint extra">Cards and UPI come in by themselves. Use this for cash.</p><p class="big" id="typed">₹0</p>${`<div class="chips" style="flex-wrap:nowrap;overflow-x:auto;margin:8px -20px;padding:2px 20px;flex:none">${TYPES.map(c => `<button data-chip="${c}" aria-pressed="${c === s.cat}" style="flex:none">${dot(c)}${c}</button>`).join("")}</div>`}
    <div class="keys">${[1, 2, 3, 4, 5, 6, 7, 8, 9, "00", 0, "⌫"].map(k => `<button class="key" data-key="${k}"${k === "⌫" ? ' aria-label="Delete last digit"' : ""}>${k}</button>`).join("")}</div><button class="main" data-do="save" disabled style="flex:none">Add payment</button>`,
  pay: s => { const p = S.pays.find(x => x.id === s.id); return `${titleBar(esc(p.payee), "Done")}<p class="big">${rs(p.amt)}</p><p class="hint">${when(p.day)}${p.time ? `, ${p.time}` : ""}</p>${p.check ? `<h2>Not in your sheet</h2><p class="hint">Kere recorded this, but your statement does not show it.</p><div class="opts dark"><button data-do="happened">It happened</button><button data-do="remove">Delete it</button></div>` : ""}<h2>Category</h2>${chips(s.cat)}<button class="switch" role="switch" aria-checked="${s.always}" data-do="always"><span>Always use this for ${esc(p.payee)}</span><i></i></button><button class="switch" role="switch" aria-checked="${!!p.once}" data-do="oneTime"><span>One time. Leave it out of the estimate</span><i></i></button><h2><label for="note">Note</label></h2><input class="find" id="note" maxlength="60" autocomplete="off" placeholder="Anything to remember" value="${esc(p.note || "")}" style="margin-top:6px"><h2>Paid with</h2><p>${esc(ACCOUNT(p))}</p><details><summary>What Kere read</summary><p class="hint">${esc(alertOf(p))}</p></details><h2>Place</h2>${place(p.at) ? `<button class="row" data-place="${p.at}">${pin}<span><b>${esc(placeName(p.at))}</b><small>Where your phone was when the alert came</small></span></button>${ui.map ? "" : SEE(p.at)}<br><button class="link" data-do="noplace">Not here? Remove the place</button>` : `<p class="hint">${p.at === "online" ? "Paid online, so no place was saved." : "No place was saved for this payment."}</p>`}<button class="link" data-do="remove" style="color:#ff8a73">Delete this payment</button><div style="height:70px"></div>`; },
  place: s => { const p = place(s.id), list = [...paysAt(s.id)].sort((a, b) => b.day - a.day); return `${titleBar(esc(placeName(s.id)), "Close")}${p ? `<p class="hint">Where your phone was when each alert came.</p>${ui.map ? "" : SEE(p.id)}` : `<p class="hint">${s.id === "online" ? "Kere does not save where you were for these." : "The phone could not tell where it was, or you removed the place."}</p>`}<h2 style="margin-top:16px">Payments</h2>${list.map(x => `<div class="row"><span><b>${esc(x.payee)}</b><small>${when(x.day)}, ${x.cat.toLowerCase()}</small></span><span class="amt">${rs(x.amt)}</span></div>`).join("")}${p ? `<h2><label for="called">What do you call this place?</label></h2><input class="find" id="called" maxlength="24" autocomplete="off" value="${esc(p.name)}" placeholder="${esc(p.area)}" style="margin:6px 0 10px"><button class="main" data-do="name" style="flex:none">Save name</button><a class="link" target="_blank" rel="noopener" href="https://www.google.com/maps/search/?api=1&query=${onDegrees(p.x, p.y)}">Open in Maps</a><button class="link" data-do="forget" style="color:#ff8a73">Forget this place</button>` : ""}`; },
  setup: () => `${titleBar("Save where I pay", "Not now")}<p>Kere can note where your phone is when a payment alert arrives. Then it can ask better questions and show spending by place.</p><h2>Android will ask twice</h2><ol class="steps"><li><b>While using the app</b><small>Keep “Precise” on, or Kere cannot tell one shop from another.</small></li><li><b>Allow all the time</b><small>This opens Android’s settings. Alerts arrive while Kere is closed, so it needs this to work.</small></li></ol><p class="hint">Only the location goes online, for the map and the place’s name. Your amounts and shops do not.</p><p class="hint" style="margin:8px 0 16px">You can say no. Every payment still counts, only without a place.</p><button class="main" data-do="allow" style="flex:none">Continue</button>`,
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
}
const ACTIONS = {
  add: () => open({ type: "add", amt: "", cat: "Food delivery" }), close, undo() { if (undo) { S = JSON.parse(undo); undo = null; close(); hide(); draw(true); } },
  save() { const s = ui.sheet, amt = +s.amt; if (!amt) return; close(); ui.tab = "home"; change(`${rs(amt)} added to ${s.cat}`, () => S.pays.push({ id: S.next++, day: TODAY, payee: "Cash", cat: s.cat, amt })); $("#view").scrollTop = 0; },
  happened() { const id = ui.sheet.id; close(); if (S.pays.filter(p => p.check).length < 2) ui.filter = "All"; change("Kept as it is", () => delete S.pays.find(x => x.id === id).check); },
  oneTime() { const p = S.pays.find(x => x.id === ui.sheet.id); p.once = !p.once; $("#sheet [data-do=oneTime]").setAttribute("aria-checked", p.once); draw(true); },
  working: () => openPage("working"), pageback: () => backPage(),
  always() { const s = ui.sheet; s.always = !s.always; $("#sheet [data-do=always]").setAttribute("aria-checked", s.always); },
  remove() { const id = ui.sheet.id, p = S.pays.find(x => x.id === id); close(); change(`${p.payee} deleted`, () => S.pays = S.pays.filter(x => x.id !== id)); },
  settings: () => openPage("app-settings"),
  mapback: () => leaveMap(),
  track() { if (S.track) { close(); change("Kere will not save new places", () => S.track = false); } else open({ type: "setup" }); },
  allow() { close(); change("Kere will save where you pay", () => S.track = true); },
  wipe() { close(); change("All saved places deleted", () => { S.places = []; S.pays.forEach(p => { if (p.at !== "online") unplace(p); }); }); },
  noplace() { const id = ui.sheet.id; close(); change("Place removed from this payment", () => unplace(S.pays.find(x => x.id === id))); },
  forget() { const id = ui.sheet.id, n = placeName(id); close(); change(`${n} forgotten`, () => { S.places = S.places.filter(p => p.id !== id); S.pays.forEach(p => { if (p.at === id) unplace(p); }); }); },
  // Giving a place a name that is already used joins the two places.
  name() { const id = ui.sheet.id, name = $("#called").value.trim(); if (!name) return $("#called").focus(); const same = S.places.find(p => p.id !== id && p.name.toLowerCase() === name.toLowerCase()); close(); change(same ? `Joined with ${same.name}` : `Saved as ${name}`, () => { if (same) { S.pays.forEach(p => { if (p.at === id) p.at = same.id; }); S.places = S.places.filter(p => p.id !== id); } else place(id).name = name; }); },
  sample() { change("New alert: ₹340 to Ramesh Kumar", () => { S.ask = S.next; S.pays.push({ id: S.next++, day: TODAY, time: "1:12 pm", payee: "Ramesh Kumar", cat: "Uncategorised", amt: 340, ...(S.track && place("office") ? { at: "office", x: 18760, y: 17440 } : { at: null }) }); }); $("#view").scrollTo({ top: 0, behavior: calm ? "auto" : "smooth" }); },
  plan() { const { name, cut } = ui.sheet; close(); change(cut ? `Plan kept: ${cut}% less on ${name}` : `No cut planned for ${name}`, () => S.plans[name] = cut); },
};
function go(tab) { const same = ui.tab === tab; ui.tab = tab; ui.ghost = 0; hide(); if (!same) { ui.find = ""; ui.filter = "All"; } draw(true); if (same) $("#view").scrollTo({ top: 0, behavior: calm ? "auto" : "smooth" }); }
document.addEventListener("click", e => {
  const b = e.target.closest("button"); if (!b) return; const d = b.dataset;
  if (b.closest("#sum")) return openPage("working");
  if (d.page) { const i = d.page.indexOf(":"); i < 0 ? openPage(d.page) : openPage(d.page.slice(0, i), d.page.slice(i + 1)); }
  else if (d.act) { const i = d.act.indexOf(":"); i < 0 ? ACTS[d.act]() : ACTS[d.act.slice(0, i)](d.act.slice(i + 1)); }
  else if (d.filter) { ui.filter = d.filter; draw(true); }
  else if (d.tab) { if (ui.pages.length) leavePages(); go(d.tab); } else if (d.do) ACTIONS[d.do](); else if (d.cat) openCat(d.cat);
  else if (d.pay) { const p = S.pays.find(x => x.id === +d.pay); open({ type: "pay", id: p.id, cat: p.cat, always: true }); }
  else if (d.map !== undefined) { if (ui.sheet) close(); showMap(d.map || null); }
  else if (d.place) open({ type: "place", id: d.place });
  else if (d.by) { ui.by = d.by; draw(true); }
  else if (d.sort) { const p = S.pays.find(x => x.id === S.ask); change(`${p.payee} set to ${d.sort}`, () => S.pays.find(x => x.id === S.ask).cat = d.sort); }
  else if (d.paid) change(`${d.paid} marked as paid`, () => S.bills.find(x => x.name === d.paid).paid = true);
  else if (d.answer) { const a = d.answer; change(a === "Own transfer" ? "Own transfer. Nothing changes" : a === "Extra income" ? "₹1,200 added to this month’s income" : "₹1,200 taken off your spending", () => { S.asked = true; if (a === "Extra income") S.income += 1200; else if (a !== "Own transfer") S.back += 1200; }); }
  else if (d.key) { const s = ui.sheet; s.amt = d.key === "⌫" ? s.amt.slice(0, -1) : (s.amt + d.key).replace(/^0+/, "").slice(0, 6); ui.ghost = +s.amt; $("#typed").textContent = rs(+s.amt); $("#sheet .main").disabled = !+s.amt; draw(); }
  else if (d.chip) { const s = ui.sheet; s.cat = d.chip; document.querySelectorAll("#sheet [data-chip]").forEach(c => c.setAttribute("aria-pressed", c.dataset.chip === s.cat));
    if (s.type === "pay") { const p = S.pays.find(x => x.id === s.id), same = S.pays.filter(x => x.id === p.id || (s.always && x.payee === p.payee)); if (p.cat !== s.cat) { change(same.length > 1 ? `${same.length} ${p.payee} payments moved to ${s.cat}` : `Moved to ${s.cat}`, () => same.forEach(x => S.pays.find(y => y.id === x.id).cat = s.cat)); } } }
});
document.addEventListener("input", e => { const t = e.target; if ("money" in t.dataset) { const v = t.value.replace(/\D/g, ""); t.value = v ? (+v).toLocaleString("en-IN") : ""; const k = /^(open|shut)(\d)$/.exec(t.id); if (k) { const acc = Object.keys(balances())[k[2]]; balances()[acc][k[1] === "open" ? 0 : 1] = +v; $("#bal" + k[2]).innerHTML = balText(acc); } } else if (t.id === "sure") $("#erase").disabled = t.value !== "DELETE"; else if (t.id === "note") { const p = S.pays.find(x => x.id === ui.sheet.id); p.note = t.value; } else if (t.id === "slide") { t.flow(); $("#can").value = +t.value ? (+t.value).toLocaleString("en-IN") : ""; say(+t.value); } else if (t.id === "can") { const v = t.value.replace(/\D/g, ""); t.value = v ? (+v).toLocaleString("en-IN") : ""; say(+v); } else if (t.id === "find") { ui.find = t.value; const finish = glide(); list(); finish(); draw(); } else if (t.id === "cut") { ui.sheet.cut = +t.value; t.flow(); cutSay(); draw(); } });
document.addEventListener("keydown", e => { if (e.key === "Escape") { if (ui.sheet) close(); else if (ui.pages.length) backPage(); else if (ui.map) leaveMap(); } if (e.key === "Enter" && e.target.id === "can") e.target.blur(); if (e.key === "Enter" && e.target.id === "called") ACTIONS.name(); });
