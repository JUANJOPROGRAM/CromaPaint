import { mix } from '../color.js';
import { el, rich, chip, choices, paintSwatch } from '../ui.js';
import { createWheelView } from '../wheel-view.js';

/** Colores de la armonía; la monocromática se completa con blanco y negro. */
function harmonyColors(ctx, harmony) {
  const { wheel, white, black } = ctx.content;
  const base = wheel[ctx.color];
  if (harmony.id === 'monocromatico') {
    return {
      shown: [
        { name: base.name, hex: base.hex },
        { name: `${base.name} con blanco`, hex: mix([{ hex: base.hex, parts: 1 }, { hex: white, parts: 2 }]) },
        { name: `${base.name} con negro`, hex: mix([{ hex: base.hex, parts: 3 }, { hex: black, parts: 1 }]) },
      ],
      items: [[base.id, 3], ['blanco', 2], ['negro', 1]],
    };
  }
  const list = harmony.offsets.map((o) => wheel[ctx.wheel.wrap(ctx.color + o)]);
  return { shown: list, items: list.map((c) => [c.id, 1]) };
}

export function createCircle(ctx) {
  const view = createWheelView(ctx, { onSelect: (i) => { ctx.setColor(i); render(); } });
  const harmonies = ctx.content.harmonies;
  const current = () => harmonies.find((h) => h.id === ctx.harmony) ?? harmonies[0];
  const picker = choices(harmonies, current().id, (id) => { ctx.setHarmony(id); view.set(ctx.color, current()); render(); }, { label: 'Armonía', cls: 'pills' });
  const card = el('article', { class: 'card' });
  const sheet = el('article', { class: 'card' });

  const fact = (title, value) => el('div', {}, el('dt', { text: title }), el('dd', { text: value }));
  const say = (title, text, extra) => el('div', { class: 'say' }, el('div', {}, el('h3', { text: title }), rich('p', text)), extra);

  function render() {
    const harmony = current();
    const { shown, items } = harmonyColors(ctx, harmony);
    const mixed = mix(items.map(([id, parts]) => ({ hex: ctx.colors.get(id).hex, parts })));
    card.replaceChildren(
      el('header', { class: 'card-head' }, el('h2', { text: harmony.name }), el('span', { class: 'tag', text: harmony.level })),
      el('p', { class: 'muted' }, harmony.short, el('br'), `Ángulo en el círculo: ${harmony.angle}`),
      el('div', { class: 'chips' }, shown.map((c) => chip(c.hex, c.name))),
      say('Juntos', harmony.see),
      say('Mezclados', harmony.mixed, el('figure', { class: 'result-mini' }, paintSwatch(mixed, 'big'), el('figcaption', { text: ctx.describe(mixed) }))),
      say('Consejo', harmony.use),
      el('button', { type: 'button', class: 'button primary', text: 'Mezclar estos colores', onclick: () => ctx.mixWith(items) }),
    );
    const color = ctx.content.wheel[ctx.color];
    const opposite = ctx.content.wheel[(ctx.color + 6) % 12];
    sheet.replaceChildren(
      el('header', { class: 'card-head' }, paintSwatch(color.hex), el('h2', { text: color.name })),
      el('dl', { class: 'facts' }, fact('Tipo', color.kind), fact('Temperatura', color.temp)),
      el('h3', { text: 'Cómo se consigue' }),
      el('p', { text: color.made }),
      el('h3', { text: 'Su complementario' }),
      el('button', {
        type: 'button', class: 'row-button', 'aria-label': `Elegir ${opposite.name}, el complementario`,
        onclick: () => { ctx.setColor((ctx.color + 6) % 12); view.set(ctx.color); render(); },
      }, paintSwatch(opposite.hex), el('span', { text: opposite.name })),
    );
  }

  const root = el('section', { class: 'screen' },
    el('h1', { class: 'large', text: 'Círculo' }),
    el('p', { class: 'lead', text: 'Gira el círculo o toca un color.' }),
    el('div', { class: 'cols' },
      el('div', { class: 'col-touch' }, view.el, picker),
      el('div', { class: 'col-text' }, card, sheet)));

  return {
    el: root,
    title: 'Círculo',
    show() {
      view.set(ctx.color, current(), false);
      picker.set(current().id);
      render();
      // La armonía activa, a la vista dentro del selector.
      const chosen = picker.querySelector('[aria-checked=true]');
      picker.scrollLeft = chosen.offsetLeft - (picker.clientWidth - chosen.offsetWidth) / 2;
    },
  };
}
