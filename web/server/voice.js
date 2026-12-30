/** Comprueba la grabación y limpia lo que se ha entendido. Sin nada de Cloudflare, para poder probarlo. */
export const RATE = 16_000;
export const MAX_SECONDS = 30;
export const MAX_BYTES = 44 + (MAX_SECONDS + 1) * RATE * 2;

/** Solo WAV de 16 bits, un canal y 16 kHz: es lo que envían las apps. */
export function isRecording(bytes) {
  if (bytes.length < 44 + RATE * 0.3 * 2 || bytes.length > MAX_BYTES) return false;
  const name = (at) => String.fromCharCode(...bytes.subarray(at, at + 4));
  const view = new DataView(bytes.buffer, bytes.byteOffset, 44);
  return name(0) === 'RIFF' && name(8) === 'WAVE' && view.getUint16(20, true) === 1
    && view.getUint16(22, true) === 1 && view.getUint32(24, true) === RATE && view.getUint16(34, true) === 16;
}

export function toBase64(bytes) {
  if (bytes.toBase64) return bytes.toBase64();
  let text = '';
  for (let i = 0; i < bytes.length; i += 0x8000) text += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(text);
}

// Con ruido o silencio, el modelo se inventa despedidas de vídeos.
const INVENTED = /amara\.org|subt[ií]tul(os|ado)|gracias por ver|suscr[ií]b/i;

/** El texto entendido, o vacío si no había nada que entender. */
export function heard(result, limit = 400) {
  const text = String(result?.text ?? '').replace(/\s+/g, ' ').trim();
  return INVENTED.test(text) || !/\p{L}{2}/u.test(text) ? '' : text.slice(0, limit);
}
