'use strict';
/**
 * DenezoEsp aktarım (relay) sunucusu.
 * Arkadaşlık, DM, parti, sesli sohbet aktarımı ve mini oyun (Refleks) burada çalışır.
 * Sadece DenezoEsp kullanan istemciler bağlanır. Mikrofon sesi sunucuda SAKLANMAZ, sadece partiye iletilir.
 *
 * Çalıştırma:  npm install && npm start     (PORT ortam değişkeni ile port, varsayılan 8080)
 * Kalıcı veri: DATA_FILE (varsayılan ./data.json): kayıtlı isimler, arkadaşlıklar, istekler.
 */
const fs = require('fs');
const { WebSocketServer } = require('ws');

const PORT = parseInt(process.env.PORT || '8080', 10);
const DATA_FILE = process.env.DATA_FILE || './data.json';
const MAX_FRIENDS = 100, MAX_PARTY = 8, MAX_TEXT = 240, MAX_VOICE = 1500;
const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;

// ---------------------------------------------------------------- kalıcı veri
let users = {};   // lower -> { name, token, friends:[lower], requests:[lower] }
try { users = JSON.parse(fs.readFileSync(DATA_FILE, 'utf8')); } catch (e) { users = {}; }
let saveTimer = null;
function save() {
  if (saveTimer) return;
  saveTimer = setTimeout(() => {
    saveTimer = null;
    fs.writeFile(DATA_FILE, JSON.stringify(users), () => {});
  }, 500);
}

// ---------------------------------------------------------------- çalışma anı
const online = new Map();   // lower -> client
const parties = new Map();  // id -> party
let nextPid = 1;

function send(ws, obj) {
  if (ws && ws.readyState === 1) ws.send(JSON.stringify(obj));
}
function sendTo(lower, obj) {
  const c = online.get(lower);
  if (c) send(c.ws, obj);
}
function err(ws, msg) { send(ws, { t: 'error', msg }); }
const lc = s => String(s || '').toLowerCase();

function stateOf(lower) {
  const u = users[lower];
  if (!u) return null;
  const friends = u.friends.map(f => ({
    name: users[f] ? users[f].name : f,
    online: online.has(f),
    party: online.has(f) && online.get(f).party ? true : false
  }));
  const requests = u.requests.map(r => (users[r] ? users[r].name : r));
  const sent = [];
  for (const k of Object.keys(users)) if (users[k].requests.includes(lower)) sent.push(users[k].name);
  return { t: 'state', friends, requests, sent };
}
function pushState(lower) { sendTo(lower, stateOf(lower) || {}); }

let uuidTimer = null;
function broadcastOnline() {
  if (uuidTimer) return;
  uuidTimer = setTimeout(() => {
    uuidTimer = null;
    const uuids = [];
    for (const c of online.values()) uuids.push(c.uuid);
    const msg = JSON.stringify({ t: 'online', uuids });
    for (const c of online.values()) if (c.ws.readyState === 1) c.ws.send(msg);
  }, 800);
}

function presence(lower, isOnline) {
  const u = users[lower];
  if (!u) return;
  for (const f of u.friends) sendTo(f, { t: 'presence', name: u.name, online: isOnline });
}

// ---------------------------------------------------------------- parti
function partyView(p) {
  return {
    t: 'party', id: p.id, host: users[p.host].name,
    members: p.members.map(m => ({ name: users[m].name, idx: p.idx[m] })),
    game: p.game ? { name: p.game.name, state: p.game.state } : null
  };
}
function partyBroadcast(p, obj, except) {
  const s = JSON.stringify(obj);
  for (const m of p.members) {
    const c = online.get(m);
    if (c && m !== except && c.ws.readyState === 1) c.ws.send(s);
  }
}
function pushParty(p) {
  partyBroadcast(p, partyView(p));
}
function leaveParty(c) {
  const p = c.party;
  if (!p) return;
  c.party = null;
  p.members = p.members.filter(m => m !== c.lower);
  delete p.idx[c.lower];
  send(c.ws, { t: 'party', id: 0, host: '', members: [] });
  if (p.members.length === 0) {
    if (p.game && p.game.timer) clearTimeout(p.game.timer);
    parties.delete(p.id);
    return;
  }
  if (p.host === c.lower) p.host = p.members[0];
  if (p.game) gameDrop(p, c.lower);
  partyBroadcast(p, { t: 'party_msg', from: '', text: users[c.lower].name + ' partiden ayrıldı' });
  pushParty(p);
}
function freeIdx(p) {
  const used = new Set(Object.values(p.idx));
  for (let i = 0; i < 32; i++) if (!used.has(i)) return i;
  return 0;
}

// ---------------------------------------------------------------- refleks oyunu
const ROUNDS = 5;
function gameStart(p) {
  if (p.game) return;
  const scores = {};
  for (const m of p.members) scores[users[m].name] = 0;
  p.game = { name: 'reflex', state: 'running', round: 0, scores, timer: null, goAt: 0, clicks: [], early: new Set(), eligible: [] };
  pushParty(p);
  gameRound(p);
}
function gameRound(p) {
  const g = p.game;
  if (!g) return;
  g.round++;
  if (g.round > ROUNDS) return gameEnd(p);
  g.goAt = 0; g.clicks = []; g.early = new Set(); g.eligible = p.members.slice();
  partyBroadcast(p, { t: 'game', ev: 'round', n: g.round, total: ROUNDS });
  const delay = 2000 + Math.floor(Math.random() * 4000);
  g.timer = setTimeout(() => {
    g.goAt = Date.now();
    partyBroadcast(p, { t: 'game', ev: 'go', n: g.round });
    g.timer = setTimeout(() => gameResult(p), 3500);
  }, delay);
}
function gameClick(c) {
  const p = c.party, g = p && p.game;
  if (!g || !g.eligible.includes(c.lower)) return;
  if (g.clicks.find(x => x.m === c.lower) || g.early.has(c.lower)) return;
  if (!g.goAt) {            // erken tıkladı
    g.early.add(c.lower);
    send(c.ws, { t: 'game', ev: 'early' });
    if (g.early.size + g.clicks.length >= g.eligible.length) { clearTimeout(g.timer); gameResult(p); }
    return;
  }
  g.clicks.push({ m: c.lower, ms: Date.now() - g.goAt });
  if (g.clicks.length + g.early.size >= g.eligible.length) { clearTimeout(g.timer); gameResult(p); }
}
function gameResult(p) {
  const g = p.game;
  if (!g) return;
  if (g.timer) { clearTimeout(g.timer); g.timer = null; }
  const pts = [3, 2, 1];
  g.clicks.sort((a, b) => a.ms - b.ms);
  const times = {};
  g.clicks.forEach((c, i) => {
    const name = users[c.m].name;
    times[name] = c.ms;
    if (i < pts.length) g.scores[name] = (g.scores[name] || 0) + pts[i];
  });
  for (const e of g.early) times[users[e].name] = -1;
  partyBroadcast(p, { t: 'game', ev: 'result', n: g.round, times, scores: g.scores });
  g.timer = setTimeout(() => gameRound(p), 2500);
}
function gameEnd(p) {
  const g = p.game;
  if (!g) return;
  let best = -1, winners = [];
  for (const [n, s] of Object.entries(g.scores)) {
    if (s > best) { best = s; winners = [n]; } else if (s === best) winners.push(n);
  }
  partyBroadcast(p, { t: 'game', ev: 'end', scores: g.scores, winners });
  p.game = null;
  pushParty(p);
}
function gameDrop(p, lower) {
  const g = p.game;
  if (!g) return;
  g.eligible = g.eligible.filter(m => m !== lower);
  if (p.members.length < 2) {
    if (g.timer) clearTimeout(g.timer);
    p.game = null;
    partyBroadcast(p, { t: 'game', ev: 'stop' });
  }
}

// ---------------------------------------------------------------- bağlantılar
const wss = new WebSocketServer({ port: PORT, maxPayload: 4096 });

wss.on('connection', ws => {
  const c = { ws, lower: null, uuid: '', party: null, tokens: 30, last: Date.now(), alive: true, voice: 0, vlast: Date.now() };
  ws.on('pong', () => { c.alive = true; });

  ws.on('message', (data, isBinary) => {
    const now = Date.now();
    if (isBinary) {                                   // ses
      if (!c.lower || !c.party) return;
      if (now - c.vlast >= 1000) { c.vlast = now; c.voice = 0; }
      if (++c.voice > 90 || data.length < 2 || data.length > MAX_VOICE) return;
      const p = c.party;
      const out = Buffer.concat([Buffer.from([1, p.idx[c.lower] & 0xFF]), data.subarray(1)]);
      for (const m of p.members) {
        if (m === c.lower) continue;
        const o = online.get(m);
        if (o && o.ws.readyState === 1) o.ws.send(out, { binary: true });
      }
      return;
    }
    c.tokens = Math.min(30, c.tokens + (now - c.last) / 1000 * 15);
    c.last = now;
    if (--c.tokens < 0) return;

    let m;
    try { m = JSON.parse(data.toString()); } catch (e) { return; }
    if (!m || typeof m.t !== 'string') return;

    if (m.t === 'hello') {
      if (c.lower) return;
      const name = String(m.name || '');
      const token = String(m.token || '');
      if (!NAME_RE.test(name)) return err(ws, 'Geçersiz oyuncu adı');
      if (token.length < 16 || token.length > 64) return err(ws, 'Geçersiz anahtar');
      const l = lc(name);
      let u = users[l];
      if (u && u.token !== token) return err(ws, 'Bu isim başka bir anahtarla kayıtlı');
      if (!u) { u = users[l] = { name, token, friends: [], requests: [] }; }
      u.name = name;
      save();
      const old = online.get(l);
      if (old) { old.ws.close(4000, 'başka yerden bağlandın'); online.delete(l); }
      c.lower = l; c.uuid = String(m.uuid || '').slice(0, 40);
      online.set(l, c);
      send(ws, { t: 'welcome', name, v: 1 });
      pushState(l);
      presence(l, true);
      broadcastOnline();
      return;
    }
    if (!c.lower) return;
    const me = users[c.lower];

    switch (m.t) {
      case 'ping': send(ws, { t: 'pong' }); break;
      case 'state': pushState(c.lower); break;

      case 'friend_add': {
        const t = lc(m.name);
        if (t === c.lower) return err(ws, 'Kendini ekleyemezsin');
        const o = users[t];
        if (!o) return err(ws, 'Bu isimde DenezoEsp kullanıcısı yok');
        if (me.friends.includes(t)) return err(ws, 'Zaten arkadaşsınız');
        if (me.friends.length >= MAX_FRIENDS) return err(ws, 'Arkadaş sınırı doldu');
        if (me.requests.includes(t)) {                      // o da bana istek atmıştı: kabul
          me.requests = me.requests.filter(x => x !== t);
          me.friends.push(t); o.friends.push(c.lower);
          save(); pushState(c.lower); pushState(t);
          return send(ws, { t: 'info', msg: o.name + ' ile arkadaş oldunuz' });
        }
        if (!o.requests.includes(c.lower)) o.requests.push(c.lower);
        save();
        send(ws, { t: 'info', msg: 'İstek gönderildi: ' + o.name });
        pushState(c.lower);
        sendTo(t, { t: 'friend_req', from: me.name });
        pushState(t);
        break;
      }
      case 'friend_accept': {
        const t = lc(m.name);
        if (!me.requests.includes(t) || !users[t]) return;
        me.requests = me.requests.filter(x => x !== t);
        if (!me.friends.includes(t)) me.friends.push(t);
        if (!users[t].friends.includes(c.lower)) users[t].friends.push(c.lower);
        save(); pushState(c.lower); pushState(t);
        sendTo(t, { t: 'info', msg: me.name + ' isteğini kabul etti' });
        break;
      }
      case 'friend_decline': {
        const t = lc(m.name);
        me.requests = me.requests.filter(x => x !== t);
        save(); pushState(c.lower);
        break;
      }
      case 'friend_remove': {
        const t = lc(m.name);
        me.friends = me.friends.filter(x => x !== t);
        if (users[t]) users[t].friends = users[t].friends.filter(x => x !== c.lower);
        save(); pushState(c.lower); pushState(t);
        break;
      }
      case 'dm': {
        const t = lc(m.to);
        const text = String(m.text || '').slice(0, MAX_TEXT).trim();
        if (!text) return;
        if (!me.friends.includes(t)) return err(ws, 'Sadece arkadaşlarına yazabilirsin');
        if (!online.has(t)) return err(ws, 'Çevrimdışı');
        sendTo(t, { t: 'dm', from: me.name, text });
        break;
      }

      case 'party_create': {
        if (c.party) leaveParty(c);
        const p = { id: nextPid++, host: c.lower, members: [c.lower], idx: { [c.lower]: 0 }, invited: new Set(), game: null };
        parties.set(p.id, p); c.party = p;
        pushParty(p);
        break;
      }
      case 'party_invite': {
        const p = c.party;
        if (!p) return err(ws, 'Önce parti oluştur');
        const t = lc(m.name);
        if (!me.friends.includes(t)) return err(ws, 'Sadece arkadaşlarını davet edebilirsin');
        if (!online.has(t)) return err(ws, 'Çevrimdışı');
        if (p.members.includes(t)) return err(ws, 'Zaten partide');
        if (p.members.length >= MAX_PARTY) return err(ws, 'Parti dolu');
        p.invited.add(t);
        sendTo(t, { t: 'party_invite', from: me.name, pid: p.id });
        send(ws, { t: 'info', msg: 'Davet gönderildi: ' + users[t].name });
        break;
      }
      case 'party_join': {
        const p = parties.get(m.pid | 0);
        if (!p || !p.invited.has(c.lower)) return err(ws, 'Davet geçersiz veya süresi doldu');
        if (p.members.length >= MAX_PARTY) return err(ws, 'Parti dolu');
        if (c.party) leaveParty(c);
        p.invited.delete(c.lower);
        p.members.push(c.lower); p.idx[c.lower] = freeIdx(p); c.party = p;
        partyBroadcast(p, { t: 'party_msg', from: '', text: me.name + ' partiye katıldı' });
        pushParty(p);
        break;
      }
      case 'party_leave': leaveParty(c); break;
      case 'party_kick': {
        const p = c.party;
        if (!p || p.host !== c.lower) return;
        const t = lc(m.name);
        const o = online.get(t);
        if (o && o.party === p && t !== c.lower) leaveParty(o);
        break;
      }
      case 'party_msg': {
        const p = c.party;
        const text = String(m.text || '').slice(0, MAX_TEXT).trim();
        if (!p || !text) return;
        partyBroadcast(p, { t: 'party_msg', from: me.name, text }, c.lower);
        break;
      }

      case 'game_start': {
        const p = c.party;
        if (!p || p.host !== c.lower) return err(ws, 'Oyunu sadece parti sahibi başlatır');
        if (p.members.length < 2) return err(ws, 'En az 2 kişi gerekir');
        gameStart(p);
        break;
      }
      case 'game_click': gameClick(c); break;
      case 'game_stop': {
        const p = c.party;
        if (p && p.host === c.lower && p.game) {
          if (p.game.timer) clearTimeout(p.game.timer);
          p.game = null;
          partyBroadcast(p, { t: 'game', ev: 'stop' });
          pushParty(p);
        }
        break;
      }
      default: break;
    }
  });

  ws.on('close', () => {
    if (!c.lower) return;
    if (online.get(c.lower) === c) {
      leaveParty(c);
      online.delete(c.lower);
      presence(c.lower, false);
      broadcastOnline();
    }
  });
  ws.on('error', () => {});
});

setInterval(() => {                                   // ölü bağlantıları temizle
  for (const ws of wss.clients) {
    if (ws.isAlive === false) { ws.terminate(); continue; }
    ws.isAlive = false;
    ws.ping();
  }
}, 30000);
wss.on('connection', ws => { ws.isAlive = true; ws.on('pong', () => { ws.isAlive = true; }); });

console.log('[DenezoEsp] aktarım sunucusu ' + PORT + ' portunda çalışıyor');
