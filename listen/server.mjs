import { randomBytes, randomInt } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer as createHttpServer } from 'node:http';
import { createServer as createHttpsServer } from 'node:https';

const sessionLifetime = 30 * 60_000;
const audioBytes = 2560; // 80 ms of 16 kHz mono PCM16.
const sessions = new Map();
const pins = new Map();
const codes = new Map();
const senders = new Map();
const heartbeat = Buffer.from([0, 0]);
const senderLeft = Buffer.from([0, 1]);
const token = () => randomBytes(24).toString('base64url');
let failedPins = 0;

const content = new Map([
  ['/listen/', ['index.html', 'text/html; charset=utf-8']],
  ['/listen/sender.js', ['sender.js', 'text/javascript; charset=utf-8']],
  ['/listen/capture.js', ['capture.js', 'text/javascript; charset=utf-8']],
  ['/listen/style.css', ['style.css', 'text/css; charset=utf-8']],
].map(([path, [file, type]]) => [path, [readFileSync(new URL(file, import.meta.url)), type]]));

function reply(response, status, data) {
  response.writeHead(status, data ? { 'Content-Type': 'application/json' } : {});
  response.end(data ? JSON.stringify(data) : undefined);
}

async function readBody(request, limit) {
  const chunks = [];
  let size = 0;
  for await (const chunk of request.iterator({ destroyOnReturn: false })) {
    size += chunk.length;
    if (size > limit) {
      request.resume();
      throw new Error('Request too large');
    }
    chunks.push(chunk);
  }
  return Buffer.concat(chunks, size);
}

function endSender(room) {
  if (!room.sender) return;
  senders.delete(room.sender);
  room.sender = null;
  room.stream?.write(senderLeft);
}

function endRoom(room) {
  sessions.delete(room.receiver);
  pins.delete(room.pin);
  codes.delete(room.code);
  endSender(room);
  room.stream?.end();
}

function createRoom(response) {
  if (sessions.size >= 32) return reply(response, 503);
  let pin;
  do { pin = String(randomInt(1_000_000)).padStart(6, '0'); } while (pins.has(pin));
  const room = {
    pin, code: token(), receiver: token(), sender: null, stream: null,
    created: Date.now(), lastAudio: 0, budget: 8,
  };
  sessions.set(room.receiver, room);
  pins.set(pin, room);
  codes.set(room.code, room);
  reply(response, 201, { pin, code: room.code, receiver: room.receiver });
}

async function join(request, response) {
  const { pin, code } = JSON.parse(await readBody(request, 256));
  const usesPin = typeof pin === 'string' && /^\d{6}$/.test(pin);
  if (usesPin && failedPins >= 30) return reply(response, 429);
  const room = typeof code === 'string' && code ? codes.get(code) : usesPin ? pins.get(pin) : null;
  if (!room?.stream) {
    if (usesPin) failedPins++;
    return reply(response, 404);
  }
  if (room.sender) return reply(response, 409);
  room.sender = token();
  room.lastAudio = Date.now();
  room.budget = 8;
  senders.set(room.sender, room);
  reply(response, 201, { sender: room.sender });
}

async function sendAudio(request, response, room, credential) {
  const audio = await readBody(request, audioBytes);
  if (room.sender !== credential || !room.stream) return reply(response, 404);
  if (audio.length !== audioBytes) return reply(response, 400);
  if (room.budget <= 0) return reply(response, 429);
  room.budget--;
  room.lastAudio = Date.now();
  // A slow receiver should skip live audio rather than build up a long delay.
  if (room.stream.writableLength < audioBytes * 3) {
    const header = Buffer.alloc(2);
    header.writeUInt16BE(audioBytes);
    room.stream.write(Buffer.concat([header, audio]));
  }
  reply(response, 204);
}

async function handle(request, response) {
  response.setHeader('Cache-Control', 'no-store, no-transform');
  response.setHeader('X-Content-Type-Options', 'nosniff');
  response.setHeader('Content-Security-Policy', "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
  response.setHeader('Referrer-Policy', 'no-referrer');
  const path = request.url.split('?')[0];
  const method = request.method;
  if (method === 'GET' && path === '/listen') {
    response.writeHead(308, { Location: '/listen/' });
    return response.end();
  }
  if (method === 'GET' && content.has(path)) {
    const [body, type] = content.get(path);
    response.writeHead(200, { 'Content-Type': type });
    return response.end(body);
  }

  if (request.headers['sec-fetch-site'] === 'cross-site') return reply(response, 403);
  const credential = request.headers.authorization?.match(/^Bearer ([\w-]+)$/)?.[1];
  if (method === 'POST' && path === '/listen/api/session') return createRoom(response);
  if (method === 'POST' && path === '/listen/api/join') return join(request, response);
  if (path === '/listen/api/receiver') {
    const room = sessions.get(credential);
    if (!room) return reply(response, 404);
    if (method === 'DELETE') {
      endRoom(room);
      return reply(response, 204);
    }
    if (method === 'GET' && !room.stream) {
      room.stream = response;
      response.writeHead(200, { 'Content-Type': 'application/octet-stream', 'X-Accel-Buffering': 'no' });
      response.on('close', () => {
        if (sessions.has(room.receiver)) endRoom(room);
      });
      return response.write(heartbeat);
    }
    return reply(response, 409);
  }
  if (path === '/listen/api/sender') {
    const room = senders.get(credential);
    if (!room) return reply(response, 404);
    if (method === 'DELETE') {
      endSender(room);
      return reply(response, 204);
    }
    if (method === 'POST') return sendAudio(request, response, room, credential);
  }
  return reply(response, 404);
}

const timer = setInterval(() => {
  const now = Date.now();
  for (const room of sessions.values()) {
    if (now - room.created >= sessionLifetime || (!room.stream && now - room.created > 15_000)) {
      endRoom(room);
    } else if (room.stream && room.stream.writableLength < audioBytes * 3) {
      if (room.sender && now - room.lastAudio > 12_000) endSender(room);
      room.stream.write(heartbeat);
    }
  }
}, 2_000);
timer.unref();
setInterval(() => {
  for (const room of sessions.values()) room.budget = Math.min(8, room.budget + 2);
}, 125).unref();
setInterval(() => { failedPins = 0; }, 60_000).unref();

const handler = (request, response) => {
  handle(request, response).catch(() => {
    if (response.headersSent) response.destroy();
    else reply(response, 400);
  });
};
const { LISTEN_CERT, LISTEN_KEY, LISTEN_HOST = '127.0.0.1', LISTEN_PORT = '8787' } = process.env;
if (Boolean(LISTEN_CERT) !== Boolean(LISTEN_KEY)) throw new Error('Set both LISTEN_CERT and LISTEN_KEY.');
const server = LISTEN_CERT
  ? createHttpsServer({ cert: readFileSync(LISTEN_CERT), key: readFileSync(LISTEN_KEY) }, handler)
  : createHttpServer(handler);
server.requestTimeout = 10_000;
server.headersTimeout = 10_000;
server.listen(Number(LISTEN_PORT), LISTEN_HOST, () => {
  console.log(`Angin Listen ready on ${LISTEN_HOST}:${server.address().port}`);
});
