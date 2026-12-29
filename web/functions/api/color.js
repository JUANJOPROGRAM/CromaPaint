/** POST /api/color: contesta preguntas de color con Workers AI. No guarda las conversaciones. */
import content from '../../app/data/content.json' with { type: 'json' };
import { createAsk, readMessages, textOf } from '../../server/ask.js';

const MODEL = '@cf/google/gemma-4-26b-a4b-it';
// A veces la primera se queda en cola. Si no contesta a tiempo, se pide también a esta y gana la más rápida.
const SPARE = '@cf/zai-org/glm-4.7-flash';
const PATIENCE = 7000;
const PER_DAY = 40;
const PER_MINUTE = 6;
// La app de Windows sirve la web desde este nombre interno.
const FRIENDS = new Set(['https://cromapaint.example']);
const ask = createAsk(content);

const cors = (request) => {
  const origin = request.headers.get('Origin');
  return FRIENDS.has(origin) ? { 'Access-Control-Allow-Origin': origin, Vary: 'Origin' } : {};
};
const fail = (request, status, error) => Response.json({ error }, { status, headers: { 'Cache-Control': 'no-store', ...cors(request) } });

const allowed = (request) => {
  const origin = request.headers.get('Origin');
  return !origin || origin === new URL(request.url).origin || FRIENDS.has(origin);
};

/** Cuenta los usos por persona. Se guarda una huella de la dirección, que caduca sola; nunca la dirección. */
async function within(request, name, limit, seconds) {
  const slot = Math.floor(Date.now() / 1000 / seconds);
  const source = `${new URL(request.url).host}:${name}:${slot}:${request.headers.get('CF-Connecting-IP') ?? ''}`;
  const hash = [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(source)))].slice(0, 12).map((b) => b.toString(16).padStart(2, '0')).join('');
  const key = new Request(`https://limite.cromapaint.example/${hash}`);
  const used = Number(await (await caches.default.match(key))?.text() ?? 0);
  if (used >= limit) return false;
  await caches.default.put(key, new Response(String(used + 1), { headers: { 'Cache-Control': `max-age=${seconds}` } }));
  return true;
}

async function think(ai, input) {
  const first = ai.run(MODEL, input);
  let timer;
  const late = new Promise((resolve) => { timer = setTimeout(resolve, PATIENCE, null); });
  try {
    const quick = await Promise.race([first, late]);
    if (quick) return quick;
  } finally {
    clearTimeout(timer);
  }
  try {
    return await Promise.any([first, ai.run(SPARE, input)]);
  } catch (error) {
    throw error.errors?.[0] ?? error;
  }
}

export function onRequestOptions({ request }) {
  if (!allowed(request)) return new Response(null, { status: 403 });
  return new Response(null, { status: 204, headers: { ...cors(request), 'Access-Control-Allow-Methods': 'POST', 'Access-Control-Allow-Headers': 'Content-Type', 'Access-Control-Max-Age': '86400' } });
}

export async function onRequestPost({ request, env }) {
  if (!allowed(request)) return fail(request, 403, 'origen');
  if (Number(request.headers.get('Content-Length')) > 20_000) return fail(request, 400, 'pregunta');
  const raw = await request.text();
  let messages = null;
  try { messages = raw.length < 20_000 ? readMessages(JSON.parse(raw)) : null; } catch { /* no es JSON */ }
  if (!messages) return fail(request, 400, 'pregunta');
  if (!(await within(request, 'minuto', PER_MINUTE, 60))) return fail(request, 429, 'despacio');
  if (!(await within(request, 'dia', PER_DAY, 86_400))) return fail(request, 429, 'limite');

  const question = messages.at(-1).content;
  const system = ask.brief(question, messages.at(-3)?.content);
  let source;
  try {
    source = await think(env.AI, {
      messages: [{ role: 'system', content: system }, ...messages],
      stream: true, max_tokens: 600, temperature: 0.3, chat_template_kwargs: { enable_thinking: false },
    });
  } catch (error) {
    // 3036 / 4006: se ha gastado el cupo gratuito del día, que es de todos.
    const spent = /neuron|3036|4006|daily/i.test(String(error?.message));
    console.error('IA', error?.message);
    return fail(request, spent ? 429 : 503, spent ? 'cupo' : 'fallo');
  }

  const encoder = new TextEncoder();
  const send = (value) => encoder.encode(`${JSON.stringify(value)}\n`);
  let rest = '';
  const lines = (controller, chunk) => {
    const parts = (rest + chunk).split('\n');
    rest = parts.pop();
    for (const line of parts) {
      const text = line.startsWith('data:') ? textOf(line.slice(5).trim()) : '';
      if (text) controller.enqueue(send({ text }));
    }
  };
  const body = source.pipeThrough(new TextDecoderStream()).pipeThrough(new TransformStream({
    start(controller) {
      const mixed = ask.mixFor(question);
      if (mixed) controller.enqueue(send({ mix: mixed }));
    },
    transform: (chunk, controller) => lines(controller, chunk),
    flush(controller) { lines(controller, '\n'); controller.enqueue(send({ end: true })); },
  }));
  return new Response(body, { headers: { 'Content-Type': 'application/x-ndjson; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff', ...cors(request) } });
}
