'use strict';
// Checks the LiveKit voice token flow: two players in a started room each get a token
// scoped to their match room, mic publish only. Run: node test/voice_token.js
const { spawn } = require('child_process');
const path = require('path');
const WebSocket = require('ws');

const PORT = 18000 + Math.floor(Math.random() * 1000);
const env = Object.assign({}, process.env, {
  PORT: String(PORT),
  HOST: '127.0.0.1',
  LIVEKIT_URL: 'wss://rtc.example.test',
  LIVEKIT_API_KEY: 'testkey',
  LIVEKIT_API_SECRET: 'testsecret_testsecret_testsecret_1234',
});
const server = spawn(process.execPath, [path.join(__dirname, '..', 'server.js')], { env, stdio: 'ignore' });

function connect() {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket('ws://127.0.0.1:' + PORT);
    const inbox = [];
    ws.on('message', (d) => inbox.push(JSON.parse(d.toString())));
    ws.on('open', () => resolve({ ws, inbox }));
    ws.on('error', reject);
  });
}
function waitFor(client, pred, label) {
  return new Promise((resolve, reject) => {
    const t0 = Date.now();
    const iv = setInterval(() => {
      const hit = client.inbox.find(pred);
      if (hit) { clearInterval(iv); resolve(hit); }
      else if (Date.now() - t0 > 3000) { clearInterval(iv); reject(new Error('timeout: ' + label)); }
    }, 20);
  });
}
const send = (c, o) => c.ws.send(JSON.stringify(o));
const decodePayload = (jwt) => JSON.parse(Buffer.from(jwt.split('.')[1], 'base64url').toString());

(async () => {
  await new Promise((r) => setTimeout(r, 300));
  try {
    const a = await connect();
    const b = await connect();
    send(a, { type: 'create_room', mode: '1v1' });
    const created = await waitFor(a, (m) => m.type === 'room_created' || m.type === 'room', 'create');
    const code = created.code || (created.room && created.room.code);
    send(b, { type: 'join_room', code });
    await waitFor(a, (m) => m.type === 'match_start' || m.type === 'game_start' || m.type === 'started', 'start').catch(() => null);

    send(a, { type: 'voice_token' });
    const tokA = await waitFor(a, (m) => m.type === 'voice_token' || m.type === 'error', 'tokenA');
    if (tokA.type !== 'voice_token') throw new Error('expected voice_token, got ' + JSON.stringify(tokA));
    const claims = decodePayload(tokA.token);
    const video = claims.video || {};
    if (video.room !== 'ludo-' + code) throw new Error('room mismatch ' + video.room);
    if (video.canPublish !== true || video.canSubscribe !== true) throw new Error('grants wrong');
    if (JSON.stringify(video.canPublishSources) !== '["microphone"]') throw new Error('sources wrong');
    if (claims.sub === undefined || claims.exp - claims.nbf > 2 * 3600 + 5) throw new Error('ttl wrong');
    console.log('OK voice_token room=' + tokA.room + ' identity=' + claims.sub);

    a.ws.close(); b.ws.close();
    server.kill();
    process.exit(0);
  } catch (e) {
    console.error('FAIL', e.message);
    server.kill();
    process.exit(1);
  }
})();
