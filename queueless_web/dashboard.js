/* =====================================================================
 *  QueueLess: staff & admin dashboard (dashboard.html)
 *  Uses the Firebase "compat" SDK loaded by <script> tags, so it works on
 *  Firebase Hosting and also when the file is opened directly.
 *  Same Firestore as the Android app:
 *    staff_order_history / user_orders / priority_queue / normal_queue
 *    assistance_requests / pwd_verification / users / menu_items / verification_log
 * ===================================================================== */
(function () {
"use strict";

const { APP_NAME, CAFE_NAME, PRIORITY_RATIO, LONG_WAIT_MINUTES, DOH_LOOKUP_URL } = window.QL_CONFIG;

/* Small helpers so the code below reads like Firebase's modular API (used in most tutorials),
 * while running on the compat SDK. */
const collection = (database, path) => database.collection(path);
const doc = (ref, path, id) => (id === undefined ? ref.doc() : ref.collection(path).doc(id));
const where = (field, op, value) => ({ field, op, value });
const query = (ref, ...conds) => conds.reduce((q, c) => q.where(c.field, c.op, c.value), ref);
const onSnapshot = (ref, next, error) => ref.onSnapshot(next, error);
const getDoc = (ref) => ref.get();
const getDocs = (ref) => ref.get();
const setDoc = (ref, data, opts) => ref.set(data, opts || {});
const deleteDoc = (ref) => ref.delete();
const writeBatch = (database) => database.batch();
const signOut = (a) => a.signOut();
const createUserWithEmailAndPassword = (a, email, pass) => a.createUserWithEmailAndPassword(email, pass);
const initializeApp = (config, name) => firebase.initializeApp(config, name);
const getAuth = (app) => app.auth();
const deleteApp = (app) => app.delete();

let auth = null;
let db = null;
let firebaseConfig = null;

/* ============================== Helpers ============================== */

const $ = (sel, root = document) => root.querySelector(sel);
const esc = (v) => String(v ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const peso = (n) => "₱" + Number(n || 0).toLocaleString("en-PH", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const round2 = (n) => Math.round((Number(n) || 0) * 100) / 100;
const startOfDay = (daysBack = 0) => { const d = new Date(); d.setHours(0, 0, 0, 0); d.setDate(d.getDate() - daysBack); return d.getTime(); };
const minutesSince = (t) => Math.max(0, Math.floor((Date.now() - (t || Date.now())) / 60000));
const timeStr = (t) => (t ? new Date(t).toLocaleTimeString("en-PH", { hour: "numeric", minute: "2-digit" }) : "—");
const dateTimeStr = (t) => (t ? new Date(t).toLocaleString("en-PH", { month: "short", day: "numeric", hour: "numeric", minute: "2-digit" }) : "—");
const dateStr = (t) => (t ? new Date(t).toLocaleDateString("en-PH", { year: "numeric", month: "short", day: "numeric" }) : "—");
const idKey = (s) => String(s || "").replace(/[^0-9a-z]/gi, "").toUpperCase();
const splitList = (s) => String(s || "").split(",").map((x) => x.trim()).filter(Boolean);
const plural = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;

/** Same status words the app understands (OrderStage.from in the app). */
function stageOf(status) {
  const s = String(status || "").trim().toLowerCase();
  if (["preparing", "in_progress", "cooking"].includes(s)) return "preparing";
  if (["ready", "called", "serving", "now_serving"].includes(s)) return "ready";
  if (["collected", "completed", "done", "served", "claimed"].includes(s)) return "collected";
  if (["cancelled", "canceled", "declined"].includes(s)) return "cancelled";
  return "waiting";
}
const STAGE_LABEL = { waiting: "New", preparing: "Preparing", ready: "Ready", collected: "Collected", cancelled: "Cancelled" };
const isPriority = (o) => o.isPriority === true || o.queueType === "priority";

function friendly(e) {
  const code = e?.code || "";
  const map = {
    "auth/invalid-credential": "Wrong email or password.",
    "auth/wrong-password": "Wrong email or password.",
    "auth/user-not-found": "No account with that email.",
    "auth/invalid-email": "That email address doesn't look right.",
    "auth/too-many-requests": "Too many tries. Wait a minute, then try again.",
    "auth/network-request-failed": "No internet connection.",
    "auth/email-already-in-use": "That email already has an account.",
    "auth/weak-password": "The password needs at least 6 characters.",
    "auth/invalid-api-key": "The Firebase config in firebase-config.js is not correct.",
    "permission-denied": "Firestore refused this. Publish firestore.rules and check this account's role in users/{uid}.",
    "unavailable": "Can't reach Firebase. Check the internet connection.",
    "failed-precondition": "Firestore needs an index. Press F12, open Console, and click the link Firebase shows."
  };
  return map[code] || e?.message || "Something went wrong.";
}

/* Same sample menu as the app (MenuData.kt), used by "Load the sample menu". */
const SAMPLE_MENU = [
  { id: "m1", name: "Chicken Joy Meal", category: "Rice Meals", price: 145, badge: "Best Seller", emoji: "🍗", description: "Crispy fried chicken with steamed rice and gravy.", allergens: ["Wheat", "Soy", "Egg"], requestOptions: ["Extra rice", "Gravy on the side", "No gravy"] },
  { id: "m2", name: "Sweet Spaghetti", category: "Pasta", price: 95, badge: "Classic", emoji: "🍝", description: "Filipino-style sweet tomato sauce with hotdog slices and cheese.", allergens: ["Wheat", "Milk"], requestOptions: ["No hotdog", "Extra cheese", "No cheese"] },
  { id: "m3", name: "Cheesy Burger Steak", category: "Rice Meals", price: 120, badge: "Savory", emoji: "🍔", description: "Beef patty with mushroom gravy and melted cheese, served with rice.", allergens: ["Milk", "Soy", "Wheat"], requestOptions: ["Extra rice", "No mushrooms", "Gravy on the side"] },
  { id: "m4", name: "Crispy Fries (Large)", category: "Sides", price: 75, badge: "Snack", emoji: "🍟", description: "Golden potato fries, lightly salted.", allergens: [], requestOptions: ["No salt", "With ketchup", "With cheese dip"] },
  { id: "m5", name: "Iced Lemon Tea", category: "Drinks", price: 55, badge: "Cold", emoji: "🍋", description: "Freshly brewed black tea with lemon.", allergens: [], requestOptions: ["No ice", "Less ice", "Less sugar", "No sugar"] },
  { id: "m6", name: "Halo-Halo Special", category: "Dessert", price: 110, badge: "Sweet", emoji: "🍧", description: "Shaved ice with sweet beans, fruits, leche flan and ube.", allergens: ["Milk", "Egg"], requestOptions: ["Less ice", "No beans", "Extra leche flan"] }
];
/** Same rule as the app (MenuData.kt discountKind). */
function discountKindOf(it) {
  if (["meal", "drink", "other"].includes(it.kind)) return it.kind;
  const c = String(it.category || "");
  if (/drink|beverage|coffee|tea|juice|shake|soda|smoothie/i.test(c)) return "drink";
  if (/side|dessert|snack|add-?on|extra/i.test(c)) return "other";
  return "meal";
}
const CATEGORY_EMOJI = { "Rice Meals": "🍛", "Pasta": "🍝", "Sides": "🍟", "Drinks": "🥤", "Dessert": "🍧" };

/* =============================== State =============================== */

const state = {
  profile: null,
  view: "orders",
  orders: [],
  help: [],
  pwd: [],
  menu: [],
  staff: [],
  showDone: false,
  pwdTab: "pending",
  report: { range: "today", loading: false, data: null, error: null },
  sound: localStorage.getItem("ql-sound") !== "off",
  newIds: new Set(),
  day: 0
};
let unsubs = [];
let knownOrders = null;
let knownHelp = null;
let dragging = false;
let lastFocus = null;

const isAdmin = () => state.profile?.role === "admin";

/* ======================== Sound and messages ======================== */

let audioCtx = null;
function primeAudio() {
  try {
    audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)();
    audioCtx.resume?.();
  } catch { /* no audio */ }
}
function chime(kind = "order") {
  if (!state.sound || !audioCtx) return;
  const notes = kind === "help" ? [880, 660, 880, 660] : [660, 880];
  notes.forEach((f, i) => {
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    const t = audioCtx.currentTime + i * 0.18;
    osc.type = "sine";
    osc.frequency.value = f;
    gain.gain.setValueAtTime(0.0001, t);
    gain.gain.exponentialRampToValueAtTime(0.25, t + 0.02);
    gain.gain.exponentialRampToValueAtTime(0.0001, t + 0.16);
    osc.connect(gain).connect(audioCtx.destination);
    osc.start(t);
    osc.stop(t + 0.17);
  });
}
function toast(message, kind = "") {
  const el = document.createElement("div");
  el.className = "toast " + kind;
  el.setAttribute("role", kind === "error" ? "alert" : "status");
  el.textContent = message;
  $("#toasts").append(el);
  // Keep at most 3 on screen.
  while ($("#toasts").children.length > 3) $("#toasts").firstElementChild.remove();
  setTimeout(() => el.remove(), kind === "error" ? 8000 : 5000);
}

/* ============================ Sign-in gate ============================ */

document.querySelectorAll("[data-app-name]").forEach((el) => (el.textContent = APP_NAME));
document.querySelectorAll("[data-cafe-name]").forEach((el) => (el.textContent = CAFE_NAME));
document.title = `${APP_NAME} · Staff`;
// Browsers only allow sound after the first tap/keypress.
document.addEventListener("pointerdown", primeAudio, { once: true });
document.addEventListener("keydown", primeAudio, { once: true });

/** Send the user to the login page, with a message it will show. */
async function deny(message) {
  if (message) sessionStorage.setItem("ql-login-msg", message);
  if (auth?.currentUser) await signOut(auth);
  location.replace("login.html");
}

QL.ready.then((fb) => {
  auth = fb.auth;
  db = fb.db;
  firebaseConfig = fb.config;
  auth.onAuthStateChanged(async (user) => {
    stopListeners();
    if (!user) { location.replace("login.html"); return; }
    try {
      const snap = await getDoc(doc(db, "users", user.uid));
      const p = snap.exists ? snap.data() : null;
      if (!p || !["staff", "admin"].includes(p.role)) return deny("This account is not a staff or admin account. Ask the owner/admin.");
      if (p.active === false) return deny("This staff account is turned off. Ask the owner/admin.");
      state.profile = { ...p, uid: user.uid, email: user.email, name: p.fullName || p.firstName || user.email };
      $("#loading").hidden = true;
      $("#app").hidden = false;
      startListeners();
      render();
    } catch (err) {
      deny(friendly(err));
    }
  });
}).catch((err) => {
  $("#loading-text").hidden = true;
  QL.showSetupError(err, $("#loading"));
});

/* ============================ Live data ============================ */

function listen(ref, onData) {
  unsubs.push(onSnapshot(ref, onData, (err) => toast("Live updates stopped: " + friendly(err), "error")));
}
function stopListeners() {
  unsubs.forEach((u) => u());
  unsubs = [];
}

function startListeners() {
  state.day = startOfDay();
  knownOrders = null;
  knownHelp = null;

  // Today's orders (full details live in staff_order_history).
  listen(query(collection(db, "staff_order_history"), where("createdAt", ">=", state.day)), (snap) => {
    const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    if (knownOrders) {
      const fresh = list.filter((o) => !knownOrders.has(o.id));
      fresh.forEach((o) => {
        state.newIds.add(o.id);
        setTimeout(() => state.newIds.delete(o.id), 5000);
      });
      if (fresh.length) {
        chime("order");
        const o = fresh[0];
        toast(fresh.length === 1
          ? `New order ${o.ticketNumber} · Table ${o.tableNumber || "?"}${isPriority(o) ? " · PRIORITY" : ""}`
          : `${fresh.length} new orders`, "alert");
      }
    }
    knownOrders = new Set(list.map((o) => o.id));
    state.orders = list;
    render();
  });

  // "Help" button presses from the app.
  listen(query(collection(db, "assistance_requests"), where("status", "==", "open")), (snap) => {
    const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    if (knownHelp) {
      const fresh = list.filter((h) => !knownHelp.has(h.id));
      if (fresh.length) {
        chime("help");
        toast(`Table ${fresh[0].tableNumber || "?"} needs help: ${fresh[0].requestType || "Please come"}`, "alert");
      }
    }
    knownHelp = new Set(list.map((h) => h.id));
    state.help = list;
    render();
  });

  listen(collection(db, "pwd_verification"), (snap) => {
    state.pwd = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    render();
  });

  listen(collection(db, "menu_items"), (snap) => {
    state.menu = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || String(a.name).localeCompare(String(b.name)));
    render();
  });

  if (isAdmin()) {
    listen(query(collection(db, "users"), where("role", "in", ["staff", "admin"])), (snap) => {
      state.staff = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      render();
    });
  }
}

// Refresh waiting times; restart the "today" listeners after midnight.
setInterval(() => {
  if (!state.profile) return;
  if (startOfDay() !== state.day) {
    stopListeners();
    startListeners();
    return;
  }
  if (state.view === "orders" || state.view === "help") render();
}, 30000);

/* ============================== Render ============================== */

const VIEWS = {
  orders: { label: "Orders", icon: "🧾", render: renderOrders },
  help: { label: "Help requests", icon: "🙋", render: renderHelp },
  pwd: { label: "PWD verification", icon: "♿", render: renderPwd },
  menu: { label: "Menu", icon: "🍽️", render: renderMenu },
  staff: { label: "Staff accounts", icon: "👥", render: renderStaff, admin: true },
  reports: { label: "Reports", icon: "📊", render: renderReports, admin: true }
};

function render() {
  if (!state.profile || dragging) return;
  if (VIEWS[state.view].admin && !isAdmin()) state.view = "orders";

  // Keep keyboard focus on the same button after a live update.
  const f = document.activeElement;
  const focusKey = f && f.closest?.("#view") && f.dataset?.action ? `${f.dataset.action}|${f.dataset.id || ""}` : null;

  renderNav();
  $("#view").innerHTML = VIEWS[state.view].render();

  if (focusKey) {
    const [action, id] = focusKey.split("|");
    const again = [...document.querySelectorAll(`#view [data-action="${action}"]`)].find((el) => (el.dataset.id || "") === id);
    again?.focus();
  }
  if (state.view === "menu" && isAdmin()) wireMenuDrag();

  const waiting = activeOrders().filter((o) => stageOf(o.status) === "waiting").length;
  const attention = waiting + state.help.length;
  document.title = `${attention ? `(${attention}) ` : ""}${APP_NAME} · Staff`;
  $("#sound-btn").textContent = state.sound ? "🔔 Sound on" : "🔕 Sound off";
  $("#sound-btn").setAttribute("aria-pressed", String(state.sound));
}

function renderNav() {
  const counts = {
    orders: activeOrders().filter((o) => stageOf(o.status) === "waiting").length,
    help: state.help.length,
    pwd: pendingPwd().length
  };
  const item = (key) => {
    const v = VIEWS[key];
    const c = counts[key];
    return `<button class="nav-item" data-action="nav" data-view="${key}" ${state.view === key ? 'aria-current="page"' : ""}>
      <span class="ico" aria-hidden="true">${v.icon}</span>${esc(v.label)}
      ${c ? `<span class="count ${key === "help" ? "alert" : ""}">${c}<span class="skip"> waiting</span></span>` : ""}
    </button>`;
  };
  $("#nav").innerHTML =
    `<div class="nav-section">Service</div>${["orders", "help", "pwd", "menu"].map(item).join("")}` +
    (isAdmin() ? `<div class="nav-section">Owner / Admin</div>${["staff", "reports"].map(item).join("")}` : "");
  $("#who").innerHTML = `<b>${esc(state.profile.name)}</b><span class="muted">${isAdmin() ? "Owner / Admin" : "Staff"}</span>`;
}

/* ------------------------------ Orders ------------------------------ */

function activeOrders() {
  return state.orders.filter((o) => ["waiting", "preparing", "ready"].includes(stageOf(o.status)));
}

/** Serving order: PRIORITY_RATIO priority orders, then 1 normal, repeat (oldest first in each queue). */
function servingOrder(list) {
  const byTime = (a, b) => (a.createdAt || 0) - (b.createdAt || 0);
  const pri = list.filter(isPriority).sort(byTime);
  const nor = list.filter((o) => !isPriority(o)).sort(byTime);
  const out = [];
  let streak = 0;
  while (pri.length || nor.length) {
    if (pri.length && (streak < PRIORITY_RATIO || !nor.length)) { out.push(pri.shift()); streak++; }
    else { out.push(nor.shift()); streak = 0; }
  }
  return out;
}

function renderOrders() {
  const active = activeOrders();
  const byStage = (st) => servingOrder(active.filter((o) => stageOf(o.status) === st));
  const done = state.orders
    .filter((o) => !active.includes(o))
    .sort((a, b) => (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0));

  const helpBanner = state.help.length
    ? `<div class="banner help" role="status">🙋 ${plural(state.help.length, "table")} asking for help: ${state.help.map((h) => "Table " + esc(h.tableNumber || "?")).join(", ")}
        <button class="btn btn-sm btn-danger" data-action="nav" data-view="help">See requests</button></div>`
    : "";

  return `
    <div class="view-head">
      <div><h1>Orders</h1><p class="muted">Today · ${esc(CAFE_NAME)} · Serving ${PRIORITY_RATIO} priority : 1 normal</p></div>
      <div class="toolbar"><span class="pill priority">♿ Priority (verified PWD)</span><span class="pill">Normal</span></div>
    </div>
    ${helpBanner}
    <div class="board">
      ${column("New orders", "Collect payment (and check PWD ID), then start preparing. #1 is next to serve.", byStage("waiting"), true)}
      ${column("Preparing", "In the kitchen. Mark ready when done; the customer's phone alerts them.", byStage("preparing"))}
      ${column("Ready to serve", "Bring it to the table, or let the customer show their ticket.", byStage("ready"))}
    </div>
    <div class="done-toggle">
      <button class="btn btn-ghost" data-action="toggle-done" aria-expanded="${state.showDone}">${state.showDone ? "▾" : "▸"} Completed &amp; cancelled today (${done.length})</button>
      ${state.showDone ? doneTable(done) : ""}
    </div>`;
}

function column(title, subtitle, list, numbered = false) {
  return `<section class="col" aria-label="${esc(title)}">
    <div class="col-head"><h2>${esc(title)} <span class="muted">(${list.length})</span></h2></div>
    <p class="muted small" style="margin:0 6px 12px">${esc(subtitle)}</p>
    <div class="col-list">${list.length ? list.map((o, i) => orderCard(o, numbered ? i + 1 : 0)).join("") : `<div class="empty">Nothing here</div>`}</div>
  </section>`;
}

function orderCard(o, position) {
  const st = stageOf(o.status);
  const pri = isPriority(o);
  const paid = o.paymentStatus === "paid";
  const mins = minutesSince(o.createdAt);
  const late = mins >= LONG_WAIT_MINUTES && st !== "ready";
  const method = o.paymentMethod === "gcash" ? "GCash" : "Cash";
  const discount = o.discountApplied ? round2((o.vatExemptAmount || 0) + (o.pwdDiscount || 0)) : 0;
  const items = Array.isArray(o.items) && o.items.length
    ? o.items.map((i) => `<li><b>${esc(i.quantity)}×</b> ${esc(i.name)}${(i.requests || []).length ? `<div class="req">↳ ${i.requests.map(esc).join(" · ")}</div>` : ""}</li>`).join("")
    : `<li>${esc(o.orderSummary || "")}</li>`;
  const notes = Array.isArray(o.accessNotes) ? o.accessNotes : [];

  let pwd = "";
  if (pri) {
    const idState = o.idChecked
      ? `<span class="pill ok">✓ ID checked</span>`
      : o.discountApplied ? `<span class="pill unpaid">Check ID at table</span>` : `<span class="pill warn">No ID · no discount</span>`;
    pwd = `<div class="pwd-row">♿ PWD ID <b>${esc(o.pwdIdNumber || "—")}</b> ${idState}</div>`;
  }

  let actions = "";
  if (st === "waiting") {
    actions = paid
      ? `<button class="btn btn-primary" data-action="start" data-id="${esc(o.id)}">Start preparing</button>`
      : `<button class="btn btn-primary" data-action="pay" data-id="${esc(o.id)}">Collect ${peso(o.totalAmount)}</button>
         <button class="btn btn-outline" disabled title="Collect payment first">Start preparing</button>`;
  } else if (st === "preparing") {
    actions = `<button class="btn btn-primary" data-action="ready" data-id="${esc(o.id)}">Mark ready</button>`;
  } else if (st === "ready") {
    actions = `<button class="btn btn-primary" data-action="collected" data-id="${esc(o.id)}">Served / collected</button>`;
  }
  if (!paid && st !== "waiting") actions += `<button class="btn btn-outline" data-action="pay" data-id="${esc(o.id)}">Collect payment</button>`;
  actions += `<button class="btn btn-ghost btn-sm" data-action="cancel" data-id="${esc(o.id)}">Cancel</button>`;

  return `<article class="order ${pri ? "is-priority" : ""} ${late ? "is-late" : ""} ${state.newIds.has(o.id) ? "is-new" : ""}" aria-label="Ticket ${esc(o.ticketNumber)}">
    <div class="order-top">
      ${position ? `<span class="pos" title="Serving order">#${position}</span>` : ""}
      <span class="ticket">${esc(o.ticketNumber || "—")}</span>
      <div class="right">
        <div class="table-no">Table ${esc(o.tableNumber || "?")}</div>
        <div class="wait ${late ? "late" : ""}">${mins} min${late ? " · long wait" : ""}</div>
      </div>
    </div>
    <div class="order-name">${pri ? `<span class="pill priority">♿ Priority</span> ` : ""}${esc(o.customerName || "Customer")}${o.helperPresent ? ` <span class="pill teal">🤝 With helper</span>` : ""}</div>
    <ul class="order-items">${items}</ul>
    ${notes.length ? `<div class="notes"><b>How to help this customer</b>${notes.map(esc).join("<br>")}</div>` : ""}
    ${pwd}
    <div class="money">
      <span class="total">${peso(o.totalAmount)}</span>
      ${discount ? `<span class="disc">PWD −${peso(discount)}${(o.discountedItems || []).length ? ` on 1 × ${o.discountedItems.map(esc).join(" + 1 × ")}` : ""}</span>` : ""}
      <span class="pill ${paid ? "paid" : "unpaid"}">${paid ? "✓ Paid" : "Unpaid"} · ${method}</span>
    </div>
    <div class="actions">${actions}</div>
  </article>`;
}

function doneTable(list) {
  if (!list.length) return `<div class="empty" style="margin-top:12px">No completed orders yet today.</div>`;
  return `<div class="table-wrap" style="margin-top:12px"><table>
    <thead><tr><th>Ticket</th><th>Table</th><th>Customer</th><th>Total</th><th>Payment</th><th>Status</th><th>Time</th></tr></thead>
    <tbody>${list.map((o) => `<tr>
      <td><b>${esc(o.ticketNumber)}</b> ${isPriority(o) ? `<span class="pill priority">♿</span>` : ""}</td>
      <td>${esc(o.tableNumber || "—")}</td>
      <td>${esc(o.customerName || "")}</td>
      <td>${peso(o.totalAmount)}</td>
      <td><span class="pill ${o.paymentStatus === "paid" ? "paid" : "unpaid"}">${o.paymentStatus === "paid" ? "Paid" : "Unpaid"}</span> ${o.paymentMethod === "gcash" ? "GCash" : "Cash"}</td>
      <td>${esc(STAGE_LABEL[stageOf(o.status)])}${o.cancelReason ? `<div class="small muted">${esc(o.cancelReason)}</div>` : ""}</td>
      <td>${timeStr(o.createdAt)}</td>
    </tr>`).join("")}</tbody></table></div>`;
}

/** Update the order everywhere the app looks: history, the customer's copy, and the queue entry. */
async function updateOrder(o, fields) {
  const data = { ...fields, updatedAt: Date.now(), handledBy: state.profile.name, handledByUid: state.profile.uid };
  const batch = writeBatch(db);
  batch.set(doc(db, "staff_order_history", o.id), data, { merge: true });
  batch.set(doc(db, "user_orders", o.id), data, { merge: true });
  if ("status" in fields) {
    const queue = o.queueCollection || (isPriority(o) ? "priority_queue" : "normal_queue");
    batch.set(doc(db, queue, o.id), { status: fields.status, updatedAt: data.updatedAt }, { merge: true });
  }
  try {
    await batch.commit();
  } catch (e) {
    toast(friendly(e), "error");
    throw e;
  }
}

const findOrder = (id) => state.orders.find((o) => o.id === id);

function openPayModal(o) {
  const pri = isPriority(o);
  const needsIdCheck = pri && o.discountApplied && !o.idChecked;
  const subtotal = Number(o.subtotal ?? o.totalAmount ?? 0);
  const withDiscount = Number(o.totalAmount || 0);

  const body = `
    <dl class="kv">
      <dt>Ticket</dt><dd>${esc(o.ticketNumber)} · Table ${esc(o.tableNumber || "?")}</dd>
      <dt>Customer</dt><dd>${esc(o.customerName || "Customer")}</dd>
      <dt>Order</dt><dd>${esc(o.orderSummary || "")}</dd>
    </dl>
    ${needsIdCheck ? `
      <h3 style="margin:4px 0 8px">1. Check the physical PWD ID</h3>
      <p class="small muted" style="margin:0 0 8px">ID number in the app: <b>${esc(o.pwdIdNumber || "—")}</b>. The law requires the ID for the discount.</p>
      <div class="choice" role="radiogroup" aria-label="PWD ID check">
        <label><input type="radio" name="idcheck" value="ok" checked> ID shown and matches</label>
        <label><input type="radio" name="idcheck" value="none"> No ID shown (remove discount)</label>
      </div>
      <p class="small muted" style="margin:6px 0 14px">Without the ID the order stays in the Priority Queue, but the 20% discount and VAT exemption are removed.</p>
      <h3 style="margin:4px 0 8px">2. Collect payment</h3>` : ""}
    <div class="choice" role="radiogroup" aria-label="Payment method" style="margin-bottom:14px">
      <label><input type="radio" name="method" value="cash" ${o.paymentMethod !== "gcash" ? "checked" : ""}> 💵 Cash</label>
      <label><input type="radio" name="method" value="gcash" ${o.paymentMethod === "gcash" ? "checked" : ""}> 📱 GCash</label>
    </div>
    <div class="stat" style="margin-bottom:14px"><div class="label">Amount to collect</div><div class="value" id="pay-amount">${peso(withDiscount)}</div><div class="sub" id="pay-note"></div></div>
    <label class="field" id="cash-field"><span>Cash received (optional, to compute change)</span><input id="cash-in" type="number" min="0" step="0.01" inputmode="decimal"><span class="hint" id="change"></span></label>`;

  openModal({
    title: `Collect payment · ${o.ticketNumber}`,
    body,
    foot: `<button class="btn btn-ghost" data-action="close-modal">Cancel</button><button class="btn btn-primary btn-big" id="pay-confirm">Mark as paid</button>`,
    onMount(m) {
      const amount = () => (needsIdCheck && m.querySelector('input[name="idcheck"]:checked')?.value === "none" ? subtotal : withDiscount);
      const refresh = () => {
        $("#pay-amount", m).textContent = peso(amount());
        $("#pay-note", m).textContent = amount() !== withDiscount ? "Discount removed: full price." : (o.discountApplied ? "Includes PWD 20% discount and VAT exemption." : "");
        const isCash = m.querySelector('input[name="method"]:checked')?.value === "cash";
        $("#cash-field", m).hidden = !isCash;
        const cash = Number($("#cash-in", m).value || 0);
        $("#change", m).textContent = cash ? (cash >= amount() ? `Change: ${peso(cash - amount())}` : `Short by ${peso(amount() - cash)}`) : "";
      };
      m.addEventListener("input", refresh);
      m.addEventListener("change", refresh);
      refresh();
      $("#pay-confirm", m).addEventListener("click", async (ev) => {
        ev.target.disabled = true;
        const method = m.querySelector('input[name="method"]:checked').value;
        const fields = { paymentStatus: "paid", paymentMethod: method, paidAt: Date.now(), paidBy: state.profile.name, amountPaid: amount() };
        if (needsIdCheck) {
          if (m.querySelector('input[name="idcheck"]:checked').value === "ok") {
            fields.idChecked = true;
          } else {
            Object.assign(fields, {
              idChecked: false, discountApplied: false, vatExemptAmount: 0, pwdDiscount: 0,
              totalAmount: subtotal, discountRemovedReason: "No PWD ID shown",
              discountedItems: [], discountMeal: false, discountDrink: false
            });
          }
        }
        try {
          await updateOrder(o, fields);
          if (fields.discountRemovedReason) await releaseDiscount(o);
          closeModal();
          toast(`${o.ticketNumber} paid · ${peso(amount())} by ${method === "gcash" ? "GCash" : "cash"}`);
        } catch { ev.target.disabled = false; }
      });
    }
  });
}

/**
 * Gives the customer back today's PWD meal/drink discount (1 meal + 1 drink per business day)
 * when the order is cancelled or the discount is removed because no PWD ID was shown.
 */
async function releaseDiscount(o) {
  if (!o.discountApplied || !o.userId || !o.discountDay || !(o.discountMeal || o.discountDrink)) return;
  const ref = doc(db, "pwd_discount_usage", `${o.userId}_${o.discountDay}`);
  try {
    const snap = await getDoc(ref);
    if (!snap.exists) return;
    const u = snap.data();
    const patch = {};
    if (o.discountMeal && u.mealOrderId === o.id) patch.mealOrderId = null;
    if (o.discountDrink && u.drinkOrderId === o.id) patch.drinkOrderId = null;
    if (Object.keys(patch).length) {
      await setDoc(ref, { ...patch, updatedAt: Date.now(), releasedBy: state.profile.name }, { merge: true });
    }
  } catch (e) { toast("Couldn't give back the discount: " + friendly(e), "error"); }
}

function openCancelModal(o) {
  openModal({
    title: `Cancel ${o.ticketNumber}?`,
    body: `<p>The customer's phone will show that the order was cancelled.</p>
      <label class="field"><span>Reason</span>
        <select id="cancel-reason">
          <option>Customer asked to cancel</option>
          <option>Item not available</option>
          <option>Duplicate order</option>
          <option>Customer left</option>
        </select></label>`,
    foot: `<button class="btn btn-ghost" data-action="close-modal">Keep order</button><button class="btn btn-danger" id="cancel-confirm">Cancel order</button>`,
    onMount(m) {
      $("#cancel-confirm", m).addEventListener("click", async () => {
        try {
          await updateOrder(o, { status: "cancelled", cancelledAt: Date.now(), cancelReason: $("#cancel-reason", m).value });
          await releaseDiscount(o);
        } catch { /* toast already shown */ }
        closeModal();
      });
    }
  });
}

/* ------------------------------ Help ------------------------------ */

function renderHelp() {
  const list = [...state.help].sort((a, b) => (a.createdAt || 0) - (b.createdAt || 0));
  return `<div class="view-head"><div><h1>Help requests</h1>
      <p class="muted">Customers who tapped “Help” in the app. Go to the table, then tap Done.</p></div></div>
    ${list.length ? `<div class="list">${list.map((h) => `
      <article class="row-card help-card">
        <div class="table-no"><div class="small">Table</div>${esc(h.tableNumber || "?")}</div>
        <div class="grow">
          <div class="title">${esc(h.requestType || h.message || "Please come")}</div>
          <div class="muted">${esc(h.customerName || "Customer")} · ${minutesSince(h.createdAt)} min ago${h.helperPresent ? " · 🤝 with helper" : ""}</div>
          ${(h.accessNotes || []).length ? `<div class="notes" style="margin-top:8px"><b>How to help</b>${h.accessNotes.map(esc).join("<br>")}</div>` : ""}
        </div>
        <button class="btn btn-primary btn-big" data-action="resolve-help" data-id="${esc(h.id)}">Done</button>
      </article>`).join("")}</div>`
      : `<div class="empty"><span class="big">✅</span>No one is waiting for help.</div>`}`;
}

/* --------------------------- PWD verification --------------------------- */

const pwdRecords = () => state.pwd.filter((p) => p.isPwd || String(p.pwdIdNumber || "").trim());
function pwdState(p) {
  if (p.status === "verified" && p.expiresAt && p.expiresAt < Date.now()) return "expired";
  return p.status || "none";
}
const pendingPwd = () => pwdRecords().filter((p) => pwdState(p) === "pending");
/** The app account (Firebase Auth UID) a verification record belongs to, or null if not linked. */
const accountOf = (p) => p.userId || (/^[A-Za-z0-9]{28}$/.test(p.id) ? p.id : null);
/** Write the same verification result to the record and to pwd_verification/{uid}, which is what the app reads. */
function writeVerification(batch, p, data, userFields) {
  const uid = accountOf(p);
  batch.set(doc(db, "pwd_verification", p.id), data, { merge: true });
  if (uid && uid !== p.id) {
    batch.set(doc(db, "pwd_verification", uid), {
      ...data, userId: uid, isPwd: true,
      firstName: p.firstName || "", middleName: p.middleName || "", lastName: p.lastName || "", email: p.email || ""
    }, { merge: true });
  }
  if (uid) batch.set(doc(db, "users", uid), userFields, { merge: true });
}
const fullNameOf = (p) => [p.firstName, p.middleName, p.lastName].filter(Boolean).join(" ")
  || [p.firstNameMasked, p.middleNameMasked, p.lastNameMasked].filter(Boolean).join(" ") || p.email || "Customer";

function renderPwd() {
  const all = pwdRecords();
  const groups = {
    pending: all.filter((p) => pwdState(p) === "pending"),
    verified: all.filter((p) => pwdState(p) === "verified"),
    other: all.filter((p) => ["declined", "expired", "unverified"].includes(pwdState(p)))
  };
  const tab = (key, label) => `<button class="tab" role="tab" data-action="pwd-tab" data-id="${key}" aria-selected="${state.pwdTab === key}">${label} (${groups[key].length})</button>`;
  const list = groups[state.pwdTab].sort((a, b) => (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0));

  const row = (p) => {
    const st = pwdState(p);
    let info = `Registered ${dateStr(p.createdAt)}`;
    let action = `<button class="btn btn-primary" data-action="verify-pwd" data-id="${esc(p.id)}">Check ID</button>`;
    if (st === "verified") {
      info = `Verified by ${esc(p.verifiedByName || "staff")} on ${dateStr(p.verifiedAt)} · valid until ${dateStr(p.expiresAt)}`;
      action = `<button class="btn btn-outline btn-sm" data-action="recheck-pwd" data-id="${esc(p.id)}">Ask to re-check</button>`;
    } else if (st === "expired") {
      info = `ID expired on ${dateStr(p.expiresAt)}. Must be checked again.`;
      action = `<button class="btn btn-primary" data-action="verify-pwd" data-id="${esc(p.id)}">Check again</button>`;
    } else if (st === "declined") {
      info = `Declined by ${esc(p.verifiedByName || "staff")} · ${esc(p.declineReason || "")}`;
      action = `<button class="btn btn-outline" data-action="verify-pwd" data-id="${esc(p.id)}">Check again</button>`;
    }
    return `<article class="row-card">
      <div class="menu-emoji" style="background:var(--indigo-soft)" aria-hidden="true">♿</div>
      <div class="grow">
        <div class="title">${esc(fullNameOf(p))} <span class="pill ${st === "verified" ? "ok" : st === "pending" ? "unpaid" : "warn"}">${esc(st)}</span></div>
        <div class="muted">PWD ID <b>${esc(p.pwdIdNumber || "—")}</b> · ${esc(p.email || "")}</div>
        ${accountOf(p) ? "" : `<div class="small" style="color:var(--red);font-weight:700">⚠ Not linked to an app account (no userId). The app can't see this record.</div>`}
        ${p.botNotes ? `<div class="small muted">🤖 ${esc(p.botNotes)}</div>` : ""}
        <div class="small muted">${info}</div>
      </div>
      ${action}
    </article>`;
  };

  return `<div class="view-head"><div><h1>PWD verification</h1>
      <p class="muted">Check the customer's physical PWD ID card. Verified accounts get Priority Queueing and the discount until the ID expires.</p></div>
      <div class="tabs" role="tablist">${tab("pending", "Waiting")}${tab("verified", "Verified")}${tab("other", "Declined / expired")}</div></div>
    ${list.length ? `<div class="list">${list.map(row).join("")}</div>`
      : `<div class="empty"><span class="big">${state.pwdTab === "pending" ? "✅" : "📭"}</span>${state.pwdTab === "pending" ? "No accounts waiting for verification." : "Nothing here yet."}</div>`}`;
}

function openVerifyModal(p) {
  const today = new Date().toISOString().slice(0, 10);
  openModal({
    title: "Check PWD ID",
    body: `
      <dl class="kv">
        <dt>Name in the app</dt><dd>${esc(fullNameOf(p))}</dd>
        <dt>PWD ID in the app</dt><dd>${esc(p.pwdIdNumber || "—")}</dd>
        <dt>Email</dt><dd>${esc(p.email || "—")}</dd>
        ${p.botNotes ? `<dt>DOH bot</dt><dd>${esc(p.botNotes)}</dd>` : ""}
      </dl>
      ${accountOf(p) ? "" : `<p class="form-error">This record has no <b>userId</b>, so it isn't linked to any app account. Approving it won't change anything in the app. Ask the customer to register in the app with “I am a PWD” turned on.</p>`}
      <p style="margin-top:0">Ask the customer for their <b>physical PWD ID card</b>.</p>
      <label class="field"><span>Type the ID number printed on the card</span>
        <input id="v-id" autocomplete="off" spellcheck="false">
        <span class="match" id="v-match" aria-live="polite"></span></label>
      <label class="check" id="v-fix-wrap" hidden><input type="checkbox" id="v-fix"> The app has a typo. Use the number on the card.</label>
      <label class="check"><input type="checkbox" id="v-name"> The name and photo on the card match the customer</label>
      <label class="field"><span>Expiry date on the card</span>
        <input id="v-exp" type="date" min="${today}">
        <span class="hint">Verified until this date. After it, the customer must be checked again.</span></label>
      <p class="small muted">Optional: <a href="${esc(DOH_LOOKUP_URL)}" target="_blank" rel="noopener">DOH PWD ID lookup ↗</a>.
        DOH says an ID that shows “no records found” there can still be valid. The physical card is what counts.</p>
      <label class="field"><span>If you decline, why?</span>
        <select id="v-reason">
          <option value="">Choose a reason…</option>
          <option>ID number does not match</option>
          <option>Name or photo does not match</option>
          <option>ID card is expired</option>
          <option>No ID card shown</option>
        </select></label>
      <p id="v-error" class="form-error" role="alert" hidden></p>`,
    foot: `<button class="btn btn-danger" id="v-decline">Decline</button><button class="btn btn-primary btn-big" id="v-approve">Approve &amp; verify</button>`,
    onMount(m) {
      const typed = () => $("#v-id", m).value;
      const matches = () => idKey(typed()) && idKey(typed()) === idKey(p.pwdIdNumber);
      const showError = (msg) => { const el = $("#v-error", m); el.textContent = msg; el.hidden = !msg; };
      m.addEventListener("change", () => showError(""));
      $("#v-id", m).addEventListener("input", () => {
        const el = $("#v-match", m);
        if (!typed().trim()) { el.textContent = ""; el.className = "match"; $("#v-fix-wrap", m).hidden = true; return; }
        el.textContent = matches() ? "✓ Matches the number in the app" : "✗ Does not match the number in the app";
        el.className = "match " + (matches() ? "yes" : "no");
        $("#v-fix-wrap", m).hidden = matches();
      });

      const log = (batch, decision, extra) => {
        batch.set(doc(collection(db, "verification_log")), {
          userId: accountOf(p) || p.id, customerName: fullNameOf(p), pwdIdNumber: extra.pwdIdNumber || p.pwdIdNumber || "",
          decision, reason: extra.declineReason || "", expiresAt: extra.expiresAt || 0,
          staffName: state.profile.name, staffUid: state.profile.uid, at: Date.now()
        });
      };

      $("#v-approve", m).addEventListener("click", async (ev) => {
        const useCard = $("#v-fix", m).checked;
        if (!typed().trim()) return showError("Type the ID number from the card.");
        if (!matches() && !useCard) return showError("The numbers don't match. Tick “Use the number on the card” if the app has a typo, or decline.");
        if (!$("#v-name", m).checked) return showError("Confirm that the name and photo match.");
        const exp = $("#v-exp", m).value;
        if (!exp) return showError("Enter the expiry date on the card.");
        const expiresAt = new Date(exp + "T23:59:59").getTime();
        if (expiresAt < Date.now()) return showError("This ID is expired. Decline with “ID card is expired”.");
        const finalId = useCard && !matches() ? typed().trim() : (p.pwdIdNumber || typed().trim());
        ev.target.disabled = true;
        const now = Date.now();
        const batch = writeBatch(db);
        writeVerification(batch, p, {
          status: "verified", pwdIdNumber: finalId, expiresAt, verifiedAt: now, updatedAt: now,
          verifiedByName: state.profile.name, verifiedByUid: state.profile.uid, declineReason: ""
        }, { pwdStatus: "verified", pwdIdNumber: finalId, pwdExpiresAt: expiresAt });
        log(batch, "verified", { pwdIdNumber: finalId, expiresAt });
        try {
          await batch.commit();
          closeModal();
          toast(`${fullNameOf(p)} is verified until ${dateStr(expiresAt)}.`);
        } catch (e) { ev.target.disabled = false; showError(friendly(e)); }
      });

      $("#v-decline", m).addEventListener("click", async (ev) => {
        const reason = $("#v-reason", m).value;
        if (!reason) return showError("Choose a reason for declining.");
        ev.target.disabled = true;
        const now = Date.now();
        const batch = writeBatch(db);
        writeVerification(batch, p, {
          status: "declined", declineReason: reason, verifiedAt: now, updatedAt: now,
          verifiedByName: state.profile.name, verifiedByUid: state.profile.uid
        }, { pwdStatus: "declined" });
        log(batch, "declined", { declineReason: reason });
        try {
          await batch.commit();
          closeModal();
          toast(`Declined: ${reason}.`);
        } catch (e) { ev.target.disabled = false; showError(friendly(e)); }
      });
    }
  });
}

/* ------------------------------ Menu ------------------------------ */

function renderMenu() {
  const admin = isAdmin();
  const items = state.menu;
  const head = `<div class="view-head"><div><h1>Menu</h1>
      <p class="muted">${admin
        ? "Drag ⠿ or use ↑ ↓ to set the order customers see. Every change shows in the app right away."
        : "Switch items off when they are sold out. The app updates right away."}</p></div>
      ${admin ? `<div class="toolbar"><button class="btn btn-primary" data-action="menu-add">+ Add item</button></div>` : ""}</div>`;

  if (!items.length) {
    return head + `<div class="empty"><span class="big">🍽️</span>
      The menu is empty, so the app is showing its built-in sample menu.<br><br>
      ${admin ? `<button class="btn btn-outline" data-action="menu-sample">Load the sample menu</button>
                 <button class="btn btn-primary" data-action="menu-add">+ Add item</button>` : "Ask the admin to set up the menu."}</div>`;
  }

  const row = (it, i) => {
    const available = it.available !== false;
    const allergens = Array.isArray(it.allergens) && it.allergens.length ? ` · Contains ${it.allergens.map(esc).join(", ")}` : "";
    const kindLabel = { meal: "PWD meal", drink: "PWD drink", other: "No PWD discount" }[discountKindOf(it)];
    return `<div class="menu-row ${available ? "" : "sold-out"}" ${admin ? 'draggable="true"' : ""} data-id="${esc(it.id)}">
      ${admin ? `<span class="handle" aria-hidden="true" title="Drag to move">⠿</span>` : ""}
      <div class="menu-emoji" aria-hidden="true">${esc(it.emoji || CATEGORY_EMOJI[it.category] || "🍽️")}</div>
      <div class="grow">
        <div class="menu-name">${esc(it.name)} ${it.badge ? `<span class="pill teal">${esc(it.badge)}</span>` : ""}</div>
        <div class="menu-cat">${esc(it.category || "Other")} · ${kindLabel}${allergens}</div>
      </div>
      <div class="menu-price">${peso(it.price)}</div>
      <label class="switch" title="Available to order">
        <input type="checkbox" data-change="toggle-available" data-id="${esc(it.id)}" ${available ? "checked" : ""}>
        <span class="track"></span><span>${available ? "Available" : "Sold out"}</span>
      </label>
      ${admin ? `
        <button class="btn btn-ghost icon-btn" data-action="menu-up" data-id="${esc(it.id)}" aria-label="Move ${esc(it.name)} up" ${i === 0 ? "disabled" : ""}>↑</button>
        <button class="btn btn-ghost icon-btn" data-action="menu-down" data-id="${esc(it.id)}" aria-label="Move ${esc(it.name)} down" ${i === items.length - 1 ? "disabled" : ""}>↓</button>
        <button class="btn btn-outline btn-sm" data-action="menu-edit" data-id="${esc(it.id)}">Edit</button>
        <button class="btn btn-ghost btn-sm" data-action="menu-delete" data-id="${esc(it.id)}" aria-label="Delete ${esc(it.name)}">🗑</button>` : ""}
    </div>`;
  };
  return head + `<div class="list" id="menu-list">${items.map(row).join("")}</div>`;
}

async function saveMenuOrder(list) {
  const batch = writeBatch(db);
  let changed = 0;
  list.forEach((it, i) => {
    if (it.sortOrder !== i + 1) {
      batch.set(doc(db, "menu_items", it.id), { sortOrder: i + 1, updatedAt: Date.now() }, { merge: true });
      changed++;
    }
  });
  if (!changed) return;
  try { await batch.commit(); } catch (e) { toast(friendly(e), "error"); }
}

function moveMenuItem(id, delta) {
  const list = [...state.menu];
  const i = list.findIndex((x) => x.id === id);
  const j = i + delta;
  if (i < 0 || j < 0 || j >= list.length) return;
  [list[i], list[j]] = [list[j], list[i]];
  state.menu = list;
  render();
  saveMenuOrder(list);
}

function wireMenuDrag() {
  const listEl = $("#menu-list");
  if (!listEl) return;
  let dragId = null;
  const clearMarks = () => listEl.querySelectorAll(".drop-before,.drop-after").forEach((el) => el.classList.remove("drop-before", "drop-after"));
  listEl.addEventListener("dragstart", (e) => {
    const row = e.target.closest(".menu-row");
    if (!row) return;
    dragId = row.dataset.id;
    dragging = true;
    row.classList.add("dragging");
    e.dataTransfer.effectAllowed = "move";
    e.dataTransfer.setData("text/plain", dragId);
  });
  listEl.addEventListener("dragover", (e) => {
    const row = e.target.closest(".menu-row");
    if (!row || !dragId) return;
    e.preventDefault();
    clearMarks();
    const r = row.getBoundingClientRect();
    row.classList.add(e.clientY < r.top + r.height / 2 ? "drop-before" : "drop-after");
  });
  listEl.addEventListener("drop", (e) => {
    e.preventDefault();
    const row = e.target.closest(".menu-row");
    if (!row || !dragId || row.dataset.id === dragId) return;
    const before = row.classList.contains("drop-before");
    const list = state.menu.filter((x) => x.id !== dragId);
    const moved = state.menu.find((x) => x.id === dragId);
    let idx = list.findIndex((x) => x.id === row.dataset.id);
    if (!before) idx += 1;
    list.splice(idx, 0, moved);
    state.menu = list;
    saveMenuOrder(list);
  });
  listEl.addEventListener("dragend", () => {
    dragId = null;
    dragging = false;
    clearMarks();
    render();
  });
}

function openMenuEditor(item) {
  const it = item || { available: true, allergens: [], requestOptions: [] };
  const categories = [...new Set([...Object.keys(CATEGORY_EMOJI), ...state.menu.map((m) => m.category).filter(Boolean)])];
  openModal({
    title: item ? `Edit ${item.name}` : "Add menu item",
    body: `
      <div class="grid-2">
        <label class="field"><span>Name *</span><input id="f-name" value="${esc(it.name)}" maxlength="60"></label>
        <label class="field"><span>Price (₱) *</span><input id="f-price" type="number" min="0" step="0.01" inputmode="decimal" value="${esc(it.price ?? "")}"></label>
        <label class="field"><span>Category *</span><input id="f-cat" list="cat-list" value="${esc(it.category)}">
          <datalist id="cat-list">${categories.map((c) => `<option value="${esc(c)}">`).join("")}</datalist></label>
        <label class="field"><span>Picture (emoji)</span><input id="f-emoji" value="${esc(it.emoji)}" maxlength="8" placeholder="🍗">
          <span class="hint">Shown big in the app's picture menu.</span></label>
      </div>
      <label class="field"><span>PWD daily discount type</span>
        <select id="f-kind">
          <option value="" ${!it.kind ? "selected" : ""}>Automatic (from category: Drinks → drink, Sides/Dessert → none, others → meal)</option>
          <option value="meal" ${it.kind === "meal" ? "selected" : ""}>Meal (1 meal per day gets 20% off)</option>
          <option value="drink" ${it.kind === "drink" ? "selected" : ""}>Drink (1 drink per day gets 20% off)</option>
          <option value="other" ${it.kind === "other" ? "selected" : ""}>Not discounted (sides, desserts, add-ons)</option>
        </select>
        <span class="hint">Verified PWDs get 20% + VAT exemption on 1 meal and 1 drink per day (resets 9:00 AM).</span></label>
      <label class="field"><span>Short label</span><input id="f-badge" value="${esc(it.badge)}" maxlength="20" placeholder="Best Seller"></label>
      <label class="field"><span>Description</span><textarea id="f-desc" maxlength="200">${esc(it.description)}</textarea>
        <span class="hint">Plain words. The app reads this aloud for customers who need it.</span></label>
      <label class="field"><span>Allergens (comma-separated)</span><input id="f-allergens" value="${esc((it.allergens || []).join(", "))}" placeholder="Milk, Egg, Wheat">
        <span class="hint">Shown to customers as information from the cafe.</span></label>
      <label class="field"><span>Request cards (comma-separated)</span><input id="f-requests" value="${esc((it.requestOptions || []).join(", "))}" placeholder="No ice, Less sugar">
        <span class="hint">Customers tap these instead of speaking. “Cut into small pieces”, “Bring a straw”, etc. are added automatically.</span></label>
      <label class="check"><input type="checkbox" id="f-available" ${it.available !== false ? "checked" : ""}> Available to order</label>
      <p id="f-error" class="form-error" role="alert" hidden></p>`,
    foot: `<button class="btn btn-ghost" data-action="close-modal">Cancel</button><button class="btn btn-primary" id="f-save">${item ? "Save changes" : "Add to menu"}</button>`,
    onMount(m) {
      $("#f-save", m).addEventListener("click", async (ev) => {
        const name = $("#f-name", m).value.trim();
        const price = Number($("#f-price", m).value);
        const category = $("#f-cat", m).value.trim();
        const err = $("#f-error", m);
        const fail = (msg) => { err.textContent = msg; err.hidden = false; };
        if (!name) return fail("Type the item name.");
        if (!category) return fail("Type or pick a category.");
        if (!(price > 0)) return fail("Type a price above ₱0.");
        ev.target.disabled = true;
        const data = {
          name, category, price: round2(price),
          emoji: $("#f-emoji", m).value.trim() || CATEGORY_EMOJI[category] || "🍽️",
          badge: $("#f-badge", m).value.trim(),
          description: $("#f-desc", m).value.trim(),
          allergens: splitList($("#f-allergens", m).value),
          requestOptions: splitList($("#f-requests", m).value),
          available: $("#f-available", m).checked,
          kind: $("#f-kind", m).value,
          sortOrder: item?.sortOrder ?? (Math.max(0, ...state.menu.map((x) => x.sortOrder || 0)) + 1),
          updatedAt: Date.now(),
          updatedBy: state.profile.name
        };
        try {
          const ref = item ? doc(db, "menu_items", item.id) : doc(collection(db, "menu_items"));
          await setDoc(ref, data, { merge: true });
          closeModal();
          toast(item ? `Saved ${name}.` : `${name} added to the menu.`);
        } catch (e) { ev.target.disabled = false; fail(friendly(e)); }
      });
    }
  });
}

/* ------------------------------ Staff ------------------------------ */

function renderStaff() {
  const list = [...state.staff].sort((a, b) => (a.role === b.role ? String(a.fullName).localeCompare(String(b.fullName)) : a.role === "admin" ? -1 : 1));
  return `<div class="view-head"><div><h1>Staff accounts</h1>
      <p class="muted">Each staff member has their own login, so every PWD verification and payment is traceable.</p></div>
      <div class="toolbar"><button class="btn btn-primary" data-action="staff-add">+ Add staff account</button></div></div>
    <div class="table-wrap"><table>
      <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Can sign in</th><th>Added</th></tr></thead>
      <tbody>${list.map((s) => {
        const me = s.id === state.profile.uid;
        return `<tr>
          <td><b>${esc(s.fullName || s.firstName || "—")}</b>${me ? ` <span class="pill teal">You</span>` : ""}</td>
          <td>${esc(s.email || "—")}</td>
          <td>${me ? (s.role === "admin" ? "Owner / Admin" : "Staff") : `<select data-change="staff-role" data-id="${esc(s.id)}" aria-label="Role of ${esc(s.fullName || s.email)}" style="min-height:38px;padding:4px 8px;width:auto">
              <option value="staff" ${s.role === "staff" ? "selected" : ""}>Staff</option>
              <option value="admin" ${s.role === "admin" ? "selected" : ""}>Owner / Admin</option></select>`}</td>
          <td>${me ? "Yes" : `<label class="switch"><input type="checkbox" data-change="staff-active" data-id="${esc(s.id)}" ${s.active !== false ? "checked" : ""} aria-label="${esc(s.fullName || s.email)} can sign in"><span class="track"></span><span>${s.active !== false ? "Yes" : "Turned off"}</span></label>`}</td>
          <td>${dateStr(s.createdAt)}</td>
        </tr>`;
      }).join("")}</tbody></table></div>`;
}

function openStaffModal() {
  openModal({
    title: "Add staff account",
    body: `
      <label class="field"><span>Full name *</span><input id="s-name" autocomplete="off"></label>
      <label class="field"><span>Email *</span><input id="s-email" type="email" autocomplete="off"></label>
      <label class="field"><span>Temporary password *</span><input id="s-pass" type="text" autocomplete="off" minlength="6">
        <span class="hint">At least 6 characters. Give it to them privately; they can change it with “Forgot password?”.</span></label>
      <label class="field"><span>Role</span><select id="s-role"><option value="staff">Staff</option><option value="admin">Owner / Admin</option></select></label>
      <p id="s-error" class="form-error" role="alert" hidden></p>`,
    foot: `<button class="btn btn-ghost" data-action="close-modal">Cancel</button><button class="btn btn-primary" id="s-save">Create account</button>`,
    onMount(m) {
      $("#s-save", m).addEventListener("click", async (ev) => {
        const name = $("#s-name", m).value.trim();
        const email = $("#s-email", m).value.trim();
        const pass = $("#s-pass", m).value;
        const role = $("#s-role", m).value;
        const err = $("#s-error", m);
        const fail = (msg) => { err.textContent = msg; err.hidden = false; };
        if (!name || !email) return fail("Type the name and email.");
        if (pass.length < 6) return fail("The password needs at least 6 characters.");
        ev.target.disabled = true;
        ev.target.textContent = "Creating…";
        // A second Firebase app creates the account, so the admin stays signed in.
        const secondary = initializeApp(firebaseConfig, "create-staff-" + Date.now());
        try {
          const secondaryAuth = getAuth(secondary);
          const cred = await createUserWithEmailAndPassword(secondaryAuth, email, pass);
          await setDoc(doc(db, "users", cred.user.uid), {
            uid: cred.user.uid, fullName: name, firstName: name.split(" ")[0], email, role,
            active: true, createdAt: Date.now(), createdBy: state.profile.name
          });
          await signOut(secondaryAuth);
          closeModal();
          toast(`Account created for ${name}.`);
        } catch (e) {
          fail(friendly(e));
          ev.target.disabled = false;
          ev.target.textContent = "Create account";
        } finally {
          deleteApp(secondary).catch(() => {});
        }
      });
    }
  });
}

/* ------------------------------ Reports ------------------------------ */

const RANGES = { today: { label: "Today", days: 0 }, week: { label: "Last 7 days", days: 6 }, month: { label: "Last 30 days", days: 29 } };

async function loadReport() {
  const r = state.report;
  const from = startOfDay(RANGES[r.range].days);
  r.loading = true;
  r.error = null;
  render();
  try {
    const [ordersSnap, logSnap] = await Promise.all([
      getDocs(query(collection(db, "staff_order_history"), where("createdAt", ">=", from))),
      getDocs(query(collection(db, "verification_log"), where("at", ">=", from)))
    ]);
    r.data = buildReport(
      ordersSnap.docs.map((d) => ({ id: d.id, ...d.data() })),
      logSnap.docs.map((d) => ({ id: d.id, ...d.data() }))
    );
  } catch (e) {
    r.error = friendly(e);
  } finally {
    r.loading = false;
    render();
  }
}

function buildReport(orders, log) {
  const valid = orders.filter((o) => stageOf(o.status) !== "cancelled");
  const paid = valid.filter((o) => o.paymentStatus === "paid");
  const sum = (arr, f) => round2(arr.reduce((t, x) => t + (Number(f(x)) || 0), 0));
  const waitsOf = (arr) => arr.filter((o) => o.readyAt && o.createdAt).map((o) => (o.readyAt - o.createdAt) / 60000);
  const avg = (a) => (a.length ? a.reduce((x, y) => x + y, 0) / a.length : null);
  const pri = valid.filter(isPriority);
  const nor = valid.filter((o) => !isPriority(o));
  const items = {};
  valid.forEach((o) => (o.items || []).forEach((i) => {
    const k = i.name || "?";
    items[k] = items[k] || { name: k, qty: 0, sales: 0 };
    items[k].qty += Number(i.quantity) || 0;
    items[k].sales += Number(i.lineTotal) || 0;
  }));
  const allWaits = waitsOf(valid);
  return {
    orders, log: [...log].sort((a, b) => b.at - a.at),
    count: valid.length,
    cancelled: orders.length - valid.length,
    sales: sum(paid, (o) => o.totalAmount),
    unpaid: valid.length - paid.length,
    avgOrder: paid.length ? sum(paid, (o) => o.totalAmount) / paid.length : 0,
    cash: sum(paid.filter((o) => o.paymentMethod !== "gcash"), (o) => o.totalAmount),
    gcash: sum(paid.filter((o) => o.paymentMethod === "gcash"), (o) => o.totalAmount),
    priority: pri.length,
    discounts: sum(paid.filter((o) => o.discountApplied), (o) => (o.vatExemptAmount || 0) + (o.pwdDiscount || 0)),
    discountRemoved: valid.filter((o) => o.discountRemovedReason).length,
    waitAll: avg(allWaits),
    waitMax: allWaits.length ? Math.max(...allWaits) : null,
    waitPri: avg(waitsOf(pri)),
    waitNor: avg(waitsOf(nor)),
    topItems: Object.values(items).sort((a, b) => b.qty - a.qty).slice(0, 8),
    verified: log.filter((l) => l.decision === "verified").length,
    declined: log.filter((l) => l.decision === "declined").length
  };
}

function renderReports() {
  const r = state.report;
  const tabs = Object.entries(RANGES).map(([k, v]) =>
    `<button class="tab" role="tab" data-action="report-range" data-id="${k}" aria-selected="${r.range === k}">${v.label}</button>`).join("");
  const head = `<div class="view-head"><div><h1>Reports</h1><p class="muted">Sales, PWD orders and discounts, waiting times, and who verified which PWD accounts.</p></div>
    <div class="toolbar"><div class="tabs" role="tablist">${tabs}</div>
      <button class="btn btn-ghost" data-action="report-refresh">↻ Refresh</button></div></div>`;
  if (r.loading && !r.data) return head + `<div class="empty">Loading…</div>`;
  if (r.error) return head + `<p class="form-error">${esc(r.error)}</p>`;
  const d = r.data;
  if (!d) return head + `<div class="empty">Choose a range above.</div>`;
  const mins = (m) => (m == null ? "—" : `${Math.round(m)} min`);
  const stat = (label, value, sub = "") => `<div class="stat"><div class="label">${label}</div><div class="value">${value}</div>${sub ? `<div class="sub">${sub}</div>` : ""}</div>`;
  const maxQty = Math.max(1, ...d.topItems.map((i) => i.qty));

  return head + `
    <div class="section"><h2>Sales summary</h2><div class="stats">
      ${stat("Paid sales", peso(d.sales), `${plural(d.count, "order")} · ${d.unpaid} unpaid`)}
      ${stat("Average order", peso(d.avgOrder))}
      ${stat("Cash", peso(d.cash))}
      ${stat("GCash", peso(d.gcash))}
      ${stat("Cancelled", d.cancelled)}
    </div></div>

    <div class="section"><h2>PWD orders and discounts</h2><div class="stats">
      ${stat("Priority (PWD) orders", d.priority, d.count ? `${Math.round((d.priority / d.count) * 100)}% of orders` : "")}
      ${stat("Discounts given", peso(d.discounts), "20% + VAT exemption, paid orders")}
      ${stat("Discount removed", d.discountRemoved, "No PWD ID shown")}
      ${stat("Accounts verified", d.verified, `${d.declined} declined`)}
    </div></div>

    <div class="section"><h2>Waiting time (order to ready)</h2><div class="stats">
      ${stat("Average", mins(d.waitAll))}
      ${stat("Priority queue", mins(d.waitPri))}
      ${stat("Normal queue", mins(d.waitNor))}
      ${stat("Longest", mins(d.waitMax))}
    </div></div>

    <div class="section"><h2>Top items</h2>
      ${d.topItems.length ? `<div class="table-wrap"><table><thead><tr><th>Item</th><th>Sold</th><th style="width:40%"></th><th>Sales</th></tr></thead><tbody>
        ${d.topItems.map((i) => `<tr><td>${esc(i.name)}</td><td>${i.qty}</td><td><div class="bar" aria-hidden="true"><span style="width:${Math.round((i.qty / maxQty) * 100)}%"></span></div></td><td>${peso(i.sales)}</td></tr>`).join("")}
      </tbody></table></div>` : `<div class="empty">No orders in this range.</div>`}</div>

    <div class="section"><div class="view-head" style="margin-bottom:12px"><h2>PWD verification log</h2>
        <div class="toolbar"><button class="btn btn-outline btn-sm" data-action="export-orders">⬇ Orders CSV</button>
        <button class="btn btn-outline btn-sm" data-action="export-log">⬇ Verification log CSV</button></div></div>
      ${d.log.length ? `<div class="table-wrap"><table><thead><tr><th>When</th><th>Customer</th><th>PWD ID</th><th>Decision</th><th>Staff</th></tr></thead><tbody>
        ${d.log.map((l) => `<tr><td>${dateTimeStr(l.at)}</td><td>${esc(l.customerName)}</td><td>${esc(l.pwdIdNumber)}</td>
          <td><span class="pill ${l.decision === "verified" ? "ok" : "warn"}">${esc(l.decision)}</span>${l.reason ? `<div class="small muted">${esc(l.reason)}</div>` : ""}${l.expiresAt ? `<div class="small muted">until ${dateStr(l.expiresAt)}</div>` : ""}</td>
          <td>${esc(l.staffName)}</td></tr>`).join("")}
      </tbody></table></div>` : `<div class="empty">No verifications in this range.</div>`}</div>`;
}

function downloadCsv(filename, rows) {
  const cell = (v) => {
    const s = String(v ?? "");
    return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  const csv = "﻿" + rows.map((r) => r.map(cell).join(",")).join("\n");
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const a = Object.assign(document.createElement("a"), { href: url, download: filename });
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/* ============================== Modal ============================== */

function openModal({ title, body, foot, onMount }) {
  lastFocus = document.activeElement;
  $("#modal-root").innerHTML = `<div class="modal-backdrop">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="m-title">
      <div class="modal-head"><h2 id="m-title">${esc(title)}</h2>
        <button class="btn btn-ghost icon-btn" data-action="close-modal" aria-label="Close">✕</button></div>
      <div class="modal-body">${body}</div>
      <div class="modal-foot">${foot}</div>
    </div></div>`;
  const m = $("#modal-root .modal");
  onMount?.(m);
  (m.querySelector(".modal-body input:not([type=radio]):not([type=checkbox]), .modal-body select, .modal-foot .btn-primary") || m).focus();
}
function closeModal() {
  $("#modal-root").innerHTML = "";
  lastFocus?.focus?.();
}
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && $("#modal-root").children.length) closeModal();
});

/* ============================== Actions ============================== */

const ACTIONS = {
  "nav": (d) => {
    state.view = d.view;
    render();
    $("#view").focus();
    window.scrollTo(0, 0);
    if (d.view === "reports" && !state.report.data) loadReport();
  },
  "sign-out": () => signOut(auth),
  "toggle-sound": () => {
    state.sound = !state.sound;
    localStorage.setItem("ql-sound", state.sound ? "on" : "off");
    primeAudio();
    if (state.sound) chime("order");
    render();
  },
  "close-modal": () => closeModal(),
  "toggle-done": () => { state.showDone = !state.showDone; render(); },

  "pay": (d) => { const o = findOrder(d.id); if (o) openPayModal(o); },
  "start": (d) => { const o = findOrder(d.id); if (o) updateOrder(o, { status: "preparing", preparingAt: Date.now() }).catch(() => {}); },
  "ready": (d) => {
    const o = findOrder(d.id);
    if (o) updateOrder(o, { status: "ready", readyAt: Date.now() }).then(() => toast(`${o.ticketNumber} is ready. The customer's phone is alerting them.`)).catch(() => {});
  },
  "collected": (d) => { const o = findOrder(d.id); if (o) updateOrder(o, { status: "collected", collectedAt: Date.now() }).catch(() => {}); },
  "cancel": (d) => { const o = findOrder(d.id); if (o) openCancelModal(o); },

  "resolve-help": async (d) => {
    try {
      await setDoc(doc(db, "assistance_requests", d.id), {
        status: "resolved", resolvedAt: Date.now(), resolvedBy: state.profile.name
      }, { merge: true });
    } catch (e) { toast(friendly(e), "error"); }
  },

  "pwd-tab": (d) => { state.pwdTab = d.id; render(); },
  "verify-pwd": (d) => { const p = state.pwd.find((x) => x.id === d.id); if (p) openVerifyModal(p); },
  "recheck-pwd": async (d) => {
    const p = state.pwd.find((x) => x.id === d.id);
    if (!p || !confirm(`Ask ${fullNameOf(p)} to have their PWD ID checked again? Until then their orders go to the Normal Queue.`)) return;
    const batch = writeBatch(db);
    writeVerification(batch, p, { status: "pending", updatedAt: Date.now() }, { pwdStatus: "pending" });
    try { await batch.commit(); } catch (e) { toast(friendly(e), "error"); }
  },

  "menu-add": () => openMenuEditor(null),
  "menu-edit": (d) => openMenuEditor(state.menu.find((x) => x.id === d.id)),
  "menu-up": (d) => moveMenuItem(d.id, -1),
  "menu-down": (d) => moveMenuItem(d.id, +1),
  "menu-delete": (d) => {
    const it = state.menu.find((x) => x.id === d.id);
    if (!it) return;
    openModal({
      title: `Delete ${it.name}?`,
      body: `<p>It disappears from the app's menu. Past orders are not affected. To hide it for today only, switch it to “Sold out” instead.</p>`,
      foot: `<button class="btn btn-ghost" data-action="close-modal">Keep it</button><button class="btn btn-danger" id="del-confirm">Delete</button>`,
      onMount(m) {
        $("#del-confirm", m).addEventListener("click", async () => {
          try { await deleteDoc(doc(db, "menu_items", it.id)); closeModal(); toast(`${it.name} deleted.`); }
          catch (e) { toast(friendly(e), "error"); }
        });
      }
    });
  },
  "menu-sample": async () => {
    const batch = writeBatch(db);
    SAMPLE_MENU.forEach(({ id, ...it }, i) => batch.set(doc(db, "menu_items", id), { ...it, available: true, sortOrder: i + 1, updatedAt: Date.now() }));
    try { await batch.commit(); toast("Sample menu loaded. Edit it to match the cafe."); } catch (e) { toast(friendly(e), "error"); }
  },

  "staff-add": () => openStaffModal(),

  "report-range": (d) => { state.report.range = d.id; loadReport(); },
  "report-refresh": () => loadReport(),
  "export-orders": () => {
    const d = state.report.data;
    if (!d) return;
    downloadCsv(`orders-${state.report.range}.csv`, [
      ["Date", "Ticket", "Queue", "Table", "Customer", "Items", "Subtotal", "PWD discount + VAT exemption", "Total", "Payment method", "Payment status", "Status", "Minutes to ready", "Discount removed"],
      ...d.orders.map((o) => [
        dateTimeStr(o.createdAt), o.ticketNumber, isPriority(o) ? "Priority" : "Normal", o.tableNumber, o.customerName, o.orderSummary,
        o.subtotal ?? o.totalAmount, o.discountApplied ? round2((o.vatExemptAmount || 0) + (o.pwdDiscount || 0)) : 0, o.totalAmount,
        o.paymentMethod, o.paymentStatus, STAGE_LABEL[stageOf(o.status)],
        o.readyAt ? Math.round((o.readyAt - o.createdAt) / 60000) : "", o.discountRemovedReason || ""
      ])
    ]);
  },
  "export-log": () => {
    const d = state.report.data;
    if (!d) return;
    downloadCsv(`pwd-verification-log-${state.report.range}.csv`, [
      ["When", "Customer", "PWD ID", "Decision", "Reason", "Valid until", "Staff"],
      ...d.log.map((l) => [dateTimeStr(l.at), l.customerName, l.pwdIdNumber, l.decision, l.reason, l.expiresAt ? dateStr(l.expiresAt) : "", l.staffName])
    ]);
  }
};

const CHANGES = {
  "toggle-available": async (el) => {
    try {
      await setDoc(doc(db, "menu_items", el.dataset.id), { available: el.checked, updatedAt: Date.now() }, { merge: true });
    } catch (e) { el.checked = !el.checked; toast(friendly(e), "error"); }
  },
  "staff-active": async (el) => {
    try { await setDoc(doc(db, "users", el.dataset.id), { active: el.checked }, { merge: true }); }
    catch (e) { el.checked = !el.checked; toast(friendly(e), "error"); }
  },
  "staff-role": async (el) => {
    try { await setDoc(doc(db, "users", el.dataset.id), { role: el.value }, { merge: true }); }
    catch (e) { toast(friendly(e), "error"); render(); }
  }
};

document.addEventListener("click", (e) => {
  if (e.target.classList?.contains("modal-backdrop")) return closeModal();
  const el = e.target.closest("[data-action]");
  if (!el || el.disabled) return;
  const fn = ACTIONS[el.dataset.action];
  if (fn) fn(el.dataset, el);
});
document.addEventListener("change", (e) => {
  const el = e.target.closest("[data-change]");
  if (el && CHANGES[el.dataset.change]) CHANGES[el.dataset.change](el);
});

})();
