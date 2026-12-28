import { mix } from './color.js';
import { Spring, applyGlass, reducedMotion } from './liquid-glass.js';
import { el } from './ui.js';

const NS = 'http://www.w3.org/2000/svg';
const svg = (name, attrs = {}, parent) => {
  const node = document.createElementNS(NS, name);
  for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, v);
  parent?.append(node);
  return node;
};
const RINGS = [[99, 75], [75, 61.5], [61.5, 50], [50, 39]];
const MARK = 87;
const point = (r, turn) => {
  const a = ((turn * 30 - 90) * Math.PI) / 180;
  return [r * Math.cos(a), r * Math.sin(a)];
};
const xy = (r, turn) => point(r, turn).map((v) => v.toFixed(2)).join(' ');
const sector = (outer, inner, i) => {
  const gap = 0.022;
  return `M${xy(outer, i - 0.5 + gap * 0.6)}A${outer} ${outer} 0 0 1 ${xy(outer, i + 0.5 - gap * 0.6)}L${xy(inner, i + 0.5 - gap)}A${inner} ${inner} 0 0 0 ${xy(inner, i - 0.5 + gap)}Z`;
};

let wheels = 0;
let ringColors;
/** Cada porción: puro, con blanco, apagado con su complementario y con negro. */
function colorsFor(ctx) {
  const { wheel: list, white, black } = ctx.content;
  return (ringColors ??= list.map((c, i) => [
    c.hex,
    mix([{ hex: c.hex, parts: 1 }, { hex: white, parts: 2 }]),
    mix([{ hex: c.hex, parts: 2 }, { hex: list[(i + 6) % 12].hex, parts: 1 }]),
    mix([{ hex: c.hex, parts: 3 }, { hex: black, parts: 1 }]),
  ]));
}

/** Círculo cromático. onSelect(índice) avisa de lo que elige la persona. */
export function createWheelView(ctx, { compact = false, onSelect = () => {} } = {}) {
  const colors = colorsFor(ctx);
  const root = el('div', { class: `wheel${compact ? ' compact' : ''}`, tabindex: 0, role: 'slider', 'aria-label': 'Círculo cromático', 'aria-valuemin': 1, 'aria-valuemax': 12 });
  const picture = svg('svg', { viewBox: '-102 -102 204 204', 'aria-hidden': 'true' }, root);
  const sectors = colors.map((rings, i) => {
    const group = svg('g', { class: 'slice' }, picture);
    rings.forEach((fill, r) => svg('path', { d: sector(...RINGS[r], i), fill }, group));
    return group;
  });
  // Bajo la etiqueta central la figura se atenúa para que no tache el nombre.
  const maskId = `centro-${++wheels}`;
  const mask = svg('mask', { id: maskId, maskUnits: 'userSpaceOnUse', x: -102, y: -102, width: 204, height: 204 }, picture);
  svg('rect', { x: -102, y: -102, width: 204, height: 204, fill: '#fff' }, mask);
  svg('circle', { r: 38, fill: '#404040' }, mask);
  const figure = svg('g', { class: 'figure', mask: compact ? 'none' : `url(#${maskId})` }, picture);
  const under = svg('path', { class: 'figure-shadow' }, figure);
  const line = svg('path', { class: 'figure-line' }, figure);
  let marks = [];
  const label = compact ? null : el('div', { class: 'wheel-label', 'aria-hidden': 'true' }, el('strong'), el('span'));
  if (label) {
    root.append(label);
    applyGlass(label, { edge: 24, bend: 34 });
  }

  let index = 0;
  let harmony = ctx.content.harmonies[0];
  const turn = new Spring(0);
  let target = 0;
  let frame = 0;
  let last = 0;
  let dragging = false;

  function draw() {
    const at = turn.value;
    const offsets = harmony.offsets;
    let path;
    if (harmony.id === 'monocromatico') path = `M${xy(45, at)}L${xy(MARK, at)}`;
    else if (harmony.id === 'analogos') path = `M${xy(MARK, at - 1)}A${MARK} ${MARK} 0 0 1 ${xy(MARK, at + 1)}`;
    else path = `M${offsets.map((o) => xy(MARK, at + o)).join('L')}${offsets.length > 2 ? 'Z' : ''}`;
    line.setAttribute('d', path);
    under.setAttribute('d', path);
    marks.forEach((mark, k) => {
      const [x, y] = point(MARK, at + offsets[k]);
      mark.setAttribute('cx', x.toFixed(2));
      mark.setAttribute('cy', y.toFixed(2));
      mark.setAttribute('fill', ctx.content.wheel[ctx.wheel.wrap(Math.round(at + offsets[k]))].hex);
    });
  }
  function tick(now) {
    const seconds = last ? (now - last) / 1000 : 0.016;
    last = now;
    let done = true;
    if (reducedMotion()) turn.value = target;
    else done = turn.step(target, seconds, dragging ? 900 : 240, dragging ? 0.95 : 0.75);
    draw();
    frame = done ? 0 : requestAnimationFrame(tick);
    if (done) last = 0;
  }
  const run = () => { frame ||= requestAnimationFrame(tick); };

  function paint() {
    const on = new Set(harmony.offsets.map((o) => ctx.wheel.wrap(index + o)));
    sectors.forEach((s, i) => s.classList.toggle('dim', !on.has(i)));
    const color = ctx.content.wheel[index];
    root.setAttribute('aria-valuenow', index + 1);
    root.setAttribute('aria-valuetext', `${color.name}. ${harmony.name}: ${[...on].map((i) => ctx.content.wheel[i].name).join(', ')}`);
    if (label) {
      label.children[0].textContent = color.name;
      label.children[1].textContent = color.temp;
    }
  }

  /** Lleva la figura por el camino más corto. */
  function aim(pos) {
    target = pos + 12 * Math.round((turn.value - pos) / 12);
    run();
  }

  function set(next, nextHarmony = harmony, animate = true) {
    if (nextHarmony !== harmony || !marks.length) {
      harmony = nextHarmony;
      marks.forEach((m) => m.remove());
      marks = harmony.offsets.map((_, k) => svg('circle', { r: k === 0 ? 8 : 6, class: 'mark' }, figure));
    }
    index = next;
    paint();
    if (!animate) { turn.value = target = index; turn.velocity = 0; }
    else aim(index);
    draw();
  }

  const choose = (i) => {
    const next = ctx.wheel.wrap(i);
    const changed = next !== index;
    index = next;
    paint();
    aim(index);
    if (changed) onSelect(index);
  };

  const turnAt = (event) => {
    const box = picture.getBoundingClientRect();
    const x = event.clientX - box.left - box.width / 2;
    const y = event.clientY - box.top - box.height / 2;
    return { pos: (Math.atan2(y, x) * 180) / Math.PI / 30 + 3, radius: (Math.hypot(x, y) / box.width) * 204 };
  };
  let press = null;
  root.addEventListener('pointerdown', (event) => {
    const { pos, radius } = turnAt(event);
    if (event.button !== 0 || press || radius > 104 || radius < 37) return;
    press = { id: event.pointerId, x: event.clientX, y: event.clientY, pos };
    root.setPointerCapture(event.pointerId);
  });
  root.addEventListener('pointermove', (event) => {
    if (event.pointerId !== press?.id) return;
    if (!dragging && Math.hypot(event.clientX - press.x, event.clientY - press.y) < 8) return;
    dragging = true;
    const { pos } = turnAt(event);
    aim(pos);
    const near = ctx.wheel.wrap(Math.round(pos));
    if (near !== index) {
      index = near;
      paint();
      onSelect(index);
    }
  });
  const end = (event) => {
    if (event.pointerId !== press?.id) return;
    const tapped = !dragging && event.type === 'pointerup';
    dragging = false;
    const pos = press.pos;
    press = null;
    if (tapped) choose(Math.round(pos));
    else aim(index);
  };
  root.addEventListener('pointerup', end);
  root.addEventListener('pointercancel', end);
  root.addEventListener('keydown', (event) => {
    const move = { ArrowRight: 1, ArrowUp: 1, ArrowLeft: -1, ArrowDown: -1 }[event.key];
    if (!move) return;
    event.preventDefault();
    choose(index + move);
  });

  return { el: root, set };
}
