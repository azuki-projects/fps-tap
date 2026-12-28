'use strict';

const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const CONFIG_PATH = path.join(__dirname, 'config.json');
const PUBLIC_DIR = path.join(__dirname, 'public');
const MAX_BODY_BYTES = 64 * 1024;
const PLAYER_TIMEOUT_MS = 18000;
const MAX_CHAT_HISTORY = 45;

const VALID_MAPS = ['COASTAL_TOWN', 'DESERT_OUTPOST', 'METRO_RUINS', 'HIGHLAND_FORT', 'HARBOR_YARD'];
const VALID_MODES = ['TEAM_ELIMINATION', 'CAPTURE_POINTS', 'HOLD_ZONE', 'ESCORT', 'SURVIVAL', 'FREE_FOR_ALL', 'DUEL_1V1', 'TEAM_2V2', 'TEAM_3V3', 'COOP_SURVIVAL'];

const DEFAULT_CONFIG = {
  serverName: 'Frontline Tactical Server',
  host: '0.0.0.0',
  port: 7777,
  adminPass: 'admin123',
  maxPlayers: 12,
  defaultMapId: 'COASTAL_TOWN',
  defaultMode: 'TEAM_ELIMINATION',
  matchDurationSec: 180,
  targetScore: 25,
  botCount: 4,
  tickRate: 20,
  allowSpectators: true,
  motd: 'Welcome to Frontline Dedicated Server!'
};

function loadConfig() {
  try {
    const raw = fs.readFileSync(CONFIG_PATH, 'utf8');
    const parsed = JSON.parse(raw);
    return sanitizeConfig({ ...DEFAULT_CONFIG, ...parsed }, true);
  } catch (err) {
    console.warn('[CONFIG] Could not read config.json, creating default:', err.message);
    try {
      fs.writeFileSync(CONFIG_PATH, JSON.stringify(DEFAULT_CONFIG, null, 2), 'utf8');
    } catch (_) {}
    return { ...DEFAULT_CONFIG };
  }
}

function saveConfig() {
  try {
    fs.writeFileSync(CONFIG_PATH, JSON.stringify(config, null, 2), 'utf8');
  } catch (err) {
    console.warn('[CONFIG] Failed to save config.json:', err.message);
  }
}

function clampInt(val, min, max, fallback) {
  const n = Number(val);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.round(n)));
}

function cleanStr(val, maxLen, fallback) {
  if (typeof val !== 'string') return fallback;
  const trimmed = val.replace(/[\u0000-\u001F\u007F]/g, '').trim();
  return trimmed.length === 0 ? fallback : trimmed.slice(0, maxLen);
}

function sanitizeConfig(input, allowPortAndPass) {
  const out = { ...DEFAULT_CONFIG, ...input };
  out.serverName = cleanStr(input.serverName, 48, DEFAULT_CONFIG.serverName);
  out.motd = cleanStr(input.motd, 160, DEFAULT_CONFIG.motd);
  out.maxPlayers = clampInt(input.maxPlayers, 2, 24, 12);
  out.matchDurationSec = clampInt(input.matchDurationSec, 60, 1200, 180);
  out.targetScore = clampInt(input.targetScore, 5, 100, 25);
  out.botCount = clampInt(input.botCount, 0, 10, 4);
  out.tickRate = clampInt(input.tickRate, 5, 60, 20);
  out.allowSpectators = Boolean(input.allowSpectators);
  out.defaultMapId = VALID_MAPS.includes(input.defaultMapId) ? input.defaultMapId : 'COASTAL_TOWN';
  out.defaultMode = VALID_MODES.includes(input.defaultMode) ? input.defaultMode : 'TEAM_ELIMINATION';
  if (allowPortAndPass) {
    out.host = cleanStr(input.host, 64, '0.0.0.0');
    out.port = clampInt(input.port, 1024, 65535, 7777);
    out.adminPass = cleanStr(input.adminPass, 64, 'admin123');
  }
  return out;
}

function securePasswordEquals(provided, expected) {
  if (typeof provided !== 'string' || typeof expected !== 'string' || expected.length === 0) {
    return false;
  }
  const h1 = crypto.createHash('sha256').update(provided).digest();
  const h2 = crypto.createHash('sha256').update(expected).digest();
  return crypto.timingSafeEqual(h1, h2);
}

let config = loadConfig();
const startTimeMs = Date.now();
let phase = 'WAITING'; // WAITING | COUNTDOWN | IN_MATCH
let countdownEndMs = 0;
let matchStartedAtMs = 0;
let matchSeq = 1;
let lastAnnouncement = '';
const players = new Map(); // playerId -> playerObj
const adminTokens = new Set();
const chatHistory = [];
let nextPlayerNum = 1;

function addChat(sender, role, text) {
  const entry = {
    sender: cleanStr(sender, 24, 'Operator'),
    role: cleanStr(role, 12, 'PLAYER'),
    text: cleanStr(text, 200, ''),
    time: new Date().toISOString().slice(11, 19)
  };
  if (!entry.text) return;
  chatHistory.push(entry);
  if (chatHistory.length > MAX_CHAT_HISTORY) {
    chatHistory.splice(0, chatHistory.length - MAX_CHAT_HISTORY);
  }
}

addChat('SERVER', 'SYSTEM', `${config.serverName} is ONLINE and ready for players.`);

function pruneDisconnected() {
  const now = Date.now();
  for (const [id, p] of players.entries()) {
    if (now - p.lastSeen > PLAYER_TIMEOUT_MS) {
      players.delete(id);
      addChat('SERVER', 'SYSTEM', `${p.name} timed out.`);
    }
  }
  if (phase === 'COUNTDOWN' && now >= countdownEndMs) {
    phase = 'IN_MATCH';
    matchStartedAtMs = now;
    matchSeq++;
    addChat('SERVER', 'SYSTEM', `Match #${matchSeq} started on ${config.defaultMapId} (${config.defaultMode})!`);
  }
}

function getBalancedTeam() {
  let alpha = 0;
  let bravo = 0;
  for (const p of players.values()) {
    if (p.team === 0) alpha++;
    else bravo++;
  }
  return alpha <= bravo ? 0 : 1;
}

function publicPlayer(p) {
  return {
    id: p.id,
    name: p.name,
    team: p.team,
    ready: p.ready,
    isAdmin: p.isAdmin,
    characterId: p.characterId,
    weaponId: p.weaponId,
    kills: p.kills,
    deaths: p.deaths,
    score: p.score,
    x: p.x,
    y: p.y,
    z: p.z,
    yaw: p.yaw,
    pitch: p.pitch
  };
}

function buildPublicStatus() {
  pruneDisconnected();
  return {
    online: true,
    serverName: config.serverName,
    port: config.port,
    uptimeSec: Math.floor((Date.now() - startTimeMs) / 1000),
    phase,
    matchSeq,
    countdownSec: phase === 'COUNTDOWN' ? Math.max(0, Math.ceil((countdownEndMs - Date.now()) / 1000)) : 0,
    playerCount: players.size,
    maxPlayers: config.maxPlayers,
    mapId: config.defaultMapId,
    mode: config.defaultMode,
    matchMinutes: Math.max(1, Math.round(config.matchDurationSec / 60)),
    matchDurationSec: config.matchDurationSec,
    targetScore: config.targetScore,
    botCount: config.botCount,
    allowSpectators: config.allowSpectators,
    motd: config.motd,
    announcement: lastAnnouncement
  };
}

function buildRoomState() {
  const status = buildPublicStatus();
  return {
    ...status,
    players: Array.from(players.values()).map(publicPlayer),
    chat: chatHistory.slice(-20)
  };
}

function requireAdmin(body) {
  if (body.adminToken && adminTokens.has(body.adminToken)) return true;
  if (body.playerId && body.token) {
    const p = players.get(body.playerId);
    if (p && p.token === body.token && p.isAdmin) return true;
  }
  if (body.adminPass && securePasswordEquals(body.adminPass, config.adminPass)) return true;
  return false;
}

function requirePlayer(body) {
  if (!body.playerId || !body.token) return null;
  const p = players.get(body.playerId);
  if (!p || p.token !== body.token) return null;
  p.lastSeen = Date.now();
  return p;
}

function sendJson(res, code, obj) {
  const payload = JSON.stringify(obj);
  res.writeHead(code, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type',
    'Cache-Control': 'no-store'
  });
  res.end(payload);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        req.destroy();
        reject(new Error('Body too large'));
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (chunks.length === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString('utf8')));
      } catch (_) {
        reject(new Error('Invalid JSON'));
      }
    });
    req.on('error', reject);
  });
}

function serveStatic(req, res, pathname) {
  const safePath = pathname === '/' ? '/index.html' : pathname;
  const resolved = path.normalize(path.join(PUBLIC_DIR, safePath));
  if (!resolved.startsWith(PUBLIC_DIR)) {
    res.writeHead(403);
    res.end('Forbidden');
    return;
  }
  fs.readFile(resolved, (err, data) => {
    if (err) {
      res.writeHead(404, { 'Content-Type': 'text/plain' });
      res.end('Not found');
      return;
    }
    const ext = path.extname(resolved).toLowerCase();
    const mime = ext === '.html' ? 'text/html; charset=utf-8'
      : ext === '.css' ? 'text/css; charset=utf-8'
      : ext === '.js' ? 'application/javascript; charset=utf-8'
      : ext === '.json' ? 'application/json; charset=utf-8'
      : 'application/octet-stream';
    res.writeHead(200, { 'Content-Type': mime });
    res.end(data);
  });
}

const server = http.createServer(async (req, res) => {
  if (req.method === 'OPTIONS') {
    sendJson(res, 204, {});
    return;
  }
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
  const pathname = url.pathname;

  try {
    if (req.method === 'GET' && pathname === '/api/status') {
      return sendJson(res, 200, buildPublicStatus());
    }
    if (req.method === 'GET' && pathname === '/api/room/state') {
      return sendJson(res, 200, buildRoomState());
    }
    if (req.method === 'POST' && pathname === '/api/admin/auth') {
      const body = await readJsonBody(req);
      if (!securePasswordEquals(body.adminPass, config.adminPass)) {
        return sendJson(res, 401, { ok: false, error: 'Invalid admin password' });
      }
      const adminToken = crypto.randomBytes(24).toString('hex');
      adminTokens.add(adminToken);
      return sendJson(res, 200, { ok: true, isAdmin: true, adminToken, status: buildPublicStatus() });
    }
    if (req.method === 'POST' && pathname === '/api/room/join') {
      const body = await readJsonBody(req);
      pruneDisconnected();
      if (players.size >= config.maxPlayers) {
        return sendJson(res, 409, { ok: false, error: 'Server is full' });
      }
      const isAdmin = Boolean(body.adminPass && securePasswordEquals(body.adminPass, config.adminPass));
      if (body.adminPass && !isAdmin) {
        return sendJson(res, 401, { ok: false, error: 'Invalid admin password' });
      }
      const playerId = 'p_' + (nextPlayerNum++) + '_' + crypto.randomBytes(3).toString('hex');
      const token = crypto.randomBytes(24).toString('hex');
      const player = {
        id: playerId,
        token,
        name: cleanStr(body.name, 20, 'Operator'),
        team: getBalancedTeam(),
        ready: isAdmin,
        isAdmin,
        characterId: cleanStr(body.characterId, 24, 'VANGUARD'),
        weaponId: cleanStr(body.weaponId, 28, 'AR_KESTREL'),
        kills: 0, deaths: 0, score: 0,
        x: 0, y: 0, z: 0, yaw: 0, pitch: 0,
        lastSeen: Date.now()
      };
      players.set(playerId, player);
      addChat('SERVER', 'SYSTEM', `${player.name}${isAdmin ? ' [HOST/ADMIN]' : ''} joined the waiting room.`);
      return sendJson(res, 200, {
        ok: true,
        playerId,
        token,
        isAdmin,
        team: player.team,
        state: buildRoomState()
      });
    }
    if (req.method === 'POST' && pathname === '/api/room/leave') {
      const body = await readJsonBody(req);
      const p = requirePlayer(body);
      if (p) {
        players.delete(p.id);
        addChat('SERVER', 'SYSTEM', `${p.name} left the waiting room.`);
      }
      return sendJson(res, 200, { ok: true });
    }
    if (req.method === 'POST' && pathname === '/api/room/ready') {
      const body = await readJsonBody(req);
      const p = requirePlayer(body);
      if (!p) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      p.ready = Boolean(body.ready);
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/room/team') {
      const body = await readJsonBody(req);
      const p = requirePlayer(body);
      if (!p) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      p.team = typeof body.team === 'number' ? (body.team === 0 ? 0 : 1) : (p.team === 0 ? 1 : 0);
      return sendJson(res, 200, { ok: true, team: p.team, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/room/chat') {
      const body = await readJsonBody(req);
      const p = requirePlayer(body);
      const adminOk = !p && requireAdmin(body);
      if (!p && !adminOk) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      const text = cleanStr(body.text, 180, '');
      if (text) {
        addChat(p ? p.name : 'HOST CONSOLE', (p && p.isAdmin) || adminOk ? 'ADMIN' : 'PLAYER', text);
      }
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/room/sync') {
      const body = await readJsonBody(req);
      const p = requirePlayer(body);
      if (!p) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      if (Number.isFinite(body.x)) p.x = Number(body.x);
      if (Number.isFinite(body.y)) p.y = Number(body.y);
      if (Number.isFinite(body.z)) p.z = Number(body.z);
      if (Number.isFinite(body.yaw)) p.yaw = Number(body.yaw);
      if (Number.isFinite(body.pitch)) p.pitch = Number(body.pitch);
      if (Number.isFinite(body.kills)) p.kills = clampInt(body.kills, 0, 999, p.kills);
      if (Number.isFinite(body.deaths)) p.deaths = clampInt(body.deaths, 0, 999, p.deaths);
      if (Number.isFinite(body.score)) p.score = clampInt(body.score, 0, 99999, p.score);
      if (typeof body.weaponId === 'string') p.weaponId = cleanStr(body.weaponId, 28, p.weaponId);
      return sendJson(res, 200, {
        ok: true,
        phase,
        matchSeq,
        players: Array.from(players.values()).map(publicPlayer)
      });
    }
    if (req.method === 'POST' && pathname === '/api/admin/config') {
      const body = await readJsonBody(req);
      if (!requireAdmin(body)) return sendJson(res, 403, { ok: false, error: 'Admin password required' });
      const next = sanitizeConfig({
        ...config,
        serverName: body.serverName !== undefined ? body.serverName : config.serverName,
        motd: body.motd !== undefined ? body.motd : config.motd,
        defaultMapId: body.mapId !== undefined ? body.mapId : (body.defaultMapId !== undefined ? body.defaultMapId : config.defaultMapId),
        defaultMode: body.mode !== undefined ? body.mode : (body.defaultMode !== undefined ? body.defaultMode : config.defaultMode),
        matchDurationSec: body.matchDurationSec !== undefined ? body.matchDurationSec : config.matchDurationSec,
        targetScore: body.targetScore !== undefined ? body.targetScore : config.targetScore,
        botCount: body.botCount !== undefined ? body.botCount : config.botCount,
        maxPlayers: body.maxPlayers !== undefined ? body.maxPlayers : config.maxPlayers
      }, false);
      config = next;
      if (body.persist !== false) saveConfig();
      addChat('HOST', 'ADMIN', `Updated match settings: ${config.defaultMapId} • ${config.defaultMode} • ${Math.round(config.matchDurationSec / 60)}m`);
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/admin/start') {
      const body = await readJsonBody(req);
      if (!requireAdmin(body)) return sendJson(res, 403, { ok: false, error: 'Admin password required' });
      if (body.immediate) {
        phase = 'IN_MATCH';
        matchStartedAtMs = Date.now();
        matchSeq++;
        addChat('HOST', 'ADMIN', `Match #${matchSeq} launched immediately!`);
      } else {
        phase = 'COUNTDOWN';
        countdownEndMs = Date.now() + 5000;
        addChat('HOST', 'ADMIN', 'Match starting in 5 seconds...');
      }
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/admin/return_lobby') {
      const body = await readJsonBody(req);
      if (!requireAdmin(body)) return sendJson(res, 403, { ok: false, error: 'Admin password required' });
      phase = 'WAITING';
      countdownEndMs = 0;
      for (const p of players.values()) {
        if (!p.isAdmin) p.ready = false;
      }
      addChat('HOST', 'ADMIN', 'Returned everyone to the waiting room.');
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/admin/kick') {
      const body = await readJsonBody(req);
      if (!requireAdmin(body)) return sendJson(res, 403, { ok: false, error: 'Admin password required' });
      const target = players.get(body.targetId);
      if (target) {
        players.delete(target.id);
        addChat('HOST', 'ADMIN', `Kicked ${target.name} from the server.`);
      }
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/admin/broadcast') {
      const body = await readJsonBody(req);
      if (!requireAdmin(body)) return sendJson(res, 403, { ok: false, error: 'Admin password required' });
      lastAnnouncement = cleanStr(body.message, 140, '');
      if (lastAnnouncement) addChat('ANNOUNCE', 'ADMIN', lastAnnouncement);
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }
    if (req.method === 'POST' && pathname === '/api/admin/balance') {
      const body = await readJsonBody(req);
      if (!requireAdmin(body)) return sendJson(res, 403, { ok: false, error: 'Admin password required' });
      let idx = 0;
      for (const p of players.values()) {
        p.team = idx % 2;
        idx++;
      }
      addChat('HOST', 'ADMIN', 'Teams auto-balanced.');
      return sendJson(res, 200, { ok: true, state: buildRoomState() });
    }

    if (req.method === 'GET') {
      return serveStatic(req, res, pathname);
    }
    return sendJson(res, 404, { ok: false, error: 'Endpoint not found' });
  } catch (err) {
    return sendJson(res, 400, { ok: false, error: err.message || 'Bad request' });
  }
});

setInterval(pruneDisconnected, 1000).unref();

server.listen(config.port, config.host, () => {
  console.log('====================================================');
  console.log(` FRONTLINE DEDICATED SERVER ONLINE`);
  console.log(` Server Name : ${config.serverName}`);
  console.log(` Listening   : http://${config.host}:${config.port}`);
  console.log(` Dashboard   : http://localhost:${config.port}`);
  console.log(` Map / Mode  : ${config.defaultMapId} / ${config.defaultMode}`);
  console.log(` Config File : ${CONFIG_PATH}`);
  console.log('====================================================');
});
