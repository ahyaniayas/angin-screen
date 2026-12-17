const form = document.querySelector('#connect');
const manual = document.querySelector('#manual');
const pin = document.querySelector('#pin');
const start = document.querySelector('#start');
const stop = document.querySelector('#stop');
const status = document.querySelector('#status');
const code = new URLSearchParams(location.hash.slice(1)).get('code');
if (code) {
  manual.hidden = true;
  pin.required = false;
  history.replaceState(null, '', location.pathname);
}
let current;

const locked = () => !window.isSecureContext || !navigator.mediaDevices?.getUserMedia;
function idle(message) {
  start.disabled = locked();
  stop.disabled = true;
  status.textContent = message;
}

function releaseToken(sender) {
  if (sender) {
    fetch('api/sender', {
      method: 'DELETE', headers: { Authorization: 'Bearer ' + sender }, keepalive: true,
    }).catch(() => {});
  }
}

function finish(session, message) {
  if (current !== session) return;
  current = null;
  session.abort.abort();
  session.stream?.getTracks().forEach(track => track.stop());
  session.context?.close().catch(() => {});
  releaseToken(session.sender);
  idle(message);
}

function joinMessage(code) {
  if (code === 404) return 'PIN atau tautan sesi sudah tidak berlaku. Buka Listen di TV untuk menyambung lagi.';
  if (code === 409) return 'Mikrofon lain sedang tersambung ke TV ini.';
  if (code === 429) return 'Terlalu banyak percobaan PIN. Tunggu sebentar atau pindai QR di TV.';
  return 'TV tidak dapat dihubungi.';
}

form.addEventListener('submit', async event => {
  event.preventDefault();
  if (current || locked()) return;
  const session = { abort: new AbortController(), sending: false };
  current = session;
  start.disabled = true;
  stop.disabled = false;
  status.textContent = 'Menunggu izin mikrofon…';
  try {
    session.context = new AudioContext();
    const resumed = session.context.resume();
    // Attach a handler while Safari is showing the permission prompt.
    resumed.catch(() => {});
    const stream = await navigator.mediaDevices.getUserMedia({
      audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true },
    });
    if (current !== session) {
      stream.getTracks().forEach(track => track.stop());
      return;
    }
    session.stream = stream;
    await resumed;
    if (session.context.sampleRate < 16_000) throw new Error('Laju sampel mikrofon terlalu rendah.');
    await session.context.audioWorklet.addModule('capture.js');
    const response = await fetch('api/join', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(code ? { code } : { pin: pin.value }),
      signal: session.abort.signal,
    });
    if (!response.ok) throw new Error(joinMessage(response.status));
    const { sender } = await response.json();
    if (current !== session) return releaseToken(sender);
    session.sender = sender;

    const source = session.context.createMediaStreamSource(stream);
    const worklet = new AudioWorkletNode(session.context, 'listen-capture');
    const silent = session.context.createGain();
    silent.gain.value = 0;
    source.connect(worklet).connect(silent).connect(session.context.destination);
    stream.getAudioTracks()[0].addEventListener('ended', () => finish(session, 'Mikrofon berhenti.'));
    worklet.port.onmessage = async ({ data }) => {
      if (current !== session) return;
      // Keep at most one waiting chunk so a slow upload cannot delay later speech.
      session.pending = data;
      if (session.sending) return;
      session.sending = true;
      try {
        while (current === session && session.pending) {
          const body = session.pending;
          session.pending = null;
          const response = await fetch('api/sender', {
            method: 'POST', headers: { Authorization: 'Bearer ' + sender },
            body, signal: session.abort.signal,
          });
          if (!response.ok) throw new Error('Sesi TV terputus. Sambungkan kembali untuk melanjutkan.');
        }
      } catch (error) {
        finish(session, error.message);
      } finally {
        session.sending = false;
      }
    };
    status.textContent = 'Mikrofon aktif. Suara dikirim ke TV.';
  } catch (error) {
    finish(session, error.name === 'NotAllowedError' ? 'Izin mikrofon belum diberikan.' : error.message);
  }
});

stop.addEventListener('click', () => { if (current) finish(current, 'Mikrofon berhenti.'); });
window.addEventListener('pagehide', () => { if (current) finish(current, 'Mikrofon berhenti.'); });
if (locked()) idle('Buka halaman melalui HTTPS agar browser bisa mengakses mikrofon.');
