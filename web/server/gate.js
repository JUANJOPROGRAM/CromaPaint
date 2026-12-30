/** Lo común a los servicios: quién puede llamar, cuánto y cómo se dice que no. */
// La app de Windows sirve la web desde este nombre interno.
const FRIENDS = new Set(['https://cromapaint.example']);

export const cors = (request) => {
  const origin = request.headers.get('Origin');
  return FRIENDS.has(origin) ? { 'Access-Control-Allow-Origin': origin, Vary: 'Origin' } : {};
};
export const fail = (request, status, error) => Response.json({ error }, { status, headers: { 'Cache-Control': 'no-store', ...cors(request) } });

export const allowed = (request) => {
  const origin = request.headers.get('Origin');
  return !origin || origin === new URL(request.url).origin || FRIENDS.has(origin);
};

/** Cuenta los usos por persona. Se guarda una huella de la dirección, que caduca sola; nunca la dirección. */
export async function within(request, name, limit, seconds) {
  const slot = Math.floor(Date.now() / 1000 / seconds);
  const source = `${new URL(request.url).host}:${name}:${slot}:${request.headers.get('CF-Connecting-IP') ?? ''}`;
  const hash = [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(source)))].slice(0, 12).map((b) => b.toString(16).padStart(2, '0')).join('');
  const key = new Request(`https://limite.cromapaint.example/${hash}`);
  const used = Number(await (await caches.default.match(key))?.text() ?? 0);
  if (used >= limit) return false;
  await caches.default.put(key, new Response(String(used + 1), { headers: { 'Cache-Control': `max-age=${seconds}` } }));
  return true;
}

export function onRequestOptions({ request }) {
  if (!allowed(request)) return new Response(null, { status: 403 });
  return new Response(null, { status: 204, headers: { ...cors(request), 'Access-Control-Allow-Methods': 'POST', 'Access-Control-Allow-Headers': 'Content-Type', 'Access-Control-Max-Age': '86400' } });
}

/** El cupo gratuito del día es de todos: 3036 y 4006 avisan de que se ha gastado. */
export const aiProblem = (request, error) => {
  const spent = /neuron|3036|4006|daily/i.test(String(error?.message));
  console.error('IA', error?.message);
  return fail(request, spent ? 429 : 503, spent ? 'cupo' : 'fallo');
};
