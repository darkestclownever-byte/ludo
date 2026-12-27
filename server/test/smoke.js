'use strict';
// Smoke test: starts nothing, expects a server on ws://127.0.0.1:${PORT||8081}.
// Run: PORT=8081 node server.js & node test/smoke.js

const WebSocket = require('ws');
const URL = `ws://127.0.0.1:${process.env.PORT || '8081'}`;

function client(name) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(URL);
    const inbox = [];
    const waiters = [];
    ws.on('message', (d) => {
      const m = JSON.parse(d.toString());
      inbox.push(m);
      for (const w of [...waiters]) {
        if (w.pred(m)) { waiters.splice(waiters.indexOf(w), 1); w.resolve(m); }
      }
    });
    ws.on('error', reject);
    ws.on('open', () => resolve({
      ws,
      send: (o) => ws.send(JSON.stringify(o)),
      wait: (type, ms = 3000) => new Promise((res, rej) => {
        const hit = inbox.find((m) => m.type === type);
        if (hit) return res(hit);
        const t = setTimeout(() => rej(new Error(`${name}: timeout waiting ${type}`)), ms);
        waiters.push({ pred: (m) => m.type === type, resolve: (m) => { clearTimeout(t); res(m); } });
      }),
    }));
  });
}

function assert(cond, msg) {
  if (!cond) throw new Error('FAIL: ' + msg);
  console.log('ok -', msg);
}

(async () => {
  const a = await client('A');
  const b = await client('B');
  await a.wait('welcome');
  await b.wait('welcome');

  a.send({ type: 'create_room', mode: '1v1' });
  const created = await a.wait('room_created');
  assert(created.code && created.code.length === 6, 'room created with 6-char code');

  b.send({ type: 'join_room', code: created.code });
  const joined = await b.wait('room_joined');
  assert(joined.players.length === 2, 'second player joined');
  await a.wait('match_start');
  await b.wait('match_start');
  assert(true, '1v1 room starts when full');

  a.send({ type: 'move', payload: { token: 'red-0', steps: 5 } });
  const mv = await b.wait('move');
  assert(mv.payload.steps === 5, 'move relayed to other player');

  b.send({ type: 'chat', text: 'hello <b>' });
  const chat = await a.wait('chat');
  assert(chat.payload.text.includes('hello'), 'chat relayed');

  // Quick match: two players queue, get matched.
  const c = await client('C');
  const d = await client('D');
  await c.wait('welcome');
  await d.wait('welcome');
  c.send({ type: 'find_match', mode: 'quick' });
  await c.wait('searching');
  d.send({ type: 'find_match', mode: 'quick' });
  const mc = await c.wait('match_start');
  const md = await d.wait('match_start');
  assert(mc.code === md.code, 'quick match puts both players in same room');

  // Bad input is rejected.
  c.send({ type: 'join_room', code: 'ZZZZZZ' });
  const err = await c.wait('error');
  assert(err.message === 'room_not_found' || err.message === 'room_started', 'unknown room rejected');

  a.ws.close(); b.ws.close(); c.ws.close(); d.ws.close();
  console.log('ALL SMOKE TESTS PASSED');
  setTimeout(() => process.exit(0), 200);
})().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
