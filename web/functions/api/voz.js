/** POST /api/voz: pasa una pregunta hablada a texto con Workers AI. No guarda el audio. */
import { aiProblem, allowed, cors, fail, within } from '../../server/gate.js';
import { heard, isRecording, MAX_BYTES, toBase64 } from '../../server/voice.js';

export { onRequestOptions } from '../../server/gate.js';

const MODEL = '@cf/openai/whisper-large-v3-turbo';
const PER_DAY = 40;
const PER_MINUTE = 8;
// Palabras que se dicen aquí, para que no las confunda.
const HINT = 'Pregunta sobre pintura y color: mezclas, tonos, matiz, saturación, complementarios, análogos, tríada, veladura, óleo, acrílico, acuarela, ocre, siena, carmín, cian, magenta.';

export async function onRequestPost({ request, env }) {
  if (!allowed(request)) return fail(request, 403, 'origen');
  if (Number(request.headers.get('Content-Length')) > MAX_BYTES) return fail(request, 413, 'voz');
  const audio = new Uint8Array(await request.arrayBuffer());
  if (!isRecording(audio)) return fail(request, 400, 'voz');
  if (!(await within(request, 'voz-minuto', PER_MINUTE, 60))) return fail(request, 429, 'despacio');
  if (!(await within(request, 'voz-dia', PER_DAY, 86_400))) return fail(request, 429, 'limite');
  let text;
  try {
    text = heard(await env.AI.run(MODEL, { audio: toBase64(audio), language: 'es', vad_filter: true, initial_prompt: HINT, condition_on_previous_text: false }));
  } catch (error) {
    return aiProblem(request, error);
  }
  if (!text) return fail(request, 422, 'silencio');
  return Response.json({ text }, { headers: { 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff', ...cors(request) } });
}
