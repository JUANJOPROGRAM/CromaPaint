import { bytesToHex, glaze } from '../color.js';
import { H, W, WetCanvas } from '../wet.js';
import { el, icon, paintSwatch, chip, choices, pickColor } from '../ui.js';

const SIZES = [{ id: 'fino', name: 'Fino' }, { id: 'medio', name: 'Medio' }, { id: 'ancho', name: 'Ancho' }];
const FORCES = [{ id: 'suave', name: 'Suave' }, { id: 'media', name: 'Media' }, { id: 'fuerte', name: 'Fuerte' }];
const indexIn = (list, id) => list.findIndex((o) => o.id === id);

export function createCanvasMode(ctx) {
  let base = 'rojo';
  let top = 'verde';
  let mode = 'wet';
  let brush = 1;
  let pressure = 1;
  let clean = false;
  const hex = (id) => ctx.colors.get(id).hex;
  const paintbox = new WetCanvas();

  const canvas = el('canvas', { width: W, height: H, class: 'paint-canvas', role: 'img' });
  const context = canvas.getContext('2d');
  const image = context.createImageData(W, H);
  let dirty = null;
  let frame = 0;

  function paint() {
    frame = 0;
    if (!dirty) return;
    const [x0, y0, x1, y1] = dirty;
    dirty = null;
    for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) {
      const i = y * W + x;
      paintbox.color(i, image.data, i * 4);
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

  /** Dice qué ha salido donde acabas de pintar. */
  const read = el('p', { class: 'readout', 'aria-live': 'polite' });
  function tell(x, y) {
    const spot = paintbox.look(x, y);
    if (!spot) return;
    const color = bytesToHex(...spot.rgb);
    const [under, over] = [base, top].map((id) => ctx.colors.get(id).name.toLowerCase());
    let what;
    if (mode === 'wet') {
      const part = Math.round(spot.share * 100);
      what = spot.film < 0.08 ? 'Aquí casi no hay pintura' : `${100 - part} % de ${under} y ${part} % de ${over}`;
    } else if (spot.coat < 0.02) what = 'Aquí no has pintado';
    else what = `Capa ${spot.coat < 0.15 ? 'muy fina' : spot.coat < 0.45 ? 'fina' : spot.coat < 1.2 ? 'media' : 'gruesa'} de ${over}${spot.onBase ? ` sobre ${under}` : ''}`;
    read.replaceChildren(paintSwatch(color, 'big'), el('span', {}, el('strong', { text: ctx.describe(color) }), el('small', { class: 'muted', text: what })));
  }
  /** Pincelada de muestra. */
  function sample(offset = 0) {
    paintbox.sample(offset, brush, pressure, clean);
    all();
    tell(W / 2, H * 0.62 + offset - 45 + 22 * Math.sin(3.5));
  }

  const where = (event) => {
    const box = canvas.getBoundingClientRect();
    return [((event.clientX - box.left) / box.width) * W, ((event.clientY - box.top) / box.height) * H];
  };
  /** Solo los lápices dicen cuánto se aprieta; con el dedo o el ratón manda «Presión». */
  const force = (event) => (event.pointerType === 'pen' && event.pressure ? 0.3 + 1.4 * event.pressure : 1);
  let pointer = null;
  let previous;
  canvas.addEventListener('pointerdown', (event) => {
    if (event.button !== 0 || pointer !== null) return;
    pointer = event.pointerId;
    canvas.setPointerCapture(pointer);
    previous = where(event);
    paintbox.begin(brush, pressure, clean);
    touch(...paintbox.dab(...previous, force(event)));
  });
  canvas.addEventListener('pointermove', (event) => {
    if (event.pointerId !== pointer) return;
    const events = event.getCoalescedEvents?.() ?? [];
    for (const e of events.length ? events : [event]) {
      const next = where(e);
      // Los tramos muy cortos se juntan para que la carga no dependa de la velocidad del puntero.
      if (Math.hypot(next[0] - previous[0], next[1] - previous[1]) < 3) continue;
      touch(...paintbox.stroke(...previous, ...next, force(e)));
      previous = next;
    }
  });
  const end = (event) => { if (event.pointerId !== pointer) return; pointer = null; tell(...previous); };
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
    paintbox.setColors(hex(base), hex(top), ctx.content.white);
    all();
    const order = (a, b) => el('div', { class: 'order' },
      el('h3', { text: `${ctx.colors.get(a).name} y luego ${ctx.colors.get(b).name.toLowerCase()}` }),
      el('div', { class: 'chips' }, [['Capa fina', 0.5], ['Capa gruesa', 2.5]].map(([label, t]) => chip(glaze(hex(a), hex(b), t), label))));
    compare.replaceChildren(order(base, top), order(top, base));
  }

  const load = choices([{ id: 'pintura', name: 'Con pintura' }, { id: 'limpio', name: 'Solo mezclar' }], 'pintura', (id) => { clean = id === 'limpio'; }, { label: 'Qué lleva el pincel' });
  const loadRow = el('div', { class: 'tool-row' }, el('span', { class: 'muted', text: 'El pincel va' }), load);
  const row = (label, group) => el('div', { class: 'tool-row' }, el('span', { class: 'muted', text: label }), group);
  const tools = el('div', { class: 'tools' },
    row('Tamaño', choices(SIZES, SIZES[brush].id, (id) => { brush = indexIn(SIZES, id); }, { label: 'Tamaño del pincel' })),
    row('Presión', choices(FORCES, FORCES[pressure].id, (id) => { pressure = indexIn(FORCES, id); }, { label: 'Presión del pincel' })),
    loadRow,
    el('button', { type: 'button', class: 'button small', text: 'Dar pincelada', onclick: () => sample([-70, 40, -20, 70, 0][strokes++ % 5]) }),
    el('button', { type: 'button', class: 'button small', text: 'Limpiar', onclick: () => { paintbox.clear(); read.replaceChildren(el('span', { class: 'muted', text: 'Pinta y te digo qué color sale.' })); all(); } }));

  function setMode(id) {
    mode = id;
    paintbox.wet = id === 'wet';
    // En seco no hay nada que remover: el pincel siempre lleva pintura.
    loadRow.hidden = id !== 'wet';
    if (id !== 'wet') { clean = false; load.set('pintura'); }
    paintbox.clear();
    refresh();
    sample();
  }

  const root = el('div', { class: 'canvas-grid' },
    el('article', { class: 'card setup' }, who,
      choices([{ id: 'wet', name: 'Fresco' }, { id: 'dry', name: 'Seco' }], mode, setMode, { label: 'Estado de la pintura de abajo' }),
      note),
    el('div', { class: 'board' }, canvas, read, tools),
    el('article', { class: 'card order-card' }, el('h2', { text: 'El orden importa' }), el('p', { class: 'muted', text: 'Los mismos dos colores, con la capa de abajo ya seca.' }), compare));

  setMode(mode);
  return { el: root };
}
