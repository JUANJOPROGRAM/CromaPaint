/** POST /api/color: contesta preguntas de color con Workers AI. No guarda las conversaciones. */
import content from '../../app/data/content.json' with { type: 'json' };
import { createAsk, readMessages, textOf } from '../../server/ask.js';
import { aiProblem, allowed, cors, fail, within } from '../../server/gate.js';

export { onRequestOptions } from '../../server/gate.js';

const MODEL = '@cf/google/gemma-4-26b-a4b-it';
// A veces la primera se queda en cola. Si no contesta a tiempo, se pide también a esta y gana la más rápida.
const SPARE = '@cf/zai-org/glm-4.7-flash';
const PATIENCE = 7000;
const PER_DAY = 40;
const PER_MINUTE = 6;
const ask = createAsk(content);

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
    return aiProblem(request, error);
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
