import { difference, hexToLab, mix } from '../color.js';
import { el, rich, icon, paintSwatch, choices, slider, pickColor } from '../ui.js';
import { load, save } from '../store.js';
import { createCanvasMode } from './lienzo.js';
import { createCompare } from './comparar.js';

const RATIOS = [[6, 1], [4, 1], [2, 1], [1, 1], [1, 2], [1, 4], [1, 6]];
const PRIMARIES = ['amarillo', 'rojo', 'azul'];
const parts = (n) => `${n} ${n === 1 ? 'parte' : 'partes'}`;

/** Frases de «Qué está pasando». */
function explain(ctx, used, result) {
  if (!used.length) return ['No hay pintura en la mezcla. **Sube la cantidad** de algún color.'];
  const name = (p) => ctx.colors.get(p.id).name.toLowerCase();
  if (used.length === 1) return [`Solo hay **${name(used[0])}**. Sube otro color para ver qué pasa.`];
  const order = ctx.content.wheel.map((c) => c.id);
  const hues = used.filter((p) => order.includes(p.id));
  const gaps = hues.flatMap((a, i) => hues.slice(i + 1).map((b) => ({ a, b, gap: ctx.wheel.gap(order.indexOf(a.id), order.indexOf(b.id)) })));
  const lines = [];
  const opposite = gaps.find((g) => g.gap === 6);
  if (PRIMARIES.every((id) => used.some((p) => p.id === id))) lines.push('Están los **tres primarios** juntos: se anulan entre sí y aparece un **marrón**.');
  else if (opposite) lines.push(`**${ctx.colors.get(opposite.a.id).name}** y **${name(opposite.b)}** son complementarios: **se apagan**. Así salen marrones y grises.`);
  else if (used.length === 2 && used.every((p) => PRIMARIES.includes(p.id))) lines.push('Son dos **primarios**: juntos dan un **secundario**.');
  else if (hues.length > 1 && gaps.every((g) => g.gap <= 2)) lines.push('Son **análogos**, vecinos en el círculo: la mezcla **sigue limpia**.');
  else if (hues.length > 1 && gaps.some((g) => g.gap === 5)) lines.push('Hay dos colores **casi opuestos**: la mezcla pierde bastante intensidad.');
  else if (hues.length > 1) lines.push('Son colores separados en el círculo: sale un color intermedio, algo menos vivo.');
  if (used.some((p) => p.id === 'blanco')) lines.push('El **blanco** aclara y también quita un poco de viveza.');
  if (used.some((p) => p.id === 'negro')) lines.push('El **negro** oscurece y apaga el color.');
  const most = used.reduce((a, b) => (b.parts > a.parts ? b : a));
  const distance = (p) => difference(ctx.colors.get(p.id).hex, result);
  const closest = used.reduce((a, b) => (distance(b) < distance(a) ? b : a));
  const light = (p) => hexToLab(ctx.colors.get(p.id).hex)[0];
  if (closest.parts < most.parts && light(closest) < light(most)) lines.push(`Aunque hay menos **${name(closest)}**, se impone: los colores oscuros dominan.`);
  else if (used.every((p) => p === most || p.parts < most.parts)) lines.push(`Manda el **${name(most)}**: es el que más partes tiene.`);
  // Si el resultado no se parece claramente a ninguno, decirlo solo confundiría.
  else if (distance(closest) < 0.55 * Math.max(...used.map(distance))) lines.push(`Con partes iguales, el **${name(closest)}** pesa más.`);
  return lines;
}

export function createMix(ctx) {
  const valid = (list) => Array.isArray(list) && list.length >= 2 && list.length <= 4 && list.every((p) => ctx.colors.has(p.id));
  const saved = load('mezcla');
  let paints = valid(saved) ? saved : [{ id: 'amarillo', parts: 1 }, { id: 'azul', parts: 1 }];
  let mode = 'paleta';

  const blob = el('div', { class: 'blob', 'aria-hidden': 'true' });
  const resultName = el('strong');
  const result = el('p', { class: 'result-name', 'aria-live': 'polite', 'aria-atomic': 'true' }, el('span', { text: 'Sale ' }), resultName);
  const bar = el('div', { class: 'ratio-bar', role: 'img' });
  const rows = el('ul', { class: 'paints' });
  const add = el('button', { type: 'button', class: 'button', onclick: () => pickColor(ctx, {
    title: 'Añadir color', taken: paints.map((p) => p.id),
    onPick: (id) => { paints.push({ id, parts: 1 }); build(); },
  }) }, icon('mas'), 'Añadir color');
  const story = el('div', { class: 'story' });
  const strip = el('article', { class: 'card' });

  function buildRows() {
    rows.replaceChildren(...paints.map((paint) => {
      const color = ctx.colors.get(paint.id);
      const count = el('span', { class: 'muted', text: parts(paint.parts) });
      const range = slider({
        value: paint.parts, color: color.hex, label: `Cantidad de ${color.name}`,
        oninput: (v) => { paint.parts = v; count.textContent = parts(v); range.setAttribute('aria-valuetext', parts(v)); update(); },
      });
      range.setAttribute('aria-valuetext', parts(paint.parts));
      return el('li', { class: 'paint' },
        paintSwatch(color.hex, 'big'),
        el('div', { class: 'paint-main' }, el('div', { class: 'paint-title' }, el('span', { text: color.name }), count), range),
        el('button', {
          type: 'button', class: 'icon-button flat', 'aria-label': `Quitar ${color.name}`, disabled: paints.length <= 2,
          onclick: () => { paints = paints.filter((p) => p !== paint); build(); },
        }, icon('quitar')));
    }));
    add.hidden = paints.length >= 4;
  }

  function update() {
    save('mezcla', paints);
    const used = paints.filter((p) => p.parts > 0);
    const hex = mix(used.map((p) => ({ hex: ctx.colors.get(p.id).hex, parts: p.parts })));
    blob.style.background = used.length ? hex : 'transparent';
    blob.classList.toggle('empty', !used.length);
    resultName.textContent = used.length ? ctx.describe(hex) : 'nada todavía';
    bar.replaceChildren(...used.map((p) => el('span', { style: `flex:${p.parts};background:${ctx.colors.get(p.id).hex}` })));
    bar.setAttribute('aria-label', `Proporción: ${used.map((p) => `${parts(p.parts)} de ${ctx.colors.get(p.id).name}`).join(', ') || 'sin pintura'}`);
    story.replaceChildren(...explain(ctx, used, hex).map((line) => rich('p', line)));
    updateStrip();
  }

  function updateStrip() {
    strip.hidden = paints.length !== 2;
    if (strip.hidden) return;
    const [a, b] = paints.map((p) => ctx.colors.get(p.id));
    const focused = [...strip.querySelectorAll('.strip button')].indexOf(document.activeElement);
    strip.replaceChildren(
      el('h2', { text: 'Si cambias la cantidad' }),
      el('div', { class: 'strip' }, RATIOS.map(([x, y]) => el('button', {
        type: 'button', style: `--c:${mix([{ hex: a.hex, parts: x }, { hex: b.hex, parts: y }])}`,
        'aria-label': `${parts(x)} de ${a.name} y ${parts(y)} de ${b.name}`,
        'aria-pressed': paints[0].parts * y === paints[1].parts * x,
        onclick: () => { paints[0].parts = x; paints[1].parts = y; buildRows(); update(); },
      }, el('span'), el('small', { text: `${x}·${y}` })))),
      el('div', { class: 'strip-ends muted' }, el('span', { text: `Más ${a.name.toLowerCase()}` }), el('span', { text: `Más ${b.name.toLowerCase()}` })),
    );
    if (focused >= 0) strip.querySelectorAll('.strip button')[focused].focus();
  }

  function build() {
    buildRows();
    update();
  }

  const presets = el('article', { class: 'card' },
    el('h2', { text: 'Prueba esto' }),
    el('div', { class: 'presets' }, ctx.content.mixPresets.map((preset) => el('button', {
      type: 'button',
      onclick: () => {
        paints = preset.items.map(([id, n]) => ({ id, parts: n }));
        build();
        window.scrollTo({ top: 0, behavior: ctx.smooth() });
      },
    },
    el('span', { class: 'dots' }, preset.items.map(([id]) => paintSwatch(ctx.colors.get(id).hex))),
    el('strong', { text: preset.name }),
    el('span', { class: 'muted', text: preset.text })))));

  const palette = el('div', { class: 'cols' },
    el('div', { class: 'col-touch' },
      el('article', { class: 'card stage' }, blob, result, bar),
      el('article', { class: 'card' }, rows, add)),
    el('div', { class: 'col-text' },
      el('article', { class: 'card' }, el('h2', { text: 'Qué está pasando' }), story),
      strip, presets));

  let canvas;
  let versus;
  const holder = el('div');
  const tabs = choices([{ id: 'paleta', name: 'En la paleta' }, { id: 'lienzo', name: 'En el lienzo' }, { id: 'comparar', name: 'Comparar' }], mode, (id) => { mode = id; apply(); }, { label: 'Dónde mezclar' });

  function apply() {
    if (mode === 'lienzo') canvas ??= createCanvasMode(ctx);
    if (mode === 'comparar') versus ??= createCompare(ctx);
    holder.replaceChildren(mode === 'paleta' ? palette : mode === 'lienzo' ? canvas.el : versus.el);
  }

  const root = el('section', { class: 'screen' }, el('h1', { class: 'large', text: 'Mezclar' }), tabs, holder);
  build();
  apply();

  return {
    el: root,
    title: 'Mezclar',
    show() {
      const incoming = ctx.takeMix();
      if (!incoming) return;
      paints = incoming.slice(0, 4).map(([id, n]) => ({ id, parts: n }));
      if (paints.length < 2) paints.push({ id: 'blanco', parts: 1 });
      mode = 'paleta';
      tabs.set(mode);
      build();
      apply();
    },
  };
}
