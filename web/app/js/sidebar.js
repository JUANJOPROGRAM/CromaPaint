import { applyGlass, Spring, reducedMotion } from './liquid-glass.js';
import { createSideGlass } from './side-glass.js';
import { el, icon } from './ui.js';
import { load, save } from './store.js';

/** Navegación para pantallas anchas. En las estrechas la sustituye la barra inferior. */
export function createSidebar({ tabs, wheel, theme, openSettings, ask }) {
  const canvas = el('canvas');
  const back = el('div', { class: 'side-back', 'aria-hidden': 'true' }, canvas);
  const pill = el('span', { class: 'side-pill', 'aria-hidden': 'true' });
  const links = tabs.map((t) => el('a', { href: `#/${t.id}`, draggable: 'false' }, icon(t.id), el('span', { text: t.name })));
  const flip = el('button', { type: 'button', onclick: () => theme.set(theme.light ? 'oscuro' : 'claro') });
  const paintFlip = () => flip.replaceChildren(icon(theme.light ? 'luna' : 'sol'), el('span', { text: theme.light ? 'Modo oscuro' : 'Modo claro' }));
  theme.listeners.add(paintFlip);
  paintFlip();
  const nav = el('nav', { class: 'sidebar', 'aria-label': 'Secciones' },
    el('p', { class: 'brand' }, el('img', { src: new URL('../icons/icon.svg', import.meta.url).href, alt: '', width: 36, height: 36, draggable: 'false' }), 'CromaPaint',
      el('button', { type: 'button', class: 'side-toggle', 'aria-label': 'Ocultar la barra lateral', title: 'Ocultar la barra', onclick: () => slide(false) }, icon('barra'))),
    el('div', { class: 'side-links' }, pill, links),
    el('div', { class: 'side-foot' }, el('button', { type: 'button', class: 'side-ask', onclick: ask }, icon('charla'), el('span', { text: 'Preguntar' })), flip, el('button', { type: 'button', onclick: openSettings }, icon('ajustes'), el('span', { text: 'Ajustes' }))));
  const show = el('button', { type: 'button', class: 'icon-button side-show', 'aria-label': 'Mostrar la barra lateral', title: 'Mostrar la barra', onclick: () => { slide(true); links[0].focus({ preventScroll: true }); } }, icon('barra'));
  const lip = el('div', { class: 'side-lip', 'aria-hidden': 'true' });
  document.body.prepend(back, nav, show, lip);
  applyGlass(show, { edge: 18, bend: 26 });

  /** Guarda o saca la barra. El contenido se coloca de una vez y llega deslizándose: no se recoloca en cada fotograma. */
  function slide(open, first = false) {
    const screen = document.querySelector('main > :not([hidden])');
    const before = screen?.getBoundingClientRect().left;
    document.body.classList.toggle('side-off', !open);
    nav.inert = !open;
    nav.style.transform = back.style.transform = '';
    if (first) return;
    save('barra', open);
    const moved = screen ? before - screen.getBoundingClientRect().left : 0;
    // Con el taller abierto la foto de fondo es fija y no puede ir dentro de algo que se mueve.
    if (moved && !reducedMotion()) for (const part of screen.matches('.paint-screen') ? screen.querySelectorAll('.studio > :not(.ambient), .door') : [screen]) part.animate([{ transform: `translateX(${moved}px)` }, { transform: 'none' }], { duration: 460, easing: 'cubic-bezier(0.16, 1, 0.3, 1)' });
    if (!open) show.focus({ preventScroll: true });
  }
  // También se arrastra: hacia la izquierda la guarda, desde el borde la saca.
  let drag = null;
  let swallow = false;
  nav.addEventListener('pointerdown', (event) => { if (event.button === 0) { drag = { id: event.pointerId, x: event.clientX, y: event.clientY, dx: 0, on: false }; swallow = false; } });
  nav.addEventListener('pointermove', (event) => {
    if (event.pointerId !== drag?.id) return;
    const dx = event.clientX - drag.x;
    if (!drag.on) {
      if (dx > -10 || Math.abs(dx) < Math.abs(event.clientY - drag.y)) return;
      drag.on = swallow = true;
      nav.setPointerCapture(drag.id);
      nav.classList.add('held');
      back.classList.add('held');
    }
    drag.dx = Math.min(dx, 0);
    nav.style.transform = back.style.transform = `translateX(${drag.dx}px)`;
  });
  const drop = (event) => {
    if (event.pointerId !== drag?.id) return;
    const { on, dx } = drag;
    drag = null;
    nav.classList.remove('held');
    back.classList.remove('held');
    if (!on) return;
    if (dx < -60 && event.type === 'pointerup') slide(false); else nav.style.transform = back.style.transform = '';
  };
  nav.addEventListener('pointerup', drop);
  nav.addEventListener('pointercancel', drop);
  nav.addEventListener('click', (event) => { if (swallow) { event.preventDefault(); event.stopPropagation(); swallow = false; } }, true);
  let pull = null;
  lip.addEventListener('pointerdown', (event) => { pull = event.clientX; lip.setPointerCapture(event.pointerId); });
  lip.addEventListener('pointermove', (event) => { if (pull !== null && event.clientX - pull > 36) { pull = null; slide(true); } });
  for (const type of ['pointerup', 'pointercancel']) lip.addEventListener(type, () => { pull = null; });
  if (!load('barra', true)) slide(false, true);
  const glass = createSideGlass(canvas, wheel, theme);
  if (!glass) { back.classList.add('plain'); applyGlass(nav, { lens: false }); }

  // La marca viaja con un muelle y se estira con la velocidad, como la gota de la barra inferior.
  const spring = new Spring(0);
  let target = 0;
  let frame = 0;
  let last = 0;
  const draw = () => {
    const stretch = Math.min(Math.abs(spring.velocity) * 0.03, 0.3);
    pill.style.transform = `translateY(${spring.value * 52}px) scale(${1 - stretch * 0.25}, ${1 + stretch})`;
  };
  const tick = (now) => {
    const arrived = spring.step(target, last ? (now - last) / 1000 : 0, 320, 0.72);
    last = now;
    draw();
    frame = arrived ? 0 : requestAnimationFrame(tick);
    if (!frame) last = 0;
  };
  return {
    select(index) {
      links.forEach((link, i) => { if (i === index) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current'); });
      target = index;
      if (reducedMotion()) { spring.value = index; spring.velocity = 0; draw(); } else frame ||= requestAnimationFrame(tick);
    },
    turn: (index) => glass?.turn(2 - index),
    backdrop: (source, amount) => glass?.backdrop(source, amount),
  };
}
