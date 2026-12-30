/** Graba una pregunta hablada y la devuelve como WAV ligero (16 kHz, un canal). El audio no se guarda. */
const RATE = 16_000;
export const MAX_SECONDS = 30;

export const canRecord = () => Boolean(navigator.mediaDevices?.getUserMedia && globalThis.MediaRecorder && globalThis.OfflineAudioContext);

export function toWav(samples, rate = RATE) {
  const view = new DataView(new ArrayBuffer(44 + samples.length * 2));
  const name = (at, text) => [...text].forEach((c, i) => view.setUint8(at + i, c.charCodeAt(0)));
  name(0, 'RIFF'); view.setUint32(4, 36 + samples.length * 2, true); name(8, 'WAVEfmt ');
  view.setUint32(16, 16, true); view.setUint16(20, 1, true); view.setUint16(22, 1, true);
  view.setUint32(24, rate, true); view.setUint32(28, rate * 2, true); view.setUint16(32, 2, true); view.setUint16(34, 16, true);
  name(36, 'data'); view.setUint32(40, samples.length * 2, true);
  for (let i = 0; i < samples.length; i++) view.setInt16(44 + i * 2, Math.max(-1, Math.min(1, samples[i])) * 0x7fff, true);
  return new Blob([view], { type: 'audio/wav' });
}

export function loudest(samples) {
  let top = 0;
  for (const s of samples) if (Math.abs(s) > top) top = Math.abs(s);
  return top;
}

/** Empieza a grabar. Lanza 'permiso' o 'micro' si no se puede. */
export async function record() {
  // Se crea antes de esperar nada: Safari solo lo permite dentro del toque.
  const audio = new (globalThis.AudioContext ?? globalThis.webkitAudioContext)();
  let stream;
  try {
    stream = await navigator.mediaDevices.getUserMedia({ audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true } });
  } catch (error) {
    audio.close();
    throw new Error(['NotAllowedError', 'SecurityError'].includes(error.name) ? 'permiso' : 'micro');
  }
  audio.resume().catch(() => {});
  const ear = audio.createAnalyser();
  ear.fftSize = 1024;
  audio.createMediaStreamSource(stream).connect(ear);
  const wave = new Uint8Array(ear.fftSize);
  const pieces = [];
  const recorder = new MediaRecorder(stream);
  recorder.ondataavailable = (event) => { if (event.data.size) pieces.push(event.data); };
  recorder.start(500);
  const began = performance.now();
  const release = () => stream.getTracks().forEach((track) => track.stop());

  return {
    seconds: () => (performance.now() - began) / 1000,
    /** Volumen de ahora mismo, de 0 a 1. */
    level() {
      ear.getByteTimeDomainData(wave);
      let sum = 0;
      for (const v of wave) sum += (v - 128) ** 2;
      return Math.min(1, (Math.sqrt(sum / wave.length) / 128 * 2.6) ** 0.8);
    },
    cancel() { if (recorder.state !== 'inactive') recorder.stop(); release(); audio.close().catch(() => {}); },
    /** Termina y devuelve el WAV, o null si no se ha oído nada. */
    async finish() {
      if (recorder.state !== 'inactive') {
        const stopped = new Promise((resolve) => { recorder.onstop = resolve; });
        recorder.stop();
        await stopped;
      }
      release();
      try {
        const sound = await audio.decodeAudioData(await new Blob(pieces, { type: recorder.mimeType }).arrayBuffer());
        const length = Math.min(sound.duration, MAX_SECONDS);
        if (length < 0.4) return null;
        const offline = new OfflineAudioContext(1, Math.ceil(length * RATE), RATE);
        const source = offline.createBufferSource();
        source.buffer = sound;
        source.connect(offline.destination);
        source.start();
        const samples = (await offline.startRendering()).getChannelData(0);
        return loudest(samples) < 0.012 ? null : toWav(samples);
      } finally {
        audio.close().catch(() => {});
      }
    },
  };
}
