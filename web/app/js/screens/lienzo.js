import { glaze, mix } from '../color.js';
import { el, icon, paintSwatch, chip, choices, pickColor } from '../ui.js';

const W = 480;
const H = 360;
const STEPS = 64;
const SIZES = [{ id: 'fino', name: 'Fino', r: 14 }, { id: 'medio', name: 'Medio', r: 26 }, { id: 'ancho', name: 'Ancho', r: 42 }];

/** Huella del pincel: borde suave y cerdas. Siempre la misma para cada tamaño. */
function makeStamp(radius) {
  let seed = radius * 7919;
  const random = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
  const size = radius * 2 + 1;
  const row = Math.ceil(size / 4) + 2;
  const grain = Array.from({ length: row * row }, random);
  const at = (x, y) => grain[y * row + x];
  // Ruido suavizado: cerdas sin cuadrícula.
  const hairAt = (x, y) => {
    const [i, j] = [Math.floor(x / 4), Math.floor(y / 4)];
    const [u, v] = [x / 4 - i, y / 4 - j];
    return (at(i, j) * (1 - u) + at(i + 1, j) * u) * (1 - v) + (at(i, j + 1) * (1 - u) + at(i + 1, j + 1) * u) * v;
  };
  const data = new Float32Array(size * size);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const d = Math.hypot(x - radius, y - radius) / radius;
    if (d >= 1) continue;
    const hair = hairAt(x, y);
    data[y * size + x] = Math.min((1 - d * d) * 1.6, 1) * (0.15 + 1.1 * hair * hair);
  }
  return { radius, size, data };
}

export function createCanvasMode(ctx) {
  let base = 'rojo';
  let top = 'verde';
  let mode = 'dry';
  let brush = 'medio';
  const hex = (id) => ctx.colors.get(id).hex;
  const stamps = new Map(SIZES.map((s) => [s.id, makeStamp(s.r)]));

  const canvas = el('canvas', { width: W, height: H, class: 'paint-canvas', role: 'img' });
  const context = canvas.getContext('2d');
  const image = context.createImageData(W, H);
  const thickness = new Float32Array(W * H);
  const covered = new Uint8Array(W * H);
  // El color de abajo ocupa el centro, con el borde algo irregular.
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const wobbleX = 4 * Math.sin(y / 17) + 2 * Math.sin(y / 5);
    const wobbleY = 4 * Math.sin(x / 23) + 2 * Math.sin(x / 7);
    covered[y * W + x] = Math.abs(x - W / 2) < W * 0.33 + wobbleX && Math.abs(y - H / 2) < H * 0.33 + wobbleY ? 1 : 0;
  }
  let tables;
  let dirty = null;
  let frame = 0;

  function makeTables() {
    const under = hex(base);
    const over = hex(top);
    const bytes = (color) => [1, 3, 5].map((i) => parseInt(color.slice(i, i + 2), 16));
    const table = (fn) => Array.from({ length: STEPS }, (_, k) => bytes(fn(k / (STEPS - 1))));
    tables = [
      table((t) => mix([{ hex: ctx.content.white, parts: (1 - t) ** 2 }, { hex: over, parts: 1 - (1 - t) ** 2 }])),
      table((t) => (mode === 'dry' ? glaze(under, over, t * t * 5) : mix([{ hex: under, parts: 1 - 0.85 * t }, { hex: over, parts: 0.85 * t }]))),
    ];
  }

  function paint() {
    frame = 0;
    if (!dirty) return;
    const [x0, y0, x1, y1] = dirty;
    dirty = null;
    for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) {
      const i = y * W + x;
      const color = tables[covered[i]][Math.round(thickness[i] * (STEPS - 1))];
      image.data[i * 4] = color[0];
      image.data[i * 4 + 1] = color[1];
      image.data[i * 4 + 2] = color[2];
      image.data[i * 4 + 3] = 255;
    }
    context.putImageData(image, 0, 0, x0, y0, x1 - x0, y1 - y0);
  }
  function touch(x0, y0, x1, y1) {
    if (x1 <= x0 || y1 <= y0) return;
    dirty = dirty ? [Math.min(dirty[0], x0), Math.min(dirty[1], y0), Math.max(dirty[2], x1), Math.max(dirty[3], y1)] : [x0, y0, x1, y1];
    frame ||= requestAnimationFrame(paint);
  }
  const all = () => touch(0, 0, W, H);

  function dab(cx, cy, flow) {
    const { radius, size, data } = stamps.get(brush);
    const left = Math.round(cx) - radius;
    const up = Math.round(cy) - radius;
    const x0 = Math.max(left, 0);
    const y0 = Math.max(up, 0);
    const x1 = Math.min(left + size, W);
    const y1 = Math.min(up + size, H);
    for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) {
      const a = data[(y - up) * size + (x - left)];
      if (!a) continue;
      const i = y * W + x;
      thickness[i] += Math.min(a * flow, 1) * (1 - thickness[i]);
    }
    touch(x0, y0, x1, y1);
  }
  function stroke(from, to, flow = 0.13) {
    const spacing = stamps.get(brush).radius / 5;
    const length = Math.hypot(to[0] - from[0], to[1] - from[1]);
    const count = Math.max(1, Math.round(length / spacing));
    for (let k = 1; k <= count; k++) dab(from[0] + ((to[0] - from[0]) * k) / count, from[1] + ((to[1] - from[1]) * k) / count, flow);
  }
  /** Pincelada de muestra: cruza del blanco al color de abajo. */
  function sample(offset = 0) {
    let previous = null;
    for (let i = 0; i <= 40; i++) {
      const f = i / 40;
      const next = [40 + 400 * f, H * 0.62 + offset - 90 * f + 22 * Math.sin(f * 7)];
      if (previous) stroke(previous, next, 0.16 - 0.09 * f);
      previous = next;
    }
  }

  const where = (event) => {
    const box = canvas.getBoundingClientRect();
    return [((event.clientX - box.left) / box.width) * W, ((event.clientY - box.top) / box.height) * H];
  };
  let pointer = null;
  let previous;
  canvas.addEventListener('pointerdown', (event) => {
    if (event.button !== 0 || pointer !== null) return;
    pointer = event.pointerId;
    canvas.setPointerCapture(pointer);
    previous = where(event);
    dab(...previous, 0.3);
  });
  canvas.addEventListener('pointermove', (event) => {
    if (event.pointerId !== pointer) return;
    const events = event.getCoalescedEvents?.() ?? [];
    for (const e of events.length ? events : [event]) {
      const next = where(e);
      // Los tramos muy cortos se juntan para que la carga no dependa de la velocidad del puntero.
      if (Math.hypot(next[0] - previous[0], next[1] - previous[1]) < 3) continue;
      stroke(previous, next);
      previous = next;
    }
  });
  const end = (event) => { if (event.pointerId === pointer) pointer = null; };
  canvas.addEventListener('pointerup', end);
  canvas.addEventListener('pointercancel', end);

  const who = el('div', { class: 'layer-pair' });
  const note = el('p', { class: 'muted', 'aria-live': 'polite' });
  const compare = el('div', { class: 'compare' });
  let strokes = 0;

  function layerButton(label, id, set) {
    const color = ctx.colors.get(id);
    return el('button', { type: 'button', class: 'layer-button', 'aria-label': `${label}: ${color.name}. Cambiar`, onclick: () => pickColor(ctx, { title: `Color de ${label.toLowerCase()}`, onPick: set }) },
      paintSwatch(color.hex, 'big'), el('span', {}, el('small', { text: label }), el('strong', { text: color.name })));
  }

  function refresh() {
    who.replaceChildren(
      layerButton('Debajo', base, (id) => { base = id; refresh(); }),
      el('button', { type: 'button', class: 'icon-button flat', 'aria-label': 'Intercambiar los colores', onclick: () => { [base, top] = [top, base]; refresh(); } }, icon('cambiar')),
      layerButton('Encima', top, (id) => { top = id; refresh(); }),
    );
    note.textContent = ctx.content.layerIntro[mode];
    canvas.setAttribute('aria-label', `Lienzo para pintar: ${ctx.colors.get(top).name} encima de ${ctx.colors.get(base).name}`);
    makeTables();
    all();
    const order = (a, b) => el('div', { class: 'order' },
      el('h3', { text: `${ctx.colors.get(a).name} y luego ${ctx.colors.get(b).name.toLowerCase()}` }),
      el('div', { class: 'chips' }, [['Capa fina', 0.5], ['Capa gruesa', 2.5]].map(([label, t]) => chip(glaze(hex(a), hex(b), t), label))));
    compare.replaceChildren(order(base, top), order(top, base));
  }

  const tools = el('div', { class: 'tools' },
    choices(SIZES, brush, (id) => { brush = id; }, { label: 'Tamaño del pincel' }),
    el('button', { type: 'button', class: 'button small', text: 'Dar pincelada', onclick: () => sample([-70, 40, -20, 70, 0][strokes++ % 5]) }),
    el('button', { type: 'button', class: 'button small', text: 'Limpiar', onclick: () => { thickness.fill(0); all(); } }));

  const root = el('div', { class: 'canvas-grid' },
    el('article', { class: 'card setup' }, who,
      choices([{ id: 'wet', name: 'Fresco' }, { id: 'dry', name: 'Seco' }], mode, (id) => { mode = id; refresh(); }, { label: 'Estado de la pintura de abajo' }),
      note),
    el('div', { class: 'board' }, canvas, tools),
    el('article', { class: 'card order-card' }, el('h2', { text: 'El orden importa' }), el('p', { class: 'muted', text: 'Los mismos dos colores, con la capa de abajo ya seca.' }), compare));

  refresh();
  sample();
  return { el: root };
}
