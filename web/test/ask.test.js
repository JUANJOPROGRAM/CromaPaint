import test from 'node:test';
import assert from 'node:assert/strict';
import content from '../app/data/content.json' with { type: 'json' };
import { createAsk, readMessages, textOf, MAX_QUESTION, RECIPES } from '../server/ask.js';
import { onRequestOptions, onRequestPost } from '../functions/api/color.js';

const ask = createAsk(content);
const user = (text) => ({ role: 'user', content: text });

test('asistente: reconoce mezclas y no inventa donde no las hay', () => {
  assert.equal(ask.mixFor('¿Qué pasa si mezclo rojo y verde?').name, 'marrón');
  assert.deepEqual(ask.mixFor('mezcla 2 partes de azul con 1 de amarillo').items, [['azul', 2], ['amarillo', 1]]);
  assert.deepEqual(ask.mixFor('mezcla rojo violeta y blanco').items, [['rojo-violeta', 1], ['blanco', 1]]);
  assert.equal(ask.mixFor('¿Cómo hago marrón?').title, 'marrón');
  for (const q of ['¿Qué combina con el azul?', '¿Contrasta el rojo con el verde?', 'mezclo rojo', 'hola']) assert.equal(ask.mixFor(q), null, q);
});

test('asistente: las recetas caben en Mezclar', () => {
  const ids = new Set([...content.wheel.map((c) => c.id), 'blanco', 'negro']);
  for (const r of RECIPES) for (const [id, n] of r.items) assert.ok(ids.has(id) && Number.isInteger(n) && n >= 1 && n <= 10, r.name);
});

test('asistente: las instrucciones llevan datos del círculo y no crecen sin límite', () => {
  assert.match(ask.brief('¿Qué combina con el azul?'), /Azul: primario, frío\. Complementario: naranja/);
  assert.match(ask.brief('¿y si está muy vivo?', '¿Qué combina con el azul?'), /Complementario: naranja/);
  assert.ok(ask.brief('color '.repeat(60)).length < 7000);
});

test('asistente: solo acepta conversaciones bien formadas', () => {
  assert.equal(readMessages({ messages: [user('hola')] }).length, 1);
  assert.equal(readMessages({ messages: Array.from({ length: 21 }, (_, i) => ({ role: i % 2 ? 'assistant' : 'user', content: 'x' })) }).length, 7);
  for (const bad of [null, {}, { messages: [] }, { messages: [user(' ')] }, { messages: [user('x'.repeat(MAX_QUESTION + 1))] }, { messages: [{ role: 'system', content: 'x' }] },
    { messages: [user('a'), user('b')] }, { messages: [user('a'), { role: 'assistant', content: 'b' }] }, { messages: [user('a'), { role: 'system', content: 'b' }, user('c')] }]) assert.equal(readMessages(bad), null);
});

test('asistente: entiende los dos formatos de la IA', () => {
  assert.equal(textOf('{"response":"hola"}'), 'hola');
  assert.equal(textOf('{"choices":[{"delta":{"content":"hola"}}]}'), 'hola');
  for (const none of ['[DONE]', '{mal', '{"choices":[]}']) assert.equal(textOf(none), '');
});

// ---------- el servicio, con una caché y una IA de mentira
function world(run) {
  const store = new Map();
  globalThis.caches = { default: { match: async (r) => store.get(r.url)?.clone(), put: async (r, v) => { store.set(r.url, v); } } };
  return { AI: { run } };
}
const post = (body, headers = {}) => new Request('https://web.example/api/color', { method: 'POST', body: typeof body === 'string' ? body : JSON.stringify(body), headers });
const speak = (...pieces) => async () => new Response(pieces.join('')).body;

test('servicio: envía la mezcla, el texto y el final', async () => {
  const env = world(speak('data: {"response":"Sale ', 'marrón"}\n\ndata: [DONE]\n\n'));
  const response = await onRequestPost({ request: post({ messages: [user('mezclo rojo y verde')] }), env });
  const events = (await response.text()).trim().split('\n').map((row) => JSON.parse(row));
  assert.equal(events[0].mix.name, 'marrón');
  assert.deepEqual(events.slice(1), [{ text: 'Sale marrón' }, { end: true }]);
});

test('servicio: rechaza otras webs, basura y exceso de uso', async () => {
  const env = world(speak('data: [DONE]\n'));
  const send = (body, headers) => onRequestPost({ request: post(body, headers), env });
  const good = { messages: [user('hola')] };
  assert.equal((await send(good, { Origin: 'https://malo.example' })).status, 403);
  assert.equal(onRequestOptions({ request: post('', { Origin: 'https://malo.example' }) }).status, 403);
  assert.equal(onRequestOptions({ request: post('', { Origin: 'https://cromapaint.example' }) }).status, 204);
  assert.equal((await send('{mal')).status, 400);
  assert.equal((await send('x'.repeat(30_000))).status, 400);
  for (let i = 0; i < 6; i++) assert.equal((await send(good, { 'CF-Connecting-IP': '1' })).status, 200);
  const blocked = await send(good, { 'CF-Connecting-IP': '1' });
  assert.deepEqual([blocked.status, await blocked.json()], [429, { error: 'despacio' }]);
  assert.equal((await send(good, { 'CF-Connecting-IP': '2' })).status, 200);
});

test('servicio: distingue el cupo gastado de un fallo', async (t) => {
  t.mock.method(console, 'error', () => {});
  const failing = async (message) => (await onRequestPost({ request: post({ messages: [user('hola')] }), env: world(async () => { throw new Error(message); }) })).json();
  assert.deepEqual(await failing('4006: you have used up your daily free allocation of 10,000 neurons'), { error: 'cupo' });
  assert.deepEqual(await failing('5007: no such model'), { error: 'fallo' });
});

test('servicio: si la primera IA se atasca, contesta la otra', async (t) => {
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const asked = [];
  const env = world(async (model) => { asked.push(model); return asked.length === 1 ? new Promise(() => {}) : speak('data: {"response":"Hola"}\n')(); });
  const waiting = onRequestPost({ request: post({ messages: [user('hola')] }), env });
  while (!asked.length) await new Promise((resolve) => setImmediate(resolve));
  t.mock.timers.tick(7000);
  assert.match(await (await waiting).text(), /Hola/);
  assert.equal(new Set(asked).size, 2);
});
