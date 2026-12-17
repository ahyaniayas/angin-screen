const copy = {
  id: {
    pageTitle: 'Angin Screen · Mendengar',
    heading: 'Mendengar',
    subtitle: 'Kirim suara mikrofon ponsel langsung ke TV di jaringan Wi-Fi yang sama.',
    badgeIdle: 'Siap',
    badgeConnecting: 'Menyambung…',
    badgeLive: 'Mengudara',
    badgeExpired: 'Sesi berakhir',
    micHintIdle: 'Ketuk mikrofon atau tombol di bawah untuk mulai',
    micHintLive: 'Ketuk mikrofon untuk berhenti mengirim suara',
    micHintExpired: 'Sesi ini sudah tidak berlaku',
    micAriaStart: 'Mulai bicara',
    micAriaStop: 'Berhenti bicara',
    qrPaired: 'Tautan QR siap disambungkan',
    pinLabel: 'PIN penyambungan TV',
    pinNeeded: 'Masukkan 6 digit PIN yang tampil di layar TV.',
    echoCancelTitle: 'Peredam gema',
    echoCancelDesc: 'Cegah dengung speaker TV (matikan untuk latensi tercepat)',
    keepAwakeTitle: 'Layar tetap menyala',
    keepAwakeDesc: 'Cegah mikrofon mati & redup otomatis hemat baterai',
    keepAwakeUnsupported: 'Redup otomatis aktif (jaga layar ponsel tidak terkunci)',
    startBtn: 'Mulai bicara',
    dimBtn: 'Redupkan',
    stopBtn: 'Berhenti',
    dimActiveLabel: 'Mikrofon aktif · Hemat baterai',
    dimWakeHint: 'Ketuk layar di mana saja untuk mencerahkan',
    exitReconnectBtn: 'Keluar sesi ini dan hubungkan ulang',
    waitingMic: 'Menunggu izin mikrofon…',
    lowSampleRate: 'Laju sampel mikrofon terlalu rendah.',
    liveStatus: 'Mikrofon aktif (latensi rendah). Layar meredup otomatis untuk hemat baterai.',
    liveStatusNoAwake: 'Mikrofon aktif (latensi rendah). Suara dikirim langsung ke TV.',
    stoppedStatus: 'Mikrofon dihentikan.',
    micDenied: 'Izin mikrofon belum diberikan di browser.',
    httpsRequired: 'Buka halaman melalui HTTPS agar browser dapat mengakses mikrofon.',
    expiredJoin: 'PIN atau tautan sesi sudah tidak berlaku.',
    busyJoin: 'Mikrofon lain sedang tersambung ke TV ini.',
    rateLimitJoin: 'Terlalu banyak percobaan PIN. Tunggu sebentar atau pindai QR di TV.',
    unreachableJoin: 'TV tidak dapat dihubungi di jaringan lokal.',
    disconnectedSession: 'Sesi TV telah berakhir atau terputus.',
    fallbackReconnect: 'Tutup tab ini untuk memindai QR baru, atau masukkan PIN baru dari TV.',
  },
  en: {
    pageTitle: 'Angin Screen · Listen',
    heading: 'Listen',
    subtitle: 'Stream your phone microphone directly to the TV over the same Wi-Fi network.',
    badgeIdle: 'Ready',
    badgeConnecting: 'Connecting…',
    badgeLive: 'On air',
    badgeExpired: 'Session expired',
    micHintIdle: 'Tap the microphone or the button below to start',
    micHintLive: 'Tap the microphone to stop streaming',
    micHintExpired: 'This session is no longer valid',
    micAriaStart: 'Start talking',
    micAriaStop: 'Stop talking',
    qrPaired: 'QR pairing link ready',
    pinLabel: 'TV pairing PIN',
    pinNeeded: 'Enter the 6-digit PIN shown on the TV screen.',
    echoCancelTitle: 'Echo cancellation',
    echoCancelDesc: 'Prevent TV speaker feedback (turn off for lowest latency)',
    keepAwakeTitle: 'Keep screen awake',
    keepAwakeDesc: 'Prevent mic sleep & auto-dim to save battery',
    keepAwakeUnsupported: 'Auto-dim enabled (keep your phone unlocked)',
    startBtn: 'Start talking',
    dimBtn: 'Dim screen',
    stopBtn: 'Stop',
    dimActiveLabel: 'Microphone live · Battery saver',
    dimWakeHint: 'Tap anywhere to brighten the screen',
    exitReconnectBtn: 'Leave this session and reconnect',
    waitingMic: 'Waiting for microphone permission…',
    lowSampleRate: 'Microphone sample rate is too low.',
    liveStatus: 'Microphone live (low latency). Screen will auto-dim to save battery.',
    liveStatusNoAwake: 'Microphone live (low latency). Audio is streaming to the TV.',
    stoppedStatus: 'Microphone stopped.',
    micDenied: 'Microphone permission was not granted.',
    httpsRequired: 'Open this page over HTTPS so the browser can access the microphone.',
    expiredJoin: 'This PIN or session link is no longer valid.',
    busyJoin: 'Another microphone is currently connected to this TV.',
    rateLimitJoin: 'Too many PIN attempts. Wait a moment or scan the QR code on the TV.',
    unreachableJoin: 'Could not reach the TV on the local network.',
    disconnectedSession: 'The TV session ended or disconnected.',
    fallbackReconnect: 'Close this tab to scan a new QR code, or enter the new PIN from the TV.',
  },
};

function detectLanguage() {
  for (const locale of (navigator.languages || []).concat(navigator.language || [])) {
    const code = String(locale).toLowerCase().split(/[-_]/)[0];
    if (code === 'id' || code === 'in') return 'id';
    if (code === 'en') return 'en';
  }
  return 'id';
}

const lang = detectLanguage();
const t = key => copy[lang][key] ?? copy.id[key];

document.documentElement.lang = lang;
for (const element of document.querySelectorAll('[data-i18n]')) {
  element.textContent = t(element.dataset.i18n);
}

const themeMeta = document.querySelector('#theme-color');
const form = document.querySelector('#connect');
const manual = document.querySelector('#manual');
const qrReady = document.querySelector('#qr-ready');
const pin = document.querySelector('#pin');
const echoCancelInput = document.querySelector('#echo-cancel');
const keepAwakeInput = document.querySelector('#keep-awake');
const awakeDesc = document.querySelector('#awake-desc');
const start = document.querySelector('#start');
const dimBtn = document.querySelector('#dim-btn');
const stop = document.querySelector('#stop');
const micToggle = document.querySelector('#mic-toggle');
const micStage = document.querySelector('#mic-stage');
const micHint = document.querySelector('#mic-hint');
const badgeText = document.querySelector('#badge-text');
const timerEl = document.querySelector('#timer');
const dimOverlay = document.querySelector('#dim-overlay');
const dimTimerEl = document.querySelector('#dim-timer');
const status = document.querySelector('#status');
const exitWrap = document.querySelector('#exit-wrap');
const exitBtn = document.querySelector('#exit-session');

if (!('wakeLock' in navigator)) {
  awakeDesc.textContent = t('keepAwakeUnsupported');
}

let code = new URLSearchParams(location.hash.slice(1)).get('code');
if (code) {
  manual.hidden = true;
  pin.required = false;
  qrReady.hidden = false;
  history.replaceState(null, '', location.pathname);
}

const AUTO_DIM_MS = 12_000;
const MAX_WS_BUFFERED_BYTES = 1920; // Drop frames locally if >60ms queued in socket
let current = null;
let timerId = null;
let autoDimId = null;
let wakeSentinel = null;

const locked = () => !window.isSecureContext || !navigator.mediaDevices?.getUserMedia;

function micConstraints() {
  const dsp = echoCancelInput.checked;
  return {
    audio: {
      channelCount: 1,
      echoCancellation: dsp,
      noiseSuppression: dsp,
      autoGainControl: dsp,
      latency: 0.01,
    },
  };
}

async function syncWakeLock() {
  const shouldHold = Boolean(current) && keepAwakeInput.checked && document.visibilityState === 'visible';
  if (!shouldHold) {
    if (wakeSentinel) {
      const active = wakeSentinel;
      wakeSentinel = null;
      await active.release().catch(() => {});
    }
    return;
  }
  if (wakeSentinel && !wakeSentinel.released) return;
  if ('wakeLock' in navigator) {
    try {
      wakeSentinel = await navigator.wakeLock.request('screen');
      wakeSentinel.addEventListener('release', () => {
        if (wakeSentinel?.released) wakeSentinel = null;
      });
    } catch {
      wakeSentinel = null;
    }
  }
}

function clearAutoDim() {
  if (autoDimId) {
    clearTimeout(autoDimId);
    autoDimId = null;
  }
}

function setDimmed(dimmed) {
  clearAutoDim();
  const activeDim = Boolean(dimmed && current);
  document.body.dataset.dim = activeDim ? 'true' : 'false';
  dimOverlay.hidden = !activeDim;
  dimOverlay.dataset.level = '0';
  themeMeta?.setAttribute('content', activeDim ? '#020408' : '#f5fbff');
  if (!activeDim && current && keepAwakeInput.checked) {
    scheduleAutoDim();
  }
}

function scheduleAutoDim() {
  clearAutoDim();
  if (!current || !keepAwakeInput.checked || document.body.dataset.dim === 'true') return;
  autoDimId = setTimeout(() => {
    if (current && keepAwakeInput.checked) setDimmed(true);
  }, AUTO_DIM_MS);
}

function setVisualState(state) {
  document.body.dataset.state = state;
  micStage.dataset.level = '0';
  if (state !== 'live') setDimmed(false);

  if (state === 'live') {
    badgeText.textContent = t('badgeLive');
    micHint.textContent = t('micHintLive');
    micToggle.setAttribute('aria-label', t('micAriaStop'));
    start.hidden = true;
    dimBtn.hidden = false;
    stop.hidden = false;
    stop.disabled = false;
    exitWrap.hidden = true;
  } else if (state === 'connecting') {
    badgeText.textContent = t('badgeConnecting');
    micHint.textContent = t('waitingMic');
    micToggle.setAttribute('aria-label', t('micAriaStop'));
    start.disabled = true;
    dimBtn.hidden = true;
    stop.hidden = true;
    exitWrap.hidden = true;
  } else if (state === 'expired') {
    badgeText.textContent = t('badgeExpired');
    micHint.textContent = t('micHintExpired');
    micToggle.setAttribute('aria-label', t('micAriaStart'));
    start.hidden = false;
    start.disabled = locked();
    dimBtn.hidden = true;
    stop.hidden = true;
    stop.disabled = true;
    exitWrap.hidden = false;
  } else {
    badgeText.textContent = t('badgeIdle');
    micHint.textContent = t('micHintIdle');
    micToggle.setAttribute('aria-label', t('micAriaStart'));
    start.hidden = false;
    start.disabled = locked();
    dimBtn.hidden = true;
    stop.hidden = true;
    stop.disabled = true;
    exitWrap.hidden = true;
  }
  micToggle.disabled = locked();
}

function startTimer() {
  stopTimer();
  const startedAt = Date.now();
  timerEl.textContent = '00:00';
  dimTimerEl.textContent = '00:00';
  timerEl.hidden = false;
  timerId = setInterval(() => {
    const totalSeconds = Math.floor((Date.now() - startedAt) / 1000);
    const mins = String(Math.floor(totalSeconds / 60)).padStart(2, '0');
    const secs = String(totalSeconds % 60).padStart(2, '0');
    const formatted = `${mins}:${secs}`;
    timerEl.textContent = formatted;
    dimTimerEl.textContent = formatted;
  }, 1000);
}

function stopTimer() {
  if (timerId) {
    clearInterval(timerId);
    timerId = null;
  }
  timerEl.hidden = true;
}

function measureLevel(buffer) {
  const samples = new Int16Array(buffer);
  if (!samples.length) return 0;
  let sumSquares = 0;
  for (let i = 0; i < samples.length; i += 2) {
    const normalized = samples[i] / 32768;
    sumSquares += normalized * normalized;
  }
  const rms = Math.sqrt(sumSquares / Math.ceil(samples.length / 2));
  if (rms < 0.008) return 0;
  if (rms < 0.022) return 1;
  if (rms < 0.048) return 2;
  if (rms < 0.095) return 3;
  if (rms < 0.17) return 4;
  return 5;
}

function idle(message, expired = false) {
  stopTimer();
  setVisualState(expired ? 'expired' : 'idle');
  status.textContent = message;
  syncWakeLock();
}

function releaseToken(sender) {
  if (sender) {
    fetch('api/sender', {
      method: 'DELETE',
      headers: { Authorization: 'Bearer ' + sender },
      keepalive: true,
    }).catch(() => {});
  }
}

function finish(session, message, expired = false) {
  if (current !== session) return;
  current = null;
  session.closing = true;
  session.abort.abort();
  if (session.ws && session.ws.readyState <= WebSocket.OPEN) {
    try { session.ws.close(); } catch {}
  }
  session.source?.disconnect();
  session.stream?.getTracks().forEach(track => track.stop());
  session.context?.close().catch(() => {});
  if (!session.wsOpened) releaseToken(session.sender);
  idle(message, expired);
}

class SessionError extends Error {
  constructor(message, expired = false) {
    super(message);
    this.expired = expired;
  }
}

function joinError(statusCode) {
  if (statusCode === 404) return new SessionError(t('expiredJoin'), true);
  if (statusCode === 409) return new SessionError(t('busyJoin'), false);
  if (statusCode === 429) return new SessionError(t('rateLimitJoin'), false);
  return new SessionError(t('unreachableJoin'), false);
}

function openAudioSocket(session, sender) {
  return new Promise((resolve, reject) => {
    const wsProtocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
    const wsUrl = new URL('api/ws', `${wsProtocol}//${location.host}${location.pathname}`);
    const ws = new WebSocket(wsUrl);
    ws.binaryType = 'arraybuffer';
    let settled = false;

    ws.addEventListener('open', () => {
      settled = true;
      session.ws = ws;
      session.wsOpened = true;
      ws.send('Bearer ' + sender);
      resolve(ws);
    });

    ws.addEventListener('error', () => {
      if (!settled) {
        settled = true;
        reject(new SessionError(t('unreachableJoin'), true));
      }
    });

    ws.addEventListener('close', () => {
      if (!settled) {
        settled = true;
        reject(new SessionError(t('disconnectedSession'), true));
      } else if (!session.closing && current === session) {
        finish(session, t('disconnectedSession'), true);
      }
    });
  });
}

function attachStreamToWorklet(session, stream) {
  const previousStream = session.stream;
  const previousSource = session.source;
  session.stream = stream;
  const source = session.context.createMediaStreamSource(stream);
  session.source = source;
  source.connect(session.worklet);
  if (previousSource) {
    try { previousSource.disconnect(); } catch {}
  }
  if (previousStream && previousStream !== stream) {
    previousStream.getTracks().forEach(track => track.stop());
  }
  stream.getAudioTracks()[0].addEventListener('ended', () => {
    if (current === session && session.stream === stream) {
      finish(session, t('stoppedStatus'), false);
    }
  });
}

async function beginSession() {
  if (current || locked()) return;
  if (!code && !/^\d{6}$/.test(pin.value.trim())) {
    status.textContent = t('pinNeeded');
    pin.focus();
    return;
  }

  const session = { abort: new AbortController(), closing: false, wsOpened: false };
  current = session;
  setVisualState('connecting');
  status.textContent = t('waitingMic');
  syncWakeLock();

  try {
    session.context = new AudioContext({ latencyHint: 'interactive' });
    const resumed = session.context.resume();
    resumed.catch(() => {});
    const stream = await navigator.mediaDevices.getUserMedia(micConstraints());
    if (current !== session) {
      stream.getTracks().forEach(track => track.stop());
      return;
    }
    await resumed;
    if (session.context.sampleRate < 16_000) {
      stream.getTracks().forEach(track => track.stop());
      throw new SessionError(t('lowSampleRate'));
    }
    await session.context.audioWorklet.addModule('capture.js');

    const response = await fetch('api/join', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(code ? { code } : { pin: pin.value.trim() }),
      signal: session.abort.signal,
    });
    if (!response.ok) {
      stream.getTracks().forEach(track => track.stop());
      throw joinError(response.status);
    }

    const { sender } = await response.json();
    if (current !== session) {
      stream.getTracks().forEach(track => track.stop());
      return releaseToken(sender);
    }
    session.sender = sender;

    let ws = null;
    try {
      ws = await openAudioSocket(session, sender);
    } catch {
      ws = null;
    }
    if (current !== session) return;

    const worklet = new AudioWorkletNode(session.context, 'listen-capture');
    session.worklet = worklet;
    const silent = session.context.createGain();
    silent.gain.value = 0;
    worklet.connect(silent).connect(session.context.destination);
    attachStreamToWorklet(session, stream);

    worklet.port.onmessage = async ({ data }) => {
      if (current !== session) return;
      const level = String(measureLevel(data));
      if (document.body.dataset.dim === 'true') {
        dimOverlay.dataset.level = level;
      } else {
        micStage.dataset.level = level;
      }

      // Primary ultra-low-latency path: binary WebSocket streaming
      if (ws) {
        if (ws.readyState === WebSocket.OPEN && ws.bufferedAmount <= MAX_WS_BUFFERED_BYTES) {
          ws.send(data);
        }
        return;
      }

      // Fallback path if a browser/proxy blocked WebSocket upgrade
      session.pending = data;
      if (session.sending) return;
      session.sending = true;
      try {
        while (current === session && session.pending) {
          const body = session.pending;
          session.pending = null;
          const sendResp = await fetch('api/sender', {
            method: 'POST',
            headers: { Authorization: 'Bearer ' + sender },
            body,
            signal: session.abort.signal,
          });
          if (!sendResp.ok) {
            throw new SessionError(t('disconnectedSession'), sendResp.status === 404);
          }
        }
      } catch (error) {
        if (error.name === 'AbortError') return;
        const expired = error instanceof SessionError ? error.expired : true;
        finish(session, error instanceof SessionError ? error.message : t('disconnectedSession'), expired);
      } finally {
        session.sending = false;
      }
    };

    setVisualState('live');
    startTimer();
    await syncWakeLock();
    scheduleAutoDim();
    status.textContent = keepAwakeInput.checked ? t('liveStatus') : t('liveStatusNoAwake');
  } catch (error) {
    if (error.name === 'AbortError') return;
    if (error.name === 'NotAllowedError') {
      finish(session, t('micDenied'), false);
    } else if (error instanceof SessionError) {
      finish(session, error.message, error.expired);
    } else {
      finish(session, t('unreachableJoin'), true);
    }
  }
}

pin.addEventListener('input', () => {
  const digits = pin.value.replace(/\D+/g, '').slice(0, 6);
  if (pin.value !== digits) pin.value = digits;
});

echoCancelInput.addEventListener('change', async () => {
  const session = current;
  if (!session?.worklet) return;
  try {
    const nextStream = await navigator.mediaDevices.getUserMedia(micConstraints());
    if (current !== session) {
      nextStream.getTracks().forEach(track => track.stop());
      return;
    }
    attachStreamToWorklet(session, nextStream);
  } catch {
    // Keep existing stream if hot-swapping constraints fails
  }
});

keepAwakeInput.addEventListener('change', () => {
  syncWakeLock();
  if (current) {
    status.textContent = keepAwakeInput.checked ? t('liveStatus') : t('liveStatusNoAwake');
    if (keepAwakeInput.checked) scheduleAutoDim();
    else clearAutoDim();
  }
});

document.addEventListener('visibilitychange', () => {
  syncWakeLock();
});

document.addEventListener('pointerdown', event => {
  if (current && document.body.dataset.dim !== 'true' && !dimBtn.contains(event.target)) {
    scheduleAutoDim();
  }
});

dimBtn.addEventListener('click', () => {
  setDimmed(true);
});

dimOverlay.addEventListener('click', event => {
  event.preventDefault();
  event.stopPropagation();
  setDimmed(false);
});

form.addEventListener('submit', event => {
  event.preventDefault();
  beginSession();
});

micToggle.addEventListener('click', () => {
  if (current) {
    finish(current, t('stoppedStatus'), false);
  } else {
    beginSession();
  }
});

stop.addEventListener('click', () => {
  if (current) finish(current, t('stoppedStatus'), false);
});

exitBtn.addEventListener('click', () => {
  if (current) finish(current, '', false);
  code = null;
  qrReady.hidden = true;
  manual.hidden = false;
  pin.required = true;
  pin.value = '';
  window.close();
  setTimeout(() => {
    if (!document.hidden) {
      idle(t('fallbackReconnect'), false);
      pin.focus();
    }
  }, 180);
});

window.addEventListener('pagehide', () => {
  if (current) finish(current, t('stoppedStatus'), false);
});

if (locked()) {
  idle(t('httpsRequired'), false);
} else {
  setVisualState('idle');
}
