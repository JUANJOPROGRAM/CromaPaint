import { inkFor } from '../color.js';
import { BASE_PARTS, STEPS, blend, compare, shift, verdict } from '../compare.js';
import { el, rich, icon, paintSwatch, choices, slider, pickColor } from '../ui.js';
import { load, save } from '../store.js';

const GOALS = [
  { id: 'oscurecer', name: 'Oscurecer', tip: 'El **complementario** cambia un poco el tono y es más fácil de controlar. El **negro** oscurece muy deprisa: añádelo poco a poco.' },
  { id: 'aclarar', name: 'Aclarar', tip: 'El **blanco** da un tono pastel, más frío. Para una luz cálida, como la del sol, añade algo de **amarillo**.' },
  { id: 'apagar', name: 'Apagar', tip: 'Con un color **vecino** la mezcla sigue viva. Con su **contrario** se apaga: así salen grises y marrones naturales.' },
  { id: 'libre', name: 'Libre', tip: 'Elige las cuatro pinturas y compara lo que quieras.' },
];
const amount = (n) => `${String(n).replace('.', ',')} ${n === 1 ? 'parte' : 'partes'}`;
const low = (c) => c.name.toLowerCase();

/** Una bola pintada con el color de partida y con la mezcla en su sombra o en su luz. */
function ball(base, hex) {
  const holder = document.createElement('span');
  const dark = shift(base, hex) <= 0;
  const id = `bola-${ball.count = (ball.count ?? 0) + 1}`;
  // Los colores vienen siempre del motor: '#rrggbb'.
  holder.innerHTML = `<svg viewBox="0 0 100 100" class="ball" aria-hidden="true"><clipPath id="${id}"><circle cx="50" cy="50" r="46"/></clipPath><g clip-path="url(#${id})"><rect width="100" height="100" fill="${dark ? hex : base}"/><circle ${dark ? `cx="38" cy="36" r="44" fill="${base}"` : `cx="35" cy="33" r="22" fill="${hex}"`}/></g></svg>`;
  return holder.firstChild;
}

/** Comparar dos mezclas que parten del mismo color, o de dos distintos en «Libre». */
export function createCompare(ctx) {
  const order = ctx.content.wheel.map((c) => c.id);
  const color = (id) => ctx.colors.get(id);
  /** Lo que propone cada objetivo para ese color. */
  function adds(goal, base) {
    const at = order.indexOf(base);
    const opposite = at < 0 ? 'azul' : order[(at + 6) % 12];
    if (goal === 'aclarar') return ['blanco', base === 'amarillo' ? 'amarillo-naranja' : 'amarillo'];
    if (goal === 'apagar') return [opposite, at < 0 ? 'rojo' : order[(at + 1) % 12]];
    return [opposite, 'negro'];
  }
  const start = { goal: 'oscurecer', bases: ['rojo', 'rojo'], adds: ['verde', 'negro'], parts: 5, same: false };
  const saved = load('comparar');
  const pair = (v) => Array.isArray(v) && v.length === 2 && v.every((id) => ctx.colors.has(id));
  const good = saved && GOALS.some((g) => g.id === saved.goal) && pair(saved.bases) && pair(saved.adds) && Number.isInteger(saved.parts) && saved.parts >= 0 && saved.parts <= 10;
  const state = good ? { ...saved, same: saved.same === true } : start;

  const sample = el('div', { class: 'versus' });
  const pickers = el('div', { class: 'versus-pick' });
  const count = el('span', { class: 'muted' });
  const range = slider({ value: state.parts, label: 'Cuánto añades', oninput: (v) => { state.parts = v; update(); } });
  const mode = choices([{ id: 'cantidad', name: 'Misma cantidad' }, { id: 'claridad', name: 'Misma claridad' }], state.same ? 'claridad' : 'cantidad', (id) => { state.same = id === 'claridad'; update(); }, { label: 'Cómo comparar' });
  const note = el('p', { class: 'muted small' });
  const story = el('div', { class: 'story', 'aria-live': 'polite' });
  const ladders = el('div', { class: 'ladders' });
  const balls = el('div', { class: 'balls' });

  function button(role, id, title, taken, onPick) {
    return el('button', { type: 'button', class: 'row-button', 'aria-label': `${role}: ${color(id).name}. Cambiar`, onclick: () => pickColor(ctx, { title, taken, onPick }) },
      paintSwatch(color(id).hex, 'big'),
      el('span', { class: 'pick-text' }, el('small', { class: 'muted', text: role }), el('span', { text: color(id).name })),
      icon('cambiar'));
  }

  function build() {
    const free = state.goal === 'libre';
    const setBase = (side) => (id) => {
      if (free) state.bases[side] = id;
      else { state.bases = [id, id]; state.adds = adds(state.goal, id); }
      build();
    };
    const setAdd = (side) => (id) => { state.adds[side] = id; build(); };
    const base = (side) => button(free ? `Mezcla ${side + 1}` : 'Color de partida', state.bases[side], 'Color de partida', free ? [state.adds[side]] : ['blanco', 'negro'], setBase(side));
    const add = (side) => button(free ? 'Con' : 'Mezclado con', state.adds[side], 'Qué le añades', [state.bases[side]], setAdd(side));
    pickers.classList.toggle('free', free);
    pickers.replaceChildren(base(0), ...(free ? [base(1)] : []), add(0), add(1));
    update();
  }

  function update() {
    save('comparar', state);
    const free = state.goal === 'libre';
    const sides = [0, 1].map((i) => ({ base: color(state.bases[i]).hex, add: color(state.adds[i]).hex, name: low(color(state.adds[i])), baseName: low(color(state.bases[i])) }));
    compare(sides, state.parts, state.same).forEach((r, i) => Object.assign(sides[i], r));
    count.textContent = amount(state.parts);
    range.setAttribute('aria-valuetext', amount(state.parts));
    const from = free ? 'cada color de partida' : sides[0].baseName;
    note.textContent = state.same
      ? `Por cada ${BASE_PARTS} partes de ${from}: ${amount(sides[0].parts)} de ${sides[0].name} y ${amount(sides[1].parts)} de ${sides[1].name}.`
      : `Por cada ${BASE_PARTS} partes de ${from}.`;

    const block = (hex, top, bottom, cls = '') => el('div', { class: `versus-block ${cls}`, style: `background:${hex};color:${inkFor(hex)}` }, el('small', { text: top }), bottom && el('strong', { text: bottom }));
    sample.replaceChildren(
      ...(free ? sides : sides.slice(0, 1)).map((s) => block(s.base, `Solo ${s.baseName}`, '', free ? 'base' : 'base wide')),
      ...sides.map((s) => block(s.hex, `Con ${s.name}`, ctx.describe(s.hex))));

    story.replaceChildren(...verdict(ctx.wheel, state.goal, sides, state.parts, state.same).map((line) => rich('p', line)),
      rich('p', GOALS.find((g) => g.id === state.goal).tip, { class: 'tip' }));

    const focused = [...ladders.querySelectorAll('button')].indexOf(document.activeElement);
    ladders.replaceChildren(
      el('p', { class: 'muted', text: `Con ${sides[0].name}` }),
      el('div', { class: 'ladder' }, STEPS.map((n) => el('button', {
        type: 'button', 'aria-pressed': n === state.parts, 'aria-label': `Añadir ${amount(n)}`,
        onclick: () => { state.parts = n; range.value = n; range.dispatchEvent(new Event('input')); },
      }, ...sides.map((s) => el('span', { style: `background:${blend(s.base, s.add, n)}` })), el('small', { text: String(n) })))),
      el('p', { class: 'muted', text: `Con ${sides[1].name}` }));
    if (focused >= 0) ladders.querySelectorAll('button')[focused].focus();

    balls.replaceChildren(...sides.map((s) => el('figure', {}, ball(s.base, s.hex), el('figcaption', { text: `Con ${s.name}` }))));
  }

  const goals = choices(GOALS, state.goal, (id) => {
    state.goal = id;
    if (id !== 'libre') {
      const at = order.includes(state.bases[0]) ? state.bases[0] : 'rojo';
      state.bases = [at, at];
      state.adds = adds(id, at);
    }
    build();
  }, { label: 'Qué quieres comparar', cls: 'segmented goals' });

  const root = el('div', { class: 'cols' },
    el('div', { class: 'col-touch' },
      el('article', { class: 'card' }, goals, sample, pickers),
      el('article', { class: 'card' }, el('div', { class: 'paint-title' }, el('span', { text: 'Cuánto añades' }), count), range, mode, note)),
    el('div', { class: 'col-text' },
      el('article', { class: 'card' }, el('h2', { text: 'Qué cambia' }), story),
      el('article', { class: 'card' }, el('h2', { text: 'Así queda en una bola' }), balls),
      el('article', { class: 'card' }, el('h2', { text: 'De menos a más' }), el('p', { class: 'muted', text: 'Las dos mezclas con la misma cantidad. Toca una para verla arriba.' }), ladders)));
  build();
  return { el: root };
}
