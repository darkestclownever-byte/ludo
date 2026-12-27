'use strict';
// Abort test: expects a server on ws://127.0.0.1:${PORT} started with ABORT_MS=1000.
// Run: ABORT_MS=1000 PORT=8092 node server.js & PORT=8092 node test/abort.js

const WebSocket = require('ws');
const URL = `ws://127.0.0.1:${process.env.PORT || '8092'}`;

function client() {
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
      wait: (type, ms = 4000) => new Promise((res, rej) => {
        const hit = inbox.find((m) => m.type === type);
        if (hit) return res(hit);
        const t = setTimeout(() => rej(new Error(`timeout waiting ${type}`)), ms);
        waiters.push({ pred: (m) => m.type === type, resolve: (m) => { clearTimeout(t); res(m); } });
      }),
      inbox,
    }));
  });
}

function assert(cond, msg) {
  if (!cond) throw new Error('FAIL: ' + msg);
  console.log('ok -', msg);
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function startedPair() {
  const a = await client();
  const b = await client();
  const wa = await a.wait('welcome');
  const wb = await b.wait('welcome');
  a.send({ type: 'create_room', mode: '1v1' });
  const created = await a.wait('room_created');
  b.send({ type: 'join_room', code: created.code });
  await a.wait('match_start');
  await b.wait('match_start');
  return { a, b, idA: wa.id, idB: wb.id };
}

(async () => {
  // 1) A player drops mid-match: the other gets a warning, then the match aborts with them as winner.
  const p1 = await startedPair();
  p1.b.ws.close();
  const warn = await p1.a.wait('abort_scheduled');
  assert(warn.id === p1.idB, 'remaining player is warned when opponent drops');
  const ab = await p1.a.wait('match_aborted', 4000);
  assert(ab.winnerId === p1.idA, 'remaining player wins the aborted 2-player match');

  // 2) Game finished normally: game_over cancels the timer, so no abort follows.
  const p2 = await startedPair();
  p2.a.send({ type: 'game_over' });
  await sleep(50);
  p2.b.ws.close();
  await p2.a.wait('player_left');
  await sleep(1600);
  const aborted = p2.a.inbox.some((m) => m.type === 'match_aborted');
  assert(!aborted, 'no abort after game_over');

  // 3) Player leaves and the other leaves before the timer: room is cleaned, no abort message.
  const p3 = await startedPair();
  p3.b.send({ type: 'leave_room' });
  await p3.a.wait('abort_scheduled');
  p3.a.send({ type: 'leave_room' });
  await sleep(1600);
  assert(!p3.a.inbox.some((m) => m.type === 'match_aborted'), 'no abort once the room is empty');

  console.log('ALL ABORT CHECKS PASSED');
  process.exit(0);
})().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
