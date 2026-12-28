/**
 * Liquid Glass para la web, sin dependencias.
 *
 * applyGlass(el, opciones)   cristal en cualquier elemento (tarjeta, botón, barra...)
 * createGlassTabBar(el, ...) barra de pestañas con gota de agua arrastrable
 * setGlassClarity(0..100)    0 muy opaco, 50 equilibrado, 100 muy translúcido
 * bindClaritySlider(input)   lo anterior, con un <input type="range">
 *
 * La refracción usa backdrop-filter: url(#svg), que solo dibuja Chromium (Chrome, Edge, Electron,
 * WebView2, WebView de Android). En el resto queda el desenfoque de liquid-glass.css.
 */

// Tres puntos de referencia; entre ellos se pasa de forma continua.
const LEVELS = [
  { blur: 14, veil: 0.88, dim: 0.72, power: 0.6, tone: 0.275 },
  { blur: 2, veil: 0.17, dim: 0.62, power: 1, tone: 0.275 },
  // El más translúcido lleva un velo blanco suave (tone: 1), medido en el cristal de iOS.
  { blur: 0.4, veil: 0.15, dim: 0.57, power: 1.1, tone: 1 },
];

// En claro el velo es blanco y no se apaga nada: encima va texto oscuro.
const LIGHT_LEVELS = [
  { blur: 14, veil: 0.9, dim: 0, power: 0.6, tone: 0.98 },
  { blur: 2, veil: 0.58, dim: 0, power: 1, tone: 1 },
  { blur: 0.4, veil: 0.36, dim: 0, power: 1.1, tone: 1 },
];
let light = false;
/** Cambia todos los cristales entre tema oscuro y claro. */
export function setGlassLight(on) {
  light = on;
  listeners.forEach((listener) => listener());
}

/** Avisa cuando cambia el nivel o el tema del cristal. */
export const onGlassChange = (listener) => listeners.add(listener);

const clampClarity = (value) => Math.min(Math.max(Number.isFinite(+value) ? +value : 50, 0), 100);

/** Ajustes del cristal para un nivel de 0 (muy opaco) a 100 (muy translúcido). */
export function glassMaterial(clarity) {
  const at = clampClarity(clarity) / 50;
  const levels = light ? LIGHT_LEVELS : LEVELS;
  const from = at < 1 ? levels[0] : levels[1];
  const to = at < 1 ? levels[1] : levels[2];
  const f = at < 1 ? at : at - 1;
  return Object.fromEntries(Object.keys(from).map((key) => [key, from[key] + (to[key] - from[key]) * f]));
}

let clarity = 50;
const listeners = new Set();
export const getGlassClarity = () => clarity;

/** Cambia todos los cristales que no tengan un nivel propio. */
export function setGlassClarity(value) {
  clarity = clampClarity(value);
  listeners.forEach((listener) => listener());
}

/** Une un <input type="range"> al nivel y lo recuerda entre visitas. */
export function bindClaritySlider(input, { key = 'glass-clarity', labels = ['Muy opaco', 'Equilibrado', 'Muy translúcido'] } = {}) {
  Object.assign(input, { min: 0, max: 100, step: 1 });
  let saved = null;
  try { saved = localStorage.getItem(key); } catch { /* almacenamiento bloqueado */ }
  if (saved !== null) setGlassClarity(saved);
  const show = () => {
    input.value = clarity;
    input.style.setProperty('--value', `${clarity}%`);
    const name = clarity < 34 ? labels[0] : clarity < 67 ? labels[1] : labels[2];
    input.setAttribute('aria-valuetext', `${Math.round(clarity)}, ${name}`);
  };
  const move = () => setGlassClarity(input.value);
  const save = () => { try { localStorage.setItem(key, input.value); } catch { /* igual */ } };
  input.addEventListener('input', move);
  input.addEventListener('change', save);
  listeners.add(show);
  show();
  return () => {
    input.removeEventListener('input', move);
    input.removeEventListener('change', save);
    listeners.delete(show);
  };
}

const SVG = 'http://www.w3.org/2000/svg';
let nextId = 0;

let fallback = null;
/** Otra forma de dibujar la lente donde el navegador no sabe: { panel(el, ajustes), drop(el, barra, margen) }. */
export const setGlassFallback = (made) => { fallback = made; };

export const supportsRefraction = () =>
  // ?cristal=propio fuerza la alternativa, para poder probarla en Chrome.
  !location.search.includes('cristal=propio') && (
  // Safari y Firefox aceptan la sintaxis pero no la dibujan: CSS.supports no basta.
  !!navigator.userAgentData?.brands?.some((b) => b.brand === 'Chromium') ||
  /\bChrome\/\d+/.test(navigator.userAgent));

export const reducedMotion = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

/**
 * Mapa de la lente: rojo = desplazamiento en x, verde = en y, 128 = nada.
 * outward false: el borde refleja el interior (paneles). true: recoge lo de alrededor (gotas).
 * Devuelve la imagen y la escala que necesita feDisplacementMap.
 */
export function lensMap(width, height, { radius, edge, bend, outward = false, magnify = 0, margin = 0 }) {
  const w = Math.max(1, Math.round(width));
  const h = Math.max(1, Math.round(height));
  const halfX = w / 2 - margin;
  const halfY = h / 2 - margin;
  const r = Math.min(radius, halfX, halfY);
  // Más ancho que el radio, la lente se partiría en las diagonales.
  const zone = Math.min(edge, r);
  const field = new Float32Array(w * h * 2);
  let peak = 0.001;
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const qx = x + 0.5 - w / 2;
      const qy = y + 0.5 - h / 2;
      const ax = Math.abs(qx) - (halfX - r);
      const ay = Math.abs(qy) - (halfY - r);
      let nx = 0;
      let ny = 0;
      let distance;
      if (ax > 0 && ay > 0) {
        const len = Math.hypot(ax, ay) || 0.001;
        nx = ax / len;
        ny = ay / len;
        distance = len - r;
      } else if (ax > ay) {
        nx = 1;
        distance = ax - r;
      } else {
        ny = 1;
        distance = ay - r;
      }
      if (distance > 1) continue;
      const t = Math.min(Math.max(1 + distance / zone, 0), 1);
      const push = bend * (1 - Math.sqrt(1 - t * t)) * (outward ? 1 : -1);
      const dx = Math.sign(qx) * nx * push - qx * magnify;
      const dy = Math.sign(qy) * ny * push - qy * magnify;
      const i = (y * w + x) * 2;
      field[i] = dx;
      field[i + 1] = dy;
      peak = Math.max(peak, Math.abs(dx), Math.abs(dy));
    }
  }
  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const context = canvas.getContext('2d');
  const image = context.createImageData(w, h);
  for (let i = 0; i < w * h; i++) {
    image.data[i * 4] = 127.5 + (field[i * 2] / peak) * 127.5;
    image.data[i * 4 + 1] = 127.5 + (field[i * 2 + 1] / peak) * 127.5;
    image.data[i * 4 + 2] = 128;
    image.data[i * 4 + 3] = 255;
  }
  context.putImageData(image, 0, 0);
  return { url: canvas.toDataURL(), scale: peak * 2, width: w, height: h };
}

function node(name, attributes, parent) {
  const created = document.createElementNS(SVG, name);
  for (const [key, value] of Object.entries(attributes)) created.setAttribute(key, value);
  parent?.appendChild(created);
  return created;
}

let holder;
function filterHolder() {
  // display:none anularía los filtros.
  holder ??= node('svg', { width: 0, height: 0, 'aria-hidden': 'true', style: 'position:absolute' }, document.body);
  return holder;
}

/** Filtro completo: desenfoque, lente con arcoíris y tono. */
function buildFilter(map, { spread, bands, tone = true }) {
  const id = `liquid-glass-${++nextId}`;
  const filter = node('filter', {
    id,
    filterUnits: 'userSpaceOnUse',
    x: 0,
    y: 0,
    width: map.width,
    height: map.height,
    // Sin esto el gris 128 del mapa no significa «sin desplazar».
    'color-interpolation-filters': 'sRGB',
  }, filterHolder());
  node('feImage', { href: map.url, x: 0, y: 0, width: map.width, height: map.height, preserveAspectRatio: 'none', result: 'map' }, filter);
  const soften = tone && node('feGaussianBlur', { in: 'SourceGraphic', stdDeviation: 2, result: 'source' }, filter);
  const source = tone ? 'source' : 'SourceGraphic';

  // Cada banda es un tono del rojo al violeta, desviado un poco más que el anterior.
  const tones = Array.from({ length: bands }, (_, i) => {
    const f = (i + 0.5) / bands;
    return { shift: 1 + spread * (f * 2 - 1), rgb: [Math.max(1 - 2 * f, 0), 1 - Math.abs(2 * f - 1), Math.max(2 * f - 1, 0)] };
  });
  const total = [0, 1, 2].map((c) => tones.reduce((sum, tone) => sum + tone.rgb[c], 0));
  const lenses = [];
  let last = '';
  tones.forEach((tone, i) => {
    const lens = node('feDisplacementMap', { in: source, in2: 'map', scale: map.scale * tone.shift, xChannelSelector: 'R', yChannelSelector: 'G', result: `bent${i}` }, filter);
    lenses.push({ lens, shift: tone.shift });
    const [r, g, b] = tone.rgb.map((v, c) => v / total[c]);
    node('feColorMatrix', { in: `bent${i}`, values: `${r} 0 0 0 0  0 ${g} 0 0 0  0 0 ${b} 0 0  0 0 0 0 1`, result: `tone${i}` }, filter);
    if (i > 0) node('feComposite', { in: last, in2: `tone${i}`, operator: 'arithmetic', k1: 0, k2: 1, k3: 1, k4: 0, result: `sum${i}` }, filter);
    last = i > 0 ? `sum${i}` : 'tone0';
  });

  let shade;
  let veil;
  if (tone) {
    node('feColorMatrix', { in: last, type: 'saturate', values: 1.35, result: 'vivid' }, filter);
    // Lo oscuro queda casi igual y lo muy claro se apaga: así se lee lo que va encima.
    // Se oscurece según la luminosidad, no canal a canal: si no, el azul se vuelve verde.
    shade = node('feColorMatrix', { in: 'vivid', result: 'shade' }, filter);
    node('feBlend', { in: 'vivid', in2: 'shade', mode: 'multiply', result: 'dimmed' }, filter);
    veil = node('feColorMatrix', { in: 'dimmed' }, filter);
  }
  const strength = (value) => lenses.forEach(({ lens, shift }) => lens.setAttribute('scale', map.scale * shift * value));
  return {
    id,
    remove: () => filter.remove(),
    /** 0..1: fuerza de la lente, sin rehacer el mapa. */
    strength,
    /** Cambia el nivel sin rehacer el filtro. */
    material(m) {
      strength(m.power);
      soften.setAttribute('stdDeviation', m.blur);
      const row = `${-0.299 * m.dim} ${-0.587 * m.dim} ${-0.114 * m.dim} 0 1`;
      shade.setAttribute('values', `${row} ${row} ${row} 0 0 0 0 1`);
      const keep = 1 - m.veil;
      const grey = m.tone * m.veil;
      veil.setAttribute('values', `${keep} 0 0 0 ${grey} 0 ${keep} 0 0 ${grey} 0 0 ${keep} 0 ${grey} 0 0 0 0 1`);
    },
  };
}

const PANEL = { radius: null, edge: 22, bend: 44, spread: 0.3, bands: 5, clarity: null, lens: true };

/** Cristal en un elemento. Con `clarity` fija su nivel; sin él, sigue el general. Devuelve cómo quitarlo. */
export function applyGlass(element, options = {}) {
  const settings = { ...PANEL, ...options };
  element.classList.add('liquid-glass');
  let current;
  const paint = () => {
    const material = glassMaterial(settings.clarity ?? clarity);
    current?.material(material);
    if (refracts) return;
    element.style.setProperty('--glass-blur', `${6 + material.blur * 1.2}px`);
    element.style.setProperty('--glass-light', 1 - material.dim * 0.45);
    element.style.setProperty('--glass-veil', material.veil);
    element.style.setProperty('--glass-tone', `${material.tone * 100}%`);
  };
  // lens: false deja solo el desenfoque, mucho más barato: para superficies grandes o casi opacas.
  const refracts = settings.lens && supportsRefraction();
  listeners.add(paint);
  if (!refracts) {
    paint();
    const remove = settings.lens && fallback?.panel(element, settings);
    return () => {
      remove?.();
      listeners.delete(paint);
      element.classList.remove('liquid-glass');
    };
  }
  const update = () => {
    const width = element.offsetWidth;
    const height = element.offsetHeight;
    if (!width || !height) return;
    const radius = settings.radius ?? (parseFloat(getComputedStyle(element).borderTopLeftRadius) || 0);
    const next = buildFilter(lensMap(width, height, { ...settings, radius }), settings);
    element.style.backdropFilter = `url(#${next.id})`;
    current?.remove();
    current = next;
    paint();
  };
  // Solo se rehace al cambiar de tamaño; con lo que se mueve detrás trabaja el navegador.
  const observer = new ResizeObserver(update);
  observer.observe(element);
  return () => {
    observer.disconnect();
    listeners.delete(paint);
    current?.remove();
    element.style.backdropFilter = '';
    element.classList.remove('liquid-glass');
  };
}

/** Muelle que avanza fotograma a fotograma: el destino puede cambiar en cada uno. */
export class Spring {
  constructor(value) {
    this.value = value;
    this.velocity = 0;
  }

  step(target, seconds, stiffness, damping) {
    const friction = 2 * Math.sqrt(stiffness) * damping;
    const total = Math.min(Math.max(seconds, 0), 0.05);
    const steps = Math.max(1, Math.ceil(total / 0.004));
    const dt = total / steps;
    for (let i = 0; i < steps; i++) {
      this.velocity += (stiffness * (target - this.value) - friction * this.velocity) * dt;
      this.value += this.velocity * dt;
    }
    if (Math.abs(target - this.value) < 0.001 && Math.abs(this.velocity) < 0.02) {
      this.value = target;
      this.velocity = 0;
      return true;
    }
    return false;
  }
}

/**
 * Barra de pestañas. `root` contiene .glass-bar con botones role="tab"; aquí se añade la gota.
 * La gota es hermana de la barra, no hija: dentro de un elemento con backdrop-filter solo vería la
 * propia barra y no la página.
 */
export function createGlassTabBar(root, { selected = 0, onSelect = () => {} } = {}) {
  const HOLD_MS = 130;
  const SLOP = 6;
  const MARGIN = 36; // píxeles de alrededor que la lente puede recoger
  const GROW = { x: 6, y: 11 }; // cuánto sobresale por cada lado
  const bar = root.querySelector('.glass-bar');
  const tabs = [...bar.querySelectorAll('[role=tab]')];
  const pill = Object.assign(document.createElement('div'), { className: 'glass-pill' });
  const lens = Object.assign(document.createElement('div'), { className: 'glass-drop-lens' });
  const shell = Object.assign(document.createElement('div'), { className: 'glass-drop-shell' });
  bar.prepend(pill);
  root.append(lens, shell);

  const removeGlass = applyGlass(bar);
  const position = new Spring(selected);
  const lift = new Spring(0);
  const refracts = supportsRefraction();
  const mirror = refracts ? null : fallback?.drop(lens, bar, MARGIN);
  let filter;
  let metrics;
  let finger = selected;
  let dragging = false;
  let frame = 0;
  let last = 0;

  function measure() {
    const inset = tabs[0].offsetLeft;
    const step = tabs[0].offsetWidth;
    const height = tabs[0].offsetHeight;
    if (!step || !height) return;
    metrics = { inset, step, height, width: step + 2 * GROW.x, tall: height + 2 * GROW.y };
    const box = { width: metrics.width + 2 * MARGIN, height: metrics.tall + 2 * MARGIN };
    Object.assign(lens.style, { width: `${box.width}px`, height: `${box.height}px`, clipPath: `inset(${MARGIN}px round ${metrics.tall / 2}px)` });
    Object.assign(shell.style, { width: `${metrics.width}px`, height: `${metrics.tall}px` });
    if (refracts) {
      const map = lensMap(box.width, box.height, { radius: metrics.tall / 2, edge: 24, bend: 34, outward: true, magnify: 0.12, margin: MARGIN });
      const next = buildFilter(map, { spread: 0.42, bands: 8, tone: false });
      lens.style.backdropFilter = `url(#${next.id})`;
      filter?.remove();
      filter = next;
    }
    draw();
  }

  function draw() {
    if (!metrics) return;
    const { inset, step, height, width, tall } = metrics;
    const up = Math.min(Math.max(lift.value, 0), 1);
    const stretch = Math.min(Math.abs(position.velocity) * 0.03, 0.28);
    const x = bar.offsetLeft + inset + step * (position.value + 0.5);
    const y = bar.offsetTop + bar.offsetHeight / 2;
    // El rebote del muelle (lift > 1) se nota en el tamaño, no en la transparencia.
    const sx = ((step + (width - step) * lift.value) / width) * (1 + stretch);
    const sy = ((height + (tall - height) * lift.value) / tall) * (1 - stretch * 0.45);
    for (const part of [lens, shell]) {
      part.style.transform = `translate(${x}px, ${y}px) translate(-50%, -50%) scale(${sx}, ${sy})`;
      part.style.opacity = Math.min(up / 0.3, 1);
      part.style.visibility = up > 0.01 ? 'visible' : 'hidden';
    }
    filter?.strength(up);
    mirror?.(sx, sy, up);
    pill.style.transform = `translateX(${step * position.value}px)`;
    pill.style.width = `${step}px`;
    pill.style.opacity = 1 - up;
    const nearest = Math.round(position.value);
    tabs.forEach((tab, i) => tab.classList.toggle('is-near', i === nearest));
  }

  function tick(now) {
    const seconds = last ? (now - last) / 1000 : 0;
    last = now;
    const target = dragging ? finger : selected;
    const still = reducedMotion();
    if (still) {
      position.value = target;
      position.velocity = 0;
    }
    const arrived = still || position.step(target, seconds, dragging ? 2000 : 320, dragging ? 0.9 : 0.72);
    const up = dragging || (!still && Math.abs(position.value - selected) > 0.04) ? 1 : 0;
    const settled = lift.step(up, seconds, 420, still ? 1 : 0.55);
    draw();
    frame = dragging || !arrived || !settled ? requestAnimationFrame(tick) : 0;
    if (!frame) last = 0;
  }
  const run = () => { frame ||= requestAnimationFrame(tick); };

  function select(index, notify = true) {
    const changed = index !== selected;
    selected = index;
    tabs.forEach((tab, i) => {
      tab.setAttribute('aria-selected', i === index);
      tab.tabIndex = i === index ? 0 : -1;
    });
    run();
    if (changed && notify) onSelect(index);
  }

  const tabAt = (clientX) => {
    const x = clientX - bar.getBoundingClientRect().left - metrics.inset;
    return Math.min(Math.max(x / metrics.step - 0.5, 0), tabs.length - 1);
  };

  let press;
  let swallowClick = false;
  function startDrag() {
    clearTimeout(press.timer);
    press.active = true;
    dragging = true;
    finger = tabAt(press.x);
    bar.setPointerCapture(press.id);
    navigator.vibrate?.(8);
    run();
  }
  bar.addEventListener('pointerdown', (event) => {
    if (event.button !== 0 || press) return;
    swallowClick = false;
    press = { id: event.pointerId, start: event.clientX, x: event.clientX, active: false };
    // Un toque corto lo atiende el propio botón.
    press.timer = setTimeout(startDrag, HOLD_MS);
  });
  bar.addEventListener('pointermove', (event) => {
    if (event.pointerId !== press?.id) return;
    press.x = event.clientX;
    if (!press.active && Math.abs(press.x - press.start) > SLOP) startDrag();
    if (press.active) finger = tabAt(press.x);
  });
  const end = (event) => {
    if (event.pointerId !== press?.id) return;
    clearTimeout(press.timer);
    const active = press.active;
    press = undefined;
    if (!active) return;
    dragging = false;
    swallowClick = true;
    select(event.type === 'pointerup' ? Math.round(finger) : selected);
  };
  bar.addEventListener('pointerup', end);
  bar.addEventListener('pointercancel', end);
  bar.addEventListener('contextmenu', (event) => { if (press) event.preventDefault(); });
  bar.addEventListener('click', (event) => {
    // Al soltar un arrastre el navegador manda además un clic (detail 0 es teclado).
    if (swallowClick && event.detail) {
      swallowClick = false;
      return;
    }
    const index = tabs.indexOf(event.target.closest('[role=tab]'));
    if (index >= 0) select(index);
  });
  bar.addEventListener('keydown', (event) => {
    const move = { ArrowRight: 1, ArrowLeft: -1 }[event.key];
    if (!move) return;
    event.preventDefault();
    const index = (selected + move + tabs.length) % tabs.length;
    select(index);
    tabs[index].focus();
  });

  const observer = new ResizeObserver(measure);
  observer.observe(bar);
  select(selected, false);
  return {
    select,
    destroy() {
      observer.disconnect();
      cancelAnimationFrame(frame);
      filter?.remove();
      removeGlass();
      pill.remove();
      lens.remove();
      shell.remove();
    },
  };
}
