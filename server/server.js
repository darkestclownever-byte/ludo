'use strict';
// Ludo with friendzzz: online room, quick match and relay server.
// Plain WebSocket with JSON messages. Put Caddy (or another TLS proxy) in front for wss://.

const { WebSocketServer } = require('ws');
const crypto = require('crypto');
const { AccessToken, TrackSource } = require('livekit-server-sdk');

const PORT = parseInt(process.env.PORT || '8080', 10);
const HOST = process.env.HOST || '127.0.0.1';
const MAX_MSG_BYTES = 16 * 1024;
const MAX_ROOMS = 500;
const ROOM_IDLE_MS = 30 * 60 * 1000;
const HEARTBEAT_MS = 30 * 1000;
// If a player leaves or drops during a live match, the rest get this long before it auto-aborts.
const ABORT_MS = parseInt(process.env.ABORT_MS || String(60 * 1000), 10);
const MODE_SIZE = { '1v1': 2, '2v2': 4, '4p': 4, quick: 2 };
// LiveKit media server for voice. Keys stay on the server; clients only get a short-lived token.
const LIVEKIT_URL = process.env.LIVEKIT_URL || '';
const LIVEKIT_API_KEY = process.env.LIVEKIT_API_KEY || '';
const LIVEKIT_API_SECRET = process.env.LIVEKIT_API_SECRET || '';
const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

const rooms = new Map();   // code -> room { code, mode, size, members[], lastActive, started }
const queues = new Map();  // mode -> [client]
let nextId = 1;

function genCode() {
  let code;
  do {
    code = '';
    const bytes = crypto.randomBytes(6);
    for (let i = 0; i < 6; i++) code += CODE_CHARS[bytes[i] % CODE_CHARS.length];
  } while (rooms.has(code));
  return code;
}

function send(client, obj) {
  if (client.ws.readyState === client.ws.OPEN) client.ws.send(JSON.stringify(obj));
}

function roomPlayers(room) {
  return room.members.map((m) => ({ id: m.id, name: m.name, friendCode: m.friendCode || null }));
}

function broadcast(room, obj, exceptId = null) {
  for (const m of room.members) {
    if (m.id !== exceptId) send(m, obj);
  }
}

function sanitizeName(raw) {
  const s = String(raw || '').replace(/[\u0000-\u001f]/g, '').trim();
  return (s || 'Player').slice(0, 20);
}

function sanitizeFriendCode(raw) {
  const s = String(raw || '').trim().toUpperCase();
  return /^[A-Z0-9]{6}$/.test(s) ? s : null;
}

function sanitizeMode(raw) {
  return Object.prototype.hasOwnProperty.call(MODE_SIZE, raw) ? raw : null;
}

function addToRoom(client, room) {
  room.members.push(client);
  client.roomCode = room.code;
  room.lastActive = Date.now();
}

function deleteRoom(room) {
  if (room.abortTimer) clearTimeout(room.abortTimer);
  room.abortTimer = null;
  rooms.delete(room.code);
}

function leaveRoom(client) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  client.roomCode = null;
  if (!room) return;
  room.members = room.members.filter((m) => m.id !== client.id);
  if (room.members.length === 0) {
    deleteRoom(room);
    return;
  }
  if (room.host === client.id) room.host = room.members[0].id; // host passes to the next player
  broadcast(room, { type: 'player_left', id: client.id });
  roomUpdate(room);
  room.lastActive = Date.now();
  if (room.started && !room.over && !room.abortTimer) {
    broadcast(room, { type: 'abort_scheduled', id: client.id, seconds: Math.round(ABORT_MS / 1000) });
    room.abortTimer = setTimeout(() => abortMatch(room), ABORT_MS);
  }
}

// Ends a live match whose player(s) left. A 2-player room gives the win to the one still there.
function abortMatch(room) {
  room.abortTimer = null;
  if (!rooms.has(room.code) || room.over) return;
  const remaining = room.members.slice();
  const winnerId = remaining.length === 1 ? remaining[0].id : null;
  broadcast(room, { type: 'match_aborted', reason: 'opponent_left', winnerId });
  for (const m of remaining) m.roomCode = null;
  room.members = [];
  deleteRoom(room);
}

function removeFromQueues(client) {
  for (const q of queues.values()) {
    const i = q.indexOf(client);
    if (i >= 0) q.splice(i, 1);
  }
}

function maybeStart(room) {
  if (!room.started && room.members.length === room.size) {
    room.started = true;
    broadcast(room, {
      type: 'match_start',
      code: room.code,
      mode: room.mode,
      players: roomPlayers(room),
    });
  }
}

// Sends the waiting-room state (mode, host, players) to everyone in a private room.
function roomUpdate(room) {
  broadcast(room, {
    type: 'room_update', code: room.code, mode: room.mode, host: room.host,
    size: room.size, started: room.started, players: roomPlayers(room),
  });
}

// Host changes the mode while the room waits. Refused if more players are already inside.
function setRoomMode(client, mode) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  if (!room || room.started) return send(client, { type: 'error', message: 'not_in_room' });
  if (room.host !== client.id) return send(client, { type: 'error', message: 'not_host' });
  const size = MODE_SIZE[mode];
  if (room.members.length > size) return send(client, { type: 'error', message: 'too_many_for_mode' });
  room.mode = mode;
  room.size = size;
  room.lastActive = Date.now();
  roomUpdate(room);
  maybeStart(room);
}

// Host starts early with 2 or 3 players. A team (2v2) room needs all four.
function startRoom(client) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  if (!room || room.started) return send(client, { type: 'error', message: 'not_in_room' });
  if (room.host !== client.id) return send(client, { type: 'error', message: 'not_host' });
  const n = room.members.length;
  if (n < 2) return send(client, { type: 'error', message: 'need_two_players' });
  if (room.mode === '2v2' && n !== 4) return send(client, { type: 'error', message: 'team_needs_four' });
  room.size = n;
  room.lastActive = Date.now();
  maybeStart(room);
}

function createRoom(client, mode) {
  if (rooms.size >= MAX_ROOMS) return send(client, { type: 'error', message: 'server_busy' });
  leaveRoom(client);
  const room = { code: genCode(), mode, size: MODE_SIZE[mode], host: client.id, members: [], lastActive: Date.now(), started: false };
  rooms.set(room.code, room);
  addToRoom(client, room);
  send(client, { type: 'room_created', code: room.code, mode, host: room.host, players: roomPlayers(room) });
}

function joinRoom(client, code) {
  const room = rooms.get(String(code || '').toUpperCase());
  if (!room) return send(client, { type: 'error', message: 'room_not_found' });
  if (room.started) return send(client, { type: 'error', message: 'room_started' });
  if (room.members.length >= room.size) return send(client, { type: 'error', message: 'room_full' });
  leaveRoom(client);
  addToRoom(client, room);
  send(client, { type: 'room_joined', code: room.code, mode: room.mode, host: room.host, players: roomPlayers(room) });
  broadcast(room, { type: 'player_joined', id: client.id, name: client.name }, client.id);
  roomUpdate(room);
  maybeStart(room);
}

function findMatch(client, mode) {
  leaveRoom(client);
  removeFromQueues(client);
  if (!queues.has(mode)) queues.set(mode, []);
  const q = queues.get(mode);
  q.push(client);
  send(client, { type: 'searching', mode });

  const need = MODE_SIZE[mode];
  if (q.length >= need) {
    if (rooms.size >= MAX_ROOMS) {
      for (const c of q.splice(0, need)) send(c, { type: 'error', message: 'server_busy' });
      return;
    }
    const group = q.splice(0, need);
    const room = { code: genCode(), mode, size: need, members: [], lastActive: Date.now(), started: false };
    rooms.set(room.code, room);
    for (const c of group) addToRoom(c, room);
    for (const c of group) {
      send(c, { type: 'room_joined', code: room.code, mode, players: roomPlayers(room) });
    }
    maybeStart(room);
  }
}

// One LiveKit room per started match. Each player gets a token that lets them send and receive mic audio only.
function voiceToken(client) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  if (!room || !room.started) return send(client, { type: 'error', message: 'not_in_started_room' });
  if (!LIVEKIT_URL || !LIVEKIT_API_KEY || !LIVEKIT_API_SECRET) {
    return send(client, { type: 'error', message: 'voice_unavailable' });
  }
  const roomName = 'ludo-' + room.code;
  const at = new AccessToken(LIVEKIT_API_KEY, LIVEKIT_API_SECRET, {
    identity: String(client.id),
    name: client.name,
    ttl: '2h',
  });
  at.addGrant({
    roomJoin: true,
    room: roomName,
    canPublish: true,
    canPublishSources: [TrackSource.MICROPHONE],
    canSubscribe: true,
    canPublishData: false,
  });
  at.toJwt()
    .then((token) => send(client, { type: 'voice_token', url: LIVEKIT_URL, room: roomName, token }))
    .catch(() => send(client, { type: 'error', message: 'voice_unavailable' }));
}

function relay(client, type, payload) {
  const room = client.roomCode ? rooms.get(client.roomCode) : null;
  if (!room || !room.started) return send(client, { type: 'error', message: 'not_in_started_room' });
  room.lastActive = Date.now();
  broadcast(room, { type, from: client.id, payload }, client.id);
}

const wss = new WebSocketServer({ port: PORT, host: HOST, maxPayload: MAX_MSG_BYTES });

wss.on('connection', (ws) => {
  const client = { id: nextId++, ws, name: 'Player', roomCode: null };
  ws.isAlive = true;
  send(client, { type: 'welcome', id: client.id });

  ws.on('pong', () => { ws.isAlive = true; });

  ws.on('message', (data) => {
    let msg;
    try {
      msg = JSON.parse(data.toString());
    } catch (e) {
      return send(client, { type: 'error', message: 'bad_json' });
    }
    if (!msg || typeof msg.type !== 'string') return send(client, { type: 'error', message: 'bad_message' });

    switch (msg.type) {
      case 'hello':
        client.name = sanitizeName(msg.name);
        client.friendCode = sanitizeFriendCode(msg.friendCode);
        return send(client, { type: 'hello_ok', name: client.name });
      case 'set_friend_code':
        // Sent once the friend code is known (it may arrive after hello).
        client.friendCode = sanitizeFriendCode(msg.friendCode);
        return;
      case 'create_room': {
        const mode = sanitizeMode(msg.mode);
        if (!mode) return send(client, { type: 'error', message: 'bad_mode' });
        return createRoom(client, mode);
      }
      case 'set_room_mode': {
        const mode = sanitizeMode(msg.mode);
        if (!mode) return send(client, { type: 'error', message: 'bad_mode' });
        return setRoomMode(client, mode);
      }
      case 'start_room':
        return startRoom(client);
      case 'join_room':
        return joinRoom(client, msg.code);
      case 'find_match': {
        const mode = sanitizeMode(msg.mode);
        if (!mode) return send(client, { type: 'error', message: 'bad_mode' });
        return findMatch(client, mode);
      }
      case 'cancel_search':
        removeFromQueues(client);
        return send(client, { type: 'search_cancelled' });
      case 'leave_room':
        leaveRoom(client);
        return send(client, { type: 'left_room' });
      case 'move':
      case 'roll':
      case 'strike': // a timed-out turn (strike count / elimination), relayed in order with rolls and moves
        return relay(client, msg.type, msg.payload === undefined ? null : msg.payload);
      case 'game_over': {
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room || !room.started) return undefined;
        room.over = true;
        if (room.abortTimer) clearTimeout(room.abortTimer);
        room.abortTimer = null;
        return undefined;
      }
      case 'voice': {
        // WebRTC signaling (offer / answer / ICE): delivered only to the player named in `to`.
        const room = client.roomCode ? rooms.get(client.roomCode) : null;
        if (!room || !room.started || !msg.payload || typeof msg.payload !== 'object') return undefined;
        const target = room.members.find((m) => m.id === Number(msg.to));
        if (!target || target.id === client.id) return undefined;
        room.lastActive = Date.now();
        return send(target, { type: 'voice', from: client.id, payload: msg.payload });
      }
      case 'voice_token':
        return voiceToken(client);
      case 'chat': {
        const text = String(msg.text || '').replace(/[\u0000-\u001f]/g, '').trim().slice(0, 200);
        if (!text) return undefined;
        return relay(client, 'chat', { name: client.name, text });
      }
      default:
        return send(client, { type: 'error', message: 'unknown_type' });
    }
  });

  ws.on('close', () => {
    removeFromQueues(client);
    leaveRoom(client);
  });
});

// Heartbeat: terminate sockets that did not answer the previous ping.
setInterval(() => {
  wss.clients.forEach((ws) => {
    if (ws.isAlive === false) return ws.terminate();
    ws.isAlive = false;
    ws.ping();
  });
}, HEARTBEAT_MS);

// Expire idle rooms.
setInterval(() => {
  const now = Date.now();
  for (const room of rooms.values()) {
    if (now - room.lastActive > ROOM_IDLE_MS) {
      broadcast(room, { type: 'room_expired', code: room.code });
      for (const m of room.members) m.roomCode = null;
      deleteRoom(room);
    }
  }
}, 60 * 1000);

wss.on('listening', () => {
  console.log(`Ludo server listening on ${HOST}:${PORT}`);
});

module.exports = { wss, ABORT_MS };
