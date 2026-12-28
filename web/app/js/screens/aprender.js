import { glaze, mix } from '../color.js';
import { el, rich, icon, chip, slider, paintSwatch } from '../ui.js';
import { createWheelView } from '../wheel-view.js';
import { load, save } from '../store.js';

// Primarios de pantalla y de imprenta: aquí se mezclan luz y tinta, no pintura.
const VENN = {
  luz: {
    mode: 'screen', ground: '#000000', ink: '#000', circles: ['#ff0000', '#00ff00', '#0000ff'],
    zones: [['Rojo', '#000'], ['Verde', '#000'], ['Azul', '#fff'], ['Amarillo', '#000'], ['Magenta', '#000'], ['Cian', '#000'], ['Blanco', '#000']],
    label: 'Mezcla de luz. Rojo y verde dan amarillo, rojo y azul dan magenta, verde y azul dan cian; los tres juntos, blanco.',
  },
  tinta: {
    mode: 'multiply', ground: '#ffffff', circles: ['#ffff00', '#00ffff', '#ff00ff'],
    zones: [['Amarillo', '#000'], ['Cian', '#000'], ['Magenta', '#000'], ['Verde', '#000'], ['Rojo', '#000'], ['Azul', '#fff'], ['Casi negro', '#fff']],
    label: 'Mezcla de tinta. Amarillo y cian dan verde, amarillo y magenta dan rojo, cian y magenta dan azul; los tres juntos, casi negro.',
  },
};
// Tres círculos y el centro de cada una de sus siete zonas.
const CENTERS = [[150, 100], [108, 173], [192, 173]];
const SPOTS = [[150, 58], [72, 196], [228, 196], [108, 124], [192, 124], [150, 193], [150, 149]];

function venn({ kind }) {
  const v = VENN[kind];
  const NS = 'http://www.w3.org/2000/svg';
  const node = (name, attrs, parent) => {
    const n = document.createElementNS(NS, name);
    for (const [k, value] of Object.entries(attrs)) n.setAttribute(k, value);
    parent?.append(n);
    return n;
  };
  const root = node('svg', { viewBox: '0 0 300 270', class: 'venn', role: 'img', 'aria-label': v.label, style: `background:${v.ground}` });
  CENTERS.forEach(([cx, cy], i) => node('circle', { cx, cy, r: 75, fill: v.circles[i], style: `mix-blend-mode:${v.mode}` }, root));
  v.zones.forEach(([name, ink], i) => {
    const text = node('text', { x: SPOTS[i][0], y: SPOTS[i][1], fill: ink }, root);
    const words = name.split(' ');
    words.forEach((word, k) => { node('tspan', { x: SPOTS[i][0], dy: k ? 14 : (words.length > 1 ? -3 : 4) }, text).textContent = word; });
  });
  return root;
}

function demos(ctx) {
  // Además de los colores del círculo, blanco y negro, valen las pinturas.
  const color = (id) => ctx.colors.get(id) ?? ctx.content.paints.find((p) => p.id === id);
  return {
    venn,
    swatches: ({ colors }) => el('div', { class: 'chips wrap' }, colors.map((id) => chip(color(id).hex, color(id).name))),

    mix({ a, b }) {
      const [x, y] = [color(a), color(b)];
      const out = el('div', { class: 'demo-result' });
      const text = el('p', { class: 'center', 'aria-live': 'polite' });
      const update = (v) => {
        const hex = mix([{ hex: x.hex, parts: 10 - v }, { hex: y.hex, parts: v }]);
        out.style.background = hex;
        text.textContent = `${10 - v} ${10 - v === 1 ? 'parte' : 'partes'} de ${x.name.toLowerCase()} y ${v} de ${y.name.toLowerCase()}: ${ctx.describe(hex)}`;
      };
      update(3);
      return el('div', {}, out, text,
        el('div', { class: 'mix-ends' }, paintSwatch(x.hex), slider({ value: 3, color: y.hex, label: `De ${x.name} a ${y.name}`, oninput: update }), paintSwatch(y.hex)));
    },

    harmony({ id, color: start }) {
      const harmony = ctx.content.harmonies.find((h) => h.id === id);
      const names = el('div', { class: 'chips' });
      const fill = (i) => names.replaceChildren(...harmony.offsets.map((o) => ctx.content.wheel[ctx.wheel.wrap(i + o)]).map((c) => chip(c.hex, c.name)));
      const view = createWheelView(ctx, { compact: true, onSelect: fill });
      const index = ctx.content.wheel.findIndex((c) => c.id === start);
      view.set(index, harmony, false);
      fill(index);
      return el('div', {}, view.el, el('p', { class: 'center muted', text: `${harmony.name}. Toca o gira el círculo.` }), names);
    },

    layers({ a, b, mode }) {
      const [under, over] = [color(a), color(b)];
      // En seco los grosores van más juntos al principio, que es donde se nota la veladura.
      const steps = [0, 0.25, 0.5, 0.75, 1].map((t, i) => (mode === 'dry'
        ? glaze(under.hex, over.hex, [0, 0.2, 0.5, 1.1, 5][i])
        : mix([{ hex: under.hex, parts: 1 - 0.85 * t }, { hex: over.hex, parts: 0.85 * t }])));
      return el('figure', { class: 'layers' },
        el('div', { role: 'img', 'aria-label': `${over.name} sobre ${under.name} ${mode === 'dry' ? 'seco' : 'fresco'}, de capa fina a gruesa: ${steps.map((s) => ctx.describe(s)).join(', ')}` },
          steps.map((s) => el('span', { style: `background:${s}` }))),
        el('figcaption', { class: 'muted' }, el('span', { text: `Solo ${under.name.toLowerCase()}` }), el('span', { text: `Más ${over.name.toLowerCase()} encima` })));
    },

    contrast({ center, left, right }) {
      const boxes = el('div', { class: 'contrast', role: 'img', 'aria-label': `Dos cuadrados del mismo color sobre fondo ${color(left).name} y ${color(right).name}` },
        [left, right].map((id) => el('div', { style: `--side:${color(id).hex}` }, el('span', { style: `background:${center}` }))));
      const toggle = el('button', { type: 'button', class: 'switch', role: 'switch', 'aria-checked': false }, el('span', { text: 'Quitar los fondos' }), el('i', { 'aria-hidden': 'true' }));
      toggle.addEventListener('click', () => {
        const on = toggle.getAttribute('aria-checked') !== 'true';
        toggle.setAttribute('aria-checked', on);
        boxes.classList.toggle('plain', on);
      });
      return el('div', {}, boxes, toggle);
    },
  };
}

export function createLearn(ctx) {
  const { lessons, glossary } = ctx.content;
  const done = new Set(load('lecciones', []));
  const build = demos(ctx);
  const root = el('section', { class: 'screen learn' });

  function list() {
    const count = lessons.filter((l) => done.has(l.id)).length;
    const levels = [...new Set(lessons.map((l) => l.level))];
    root.replaceChildren(
      el('h1', { class: 'large', text: 'Aprender' }),
      el('div', { class: 'course' }, el('p', { text: `${count} de ${lessons.length} lecciones completadas` }),
        el('progress', { max: lessons.length, value: count, 'aria-label': 'Lecciones completadas' })),
      el('div', { class: 'levels' }, levels.map((level) => el('div', {},
        el('h2', { text: level }),
        el('ul', { class: 'lesson-list' }, lessons.filter((l) => l.level === level).map((l) => el('li', {}, el('a', { href: `#/aprender/${l.id}` },
          el('span', { class: `check${done.has(l.id) ? ' on' : ''}`, role: 'img', 'aria-label': done.has(l.id) ? 'Completada' : 'Sin completar' }, done.has(l.id) && icon('hecho')),
          el('span', {}, el('strong', { text: l.title }), el('span', { class: 'muted', text: `${l.summary} ·\u00a0${l.minutes}\u00a0min` })),
          icon('siguiente')))))))),
      el('details', { class: 'card glossary' },
        el('summary', {}, el('h2', { text: 'Glosario' })),
        el('dl', {}, glossary.map((g) => el('div', {},
          el('dt', {}, el('strong', { text: g.term }), g.also && el('span', { class: 'muted', text: g.also })),
          rich('dd', g.text))))));
  }

  function quiz(lesson) {
    const { q, options, answer, why } = lesson.quiz;
    const feedback = el('div', { class: 'feedback', 'aria-live': 'polite' });
    const buttons = options.map((option, i) => el('button', { type: 'button', class: 'option', onclick: () => reply(i) }, el('span', { text: option }), el('em')));
    const following = lessons[lessons.indexOf(lesson) + 1];
    function reply(i) {
      const right = i === answer;
      buttons.forEach((button, k) => {
        button.disabled = true;
        button.className = `option${k === i ? (right ? ' right' : ' wrong') : ''}`;
        button.lastChild.textContent = k === i ? (right ? 'Correcto' : 'No es esta') : '';
      });
      if (right) {
        done.add(lesson.id);
        save('lecciones', [...done]);
      }
      // La explicación sale siempre: ayuda también al fallar.
      feedback.replaceChildren(
        el('p', {}, el('strong', { text: right ? '¡Muy bien! Lección completada. ' : 'Casi. ' }), why),
        el('button', { type: 'button', class: 'button', text: right ? 'Repetir la pregunta' : 'Intentar otra vez', onclick: reset }));
    }
    function reset() {
      buttons.forEach((button) => { button.disabled = false; button.className = 'option'; button.lastChild.textContent = ''; });
      feedback.replaceChildren();
      buttons[0].focus();
    }
    return el('article', { class: 'card quiz' }, el('small', { class: 'muted', text: 'La pregunta' }), el('h2', { text: q }), buttons, feedback,
      el('a', { class: 'button primary', href: following ? `#/aprender/${following.id}` : '#/aprender', text: following ? 'Siguiente lección' : 'Volver a las lecciones' }));
  }

  function lesson(item) {
    root.replaceChildren(el('div', { class: 'reading' },
      el('p', { class: 'muted', text: `${item.level} · ${item.minutes} min` }),
      el('h1', { class: 'large', text: item.title }),
      item.blocks.map((block) => {
        if (block.text) return rich('p', block.text);
        if (block.tip) return el('aside', { class: 'tip' }, el('strong', { text: 'Consejo' }), rich('p', block.tip));
        return el('div', { class: 'card demo' }, build[block.demo]?.(block));
      }),
      quiz(item)));
  }

  return {
    el: root,
    title: 'Aprender',
    show(id) {
      const item = lessons.find((l) => l.id === id);
      if (item) lesson(item);
      else list();
      return item ? item.title : 'Aprender';
    },
  };
}
