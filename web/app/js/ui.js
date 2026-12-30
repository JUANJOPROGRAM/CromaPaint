import { applyGlass } from './liquid-glass.js';
import { inkFor } from './color.js';

/** Crea un elemento. Los textos entran siempre como texto, nunca como HTML. */
export function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(props)) {
    if (value === undefined || value === null || value === false) continue;
    if (key.startsWith('on')) node.addEventListener(key.slice(2), value);
    else if (key === 'class') node.className = value;
    else if (key === 'text') node.textContent = value;
    else if (key === 'style') node.style.cssText = value;
    else node.setAttribute(key, value === true ? '' : value);
  }
  node.append(...children.flat().filter((c) => c !== null && c !== undefined && c !== false));
  return node;
}

/** La única marca admitida es **negrita**. */
export function rich(tag, text, props = {}) {
  const node = el(tag, props);
  text.split('**').forEach((part, i) => {
    if (part) node.append(i % 2 ? el('strong', { text: part }) : part);
  });
  return node;
}

// Dibujos propios; son cadenas fijas, sin datos.
const ICONS = {
  circulo: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="3.5"/><path d="M12 3v5.500M12 15.500V21M3 12h5.500M15.500 12H21M5.600 5.600l3.900 3.900M14.500 14.500l3.900 3.900M18.400 5.600l-3.900 3.900M9.500 14.500l-3.900 3.900"/>',
  mezclar: '<path d="M8 4s5 5.400 5 9a5 5 0 0 1-10 0c0-3.600 5-9 5-9z"/><path d="M16 4s5 5.400 5 9a5 5 0 0 1-8 4"/><path d="M14.200 6.200 16 4"/>',
  pintar: '<path d="M20.500 3.500c-4 1-8.500 5-10.500 8.500l2 2c3.500-2 7.500-6.500 8.500-10.500z"/><path d="M9 13.500c-2.500 0-3.500 1.700-3.800 3.500-.2 1.300-1 2.300-2.200 2.800 1.500.8 6.800 1.500 7.800-2.500.3-1.300-.3-2.500-1.800-3.800z"/>',
  aprender: '<path d="M12 6.500C10 4.800 7 4.500 3 5v13c4-.5 7-.2 9 1.500 2-1.700 5-2 9-1.500V5c-4-.5-7-.2-9 1.500zM12 6.500v13"/>',
  ajustes: '<path d="M4 7h9M19 7h1M4 17h1M11 17h9"/><circle cx="16" cy="7" r="2.600"/><circle cx="8" cy="17" r="2.600"/>',
  puntos: '<path d="M5 12h.01M12 12h.01M19 12h.01" stroke-width="3.4"/>',
  abajo: '<path d="m5 9 7 7 7-7"/>',
  atras: '<path d="M14.500 5 7.500 12l7 7"/>',
  siguiente: '<path d="m9.500 5 7 7-7 7"/>',
  cerrar: '<path d="M6 6l12 12M18 6 6 18"/>',
  mas: '<path d="M12 5v14M5 12h14"/>',
  quitar: '<path d="M6 12h12"/>',
  cambiar: '<path d="M7 7h12l-3.500-3.500M17 17H5l3.500 3.500"/>',
  hecho: '<path d="m5 12.500 4.500 4.500L19 7.500"/>',
  ojo: '<path d="M2.500 12S6 5.500 12 5.500 21.500 12 21.500 12 18 18.500 12 18.500 2.500 12 2.500 12z"/><circle cx="12" cy="12" r="2.800"/>',
  pincel: '<path d="M2 22c2.500 0 6.500-.4 7.400-3.600.5-1.800-.5-3.200-2-3.700-2.900-.9-3.900 1.700-4 3.700C3.300 20 2.900 21.300 2 22z" fill="currentColor"/><path d="M9.600 15.800 21 3.800" stroke="#fff" stroke-width="3.400"/><path d="M9.600 15.800 21 3.800" stroke="#8a5a34" stroke-width="2"/>',
  bombilla: '<path d="M9 17.500h6M10 20.500h4M8.700 14.500A6 6 0 1 1 15.300 14.500c-.7.600-.8 1.500-.8 3h-5c0-1.500-.1-2.400-.8-3z"/>',
  aviso: '<path d="M12 4 2.800 19.500h18.400zM12 10v4.500M12 17v.2"/>',
  cubo: '<path d="m11 4 8 8-7.500 7.500a2 2 0 0 1-2.800 0L4 14.800a2 2 0 0 1 0-2.800z"/><path d="M4 13h14.500M8.500 1.800 13 6.200M21 15.500s-1.500 2-1.500 3a1.500 1.500 0 0 0 3 0c0-1-1.500-3-1.500-3z"/>',
  deshacer: '<path d="M8 5 4 9l4 4"/><path d="M4 9h10a5.500 5.500 0 0 1 0 11h-4"/>',
  repetir: '<circle cx="12" cy="12" r="9"/><path d="m10 8.500 5.500 3.500-5.500 3.500z"/>',
  guardar: '<path d="M12 4v11M7.500 10.500 12 15l4.500-4.500M4 19.500h16"/>',
  candado: '<rect x="5" y="10.500" width="14" height="9.500" rx="2.500"/><path d="M8 10.500V8a4 4 0 0 1 8 0v2.500"/>',
  sol: '<circle cx="12" cy="12" r="4"/><path d="M12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M18.700 5.300l-1.400 1.400M6.700 17.300l-1.400 1.400"/>',
  luna: '<path d="M20 14.500A8.500 8.500 0 0 1 9.500 4a8.500 8.500 0 1 0 10.500 10.500z"/>',
  diana: '<circle cx="12" cy="12" r="7.500"/><circle cx="12" cy="12" r="2" fill="currentColor"/><path d="M12 1.500v4M12 18.500v4M1.500 12h4M18.500 12h4"/>',
  foco: '<path d="M4 9V6a2 2 0 0 1 2-2h3M15 4h3a2 2 0 0 1 2 2v3M20 15v3a2 2 0 0 1-2 2h-3M9 20H6a2 2 0 0 1-2-2v-3"/><circle cx="12" cy="12" r="3.200"/>',
  mano: '<path d="M12 3v18M3 12h18M9.500 5.500 12 3l2.500 2.500M9.500 18.500 12 21l2.500-2.500M5.500 9.500 3 12l2.500 2.500M18.500 9.500 21 12l-2.500 2.500"/>',
  barra: '<rect x="3" y="4.500" width="18" height="15" rx="4"/><path d="M9.500 4.500v15"/>',
  charla: '<path d="M12 3.500c5 0 9 3.300 9 7.600s-4 7.600-9 7.600c-.9 0-1.800-.1-2.600-.3-1.300 1.100-3 1.900-5 2.100.7-1 1.200-2.100 1.300-3.400C4 15.700 3 13.500 3 11.100c0-4.300 4-7.600 9-7.600z"/>',
  micro: '<path d="M12 3.500a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3zM5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v2.500"/>',
  enviar: '<path d="M12 19V5.500M6 11.500l6-6 6 6"/>',
  parar: '<rect x="7" y="7" width="10" height="10" rx="2.500" fill="currentColor"/>',
  nuevo: '<path d="M12.500 4.500H7A2.500 2.500 0 0 0 4.500 7v10A2.500 2.500 0 0 0 7 19.500h10a2.500 2.500 0 0 0 2.500-2.500v-5.500"/><path d="M10 14l.6-3L18 3.600a1.700 1.700 0 0 1 2.400 2.400L13 13.400z"/>',
  foto: '<rect x="3" y="5" width="18" height="14" rx="3"/><circle cx="8.500" cy="10" r="1.600"/><path d="m4 17 5-4.500 4 3 3-2.500 4.500 4"/>',
};

export function icon(name) {
  const holder = document.createElement('span');
  holder.innerHTML = `<svg viewBox="0 0 24 24" class="icon" aria-hidden="true" focusable="false">${ICONS[name]}</svg>`;
  return holder.firstChild;
}

export const paintSwatch = (hex, extra = '') => el('span', { class: `dot ${extra}`, style: `background:${hex}`, 'aria-hidden': 'true' });

/** Muestra grande con su nombre encima: nada depende solo del color. */
export function chip(hex, name) {
  return el('div', { class: 'chip', style: `background:${hex};color:${inkFor(hex)}` }, el('span', { text: name }));
}

/** Grupo de opciones excluyentes, con flechas. Devuelve el elemento con set(id). */
export function choices(options, value, onChange, { label, cls = 'segmented' }) {
  const group = el('div', { class: cls, role: 'radiogroup', 'aria-label': label });
  const set = (id) => {
    for (const button of group.children) {
      const on = button.dataset.id === id;
      button.setAttribute('aria-checked', on);
      button.tabIndex = on ? 0 : -1;
    }
  };
  group.append(...options.map((o) => el('button', {
    type: 'button', role: 'radio', 'data-id': o.id, text: o.name,
    onclick: () => { set(o.id); onChange(o.id); },
  })));
  group.addEventListener('keydown', (event) => {
    const move = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[event.key];
    if (!move) return;
    event.preventDefault();
    const items = [...group.children];
    const next = items[(items.indexOf(document.activeElement) + move + items.length) % items.length];
    next.focus();
    next.click();
  });
  set(value);
  group.set = set;
  return group;
}

/** Deslizador con la parte recorrida pintada. */
export function slider({ min = 0, max = 10, value, label, color, oninput }) {
  const input = el('input', { type: 'range', class: 'glass-slider', min, max, step: 1, 'aria-label': label, style: color ? `--glass-accent:${color}` : null });
  const fill = () => input.style.setProperty('--value', `${((input.value - min) / (max - min)) * 100}%`);
  input.value = value;
  fill();
  input.addEventListener('input', () => { fill(); oninput(+input.value); });
  return input;
}

let sheets = 0;
/** Hoja modal de cristal sobre <dialog>. */
export function createSheet(title, extra = '') {
  const heading = el('h2', { text: title, id: `hoja-${++sheets}` });
  const body = el('div', { class: 'sheet-body' });
  const close = el('button', { type: 'button', class: 'icon-button flat', 'aria-label': 'Cerrar' }, icon('cerrar'));
  const dialog = el('dialog', { class: `sheet ${extra}`, 'aria-labelledby': heading.id }, el('header', {}, heading, close), body);
  close.addEventListener('click', () => dialog.close());
  // Un clic fuera de la hoja la cierra.
  dialog.addEventListener('pointerdown', (event) => {
    const box = dialog.getBoundingClientRect();
    if (event.target === dialog && (event.clientY < box.top || event.clientY > box.bottom || event.clientX < box.left || event.clientX > box.right)) dialog.close();
  });
  document.body.append(dialog);
  // Nivel propio, más opaco: la hoja lleva mucho texto encima.
  applyGlass(dialog, { clarity: 12, lens: false });
  return {
    dialog, body, heading,
    open() { if (!dialog.open) dialog.showModal(); body.scrollTop = 0; },
    close() { dialog.close(); },
  };
}

let picker;
/** Hoja para elegir un color: los 12 del círculo, blanco y negro. */
export function pickColor(ctx, { title, taken = [], onPick }) {
  picker ??= createSheet(title);
  picker.heading.textContent = title;
  picker.body.replaceChildren(el('div', { class: 'picker' }, [...ctx.colors.values()].map((c) => el('button', {
    type: 'button', disabled: taken.includes(c.id),
    onclick: () => { picker.close(); onPick(c.id); },
  }, paintSwatch(c.hex, 'big'), el('span', { text: c.name })))));
  picker.open();
}
