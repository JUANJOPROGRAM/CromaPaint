import test from 'node:test';
import assert from 'node:assert/strict';
import { onRequestPost } from '../functions/api/voz.js';
import { heard, isRecording } from '../server/voice.js';
import { loudest, toWav } from '../app/js/voice.js';

const wav = async (seconds, rate = 16_000) => new Uint8Array(await toWav(new Float32Array(rate * seconds).fill(0.2), rate).arrayBuffer());
function world(run) {
  const store = new Map();
  globalThis.caches = { default: { match: async (r) => store.get(r.url)?.clone(), put: async (r, v) => { store.set(r.url, v); } } };
  return { AI: { run } };
}
const send = (body, env, headers = {}) => onRequestPost({ request: new Request('https://web.example/api/voz', { method: 'POST', body, headers }), env });

test('voz: la grabación de la app es la que acepta el servicio', async () => {
  assert.ok(isRecording(await wav(1)));
  assert.ok(isRecording(await wav(30)));
  assert.ok(!isRecording(await wav(0.1)));
  assert.ok(!isRecording(await wav(40)));
  assert.ok(!isRecording(await wav(1, 44_100)));
  assert.ok(!isRecording(new Uint8Array(40_000)));
  assert.equal(loudest(new Float32Array([0, -0.5, 0.2])), 0.5);
});

test('voz: devuelve el texto y descarta lo inventado', async () => {
  const good = await send(await wav(1), world(async (_, input) => { assert.equal(input.language, 'es'); return { text: ' ¿Cómo hago\n marrón? ' }; }));
  assert.deepEqual(await good.json(), { text: '¿Cómo hago marrón?' });
  for (const text of ['', ' . ', 'Subtítulos realizados por la comunidad de Amara.org', '¡Gracias por ver el video!']) assert.equal(heard({ text }), '');
  const quiet = await send(await wav(1), world(async () => ({ text: '' })));
  assert.deepEqual([quiet.status, await quiet.json()], [422, { error: 'silencio' }]);
});

test('voz: rechaza otras webs, basura y exceso de uso', async (t) => {
  t.mock.method(console, 'error', () => {});
  const env = world(async () => ({ text: 'hola' }));
  assert.equal((await send(await wav(1), env, { Origin: 'https://malo.example' })).status, 403);
  assert.equal((await send('nada', env)).status, 400);
  for (let i = 0; i < 8; i++) assert.equal((await send(await wav(1), env)).status, 200);
  assert.deepEqual(await (await send(await wav(1), env)).json(), { error: 'despacio' });
  assert.deepEqual(await (await send(await wav(1), world(async () => { throw new Error('4006: daily free allocation'); }))).json(), { error: 'cupo' });
});
