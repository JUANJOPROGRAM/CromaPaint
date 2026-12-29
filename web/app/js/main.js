import { createWheel, describe, hexToLab, labToHex, hexToLinear, inkFor } from './color.js';
import { applyGlass, bindClaritySlider, createGlassTabBar, reducedMotion, setGlassFallback, setGlassLight, supportsRefraction } from './liquid-glass.js';
import { el, icon, createSheet, choices } from './ui.js';
import { load, save } from './store.js';
import { createSidebar } from './sidebar.js';
import { createMirrorGlass } from './mirror-glass.js';
import { createCircle } from './screens/circulo.js';
import { createMix } from './screens/mezclar.js';
import { createAssistant } from './assistant.js';
import { createUpdates } from './updates.js';
import { createPaint } from './screens/pintar.js';
import { createLearn } from './screens/aprender.js';

const TABS = [
  { id: 'circulo', name: 'Círculo', create: createCircle },
  { id: 'mezclar', name: 'Mezclar', create: createMix },
  { id: 'pintar', name: 'Pintar', create: createPaint },
  { id: 'aprender', name: 'Aprender', create: createLearn },
];

// ---------- tema: automático, claro u oscuro
const system = matchMedia('(prefers-color-scheme: light)');
const theme = {
  choice: load('tema', 'auto'),
  listeners: new Set(),
  get light() { return theme.choice === 'claro' || (theme.choice === 'auto' && system.matches); },
  set(choice) { theme.choice = choice; save('tema', choice); theme.apply(); },
  apply() {
    document.documentElement.dataset.theme = theme.light ? 'light' : 'dark';
    document.querySelector('meta[name=theme-color]').content = theme.light ? '#ececec' : '#161616';
    setGlassLight(theme.light);
    window.chrome?.webview?.postMessage(theme.light ? 'light' : 'dark'); // La ventana de Windows pinta su barra a juego.
    theme.listeners.forEach((listener) => listener());
  },
};
system.addEventListener('change', () => theme.apply());

/** El color elegido, aclarado u oscurecido hasta que se lea sobre el fondo. */
function accentFrom(hex) {
  const luminance = (c) => { const [r, g, b] = hexToLinear(c); return 0.2126 * r + 0.7152 * g + 0.0722 * b; };
  const lab = hexToLab(hex);
  let color = hex;
  const ratio = () => {
    const [a, b] = [luminance(color), luminance(theme.light ? '#ececec' : '#222222')].sort((x, y) => y - x);
    return (a + 0.05) / (b + 0.05);
  };
  while (ratio() < 4.6 && lab[0] < 0.97 && lab[0] > 0.1) {
    lab[0] += theme.light ? -0.02 : 0.02;
    color = labToHex(lab);
  }
  return color;
}

async function boot() {
  const read = async (name) => (await fetch(new URL(`../data/${name}.json`, import.meta.url))).json();
  const [content, crafts] = await Promise.all([read('content'), read('tecnicas')]);
  content.crafts = crafts;
  const wheel = createWheel(content.wheel);
  const colors = new Map([...content.wheel, { id: 'blanco', name: 'Blanco', hex: content.white }, { id: 'negro', name: 'Negro', hex: content.black }].map((c) => [c.id, c]));

  let sidebar = null;
  let pendingMix = null;
  const ctx = {
    content,
    wheel,
    colors,
    color: Math.min(Math.max(Math.trunc(load('color', 8)) || 0, 0), 11),
    harmony: load('armonia', 'complementarios'),
    describe: (hex) => describe(hex, wheel),
    smooth: () => (reducedMotion() ? 'auto' : 'smooth'),
    setColor(index) { ctx.color = index; save('color', index); paintAccent(); sidebar?.turn(index); },
    backdrop: (source, amount) => sidebar?.backdrop(source, amount),
    setHarmony(id) { ctx.harmony = id; save('armonia', id); },
    mixWith(items) { pendingMix = items; if (route().tab.id === 'mezclar') render(); else location.hash = '#/mezclar'; },
    takeMix() { const items = pendingMix; pendingMix = null; return items; },
  };

  function paintAccent() {
    const accent = accentFrom(content.wheel[ctx.color].hex);
    const style = document.documentElement.style;
    style.setProperty('--accent', accent);
    style.setProperty('--glass-accent', accent);
    style.setProperty('--on-accent', inkFor(accent));
  }
  theme.listeners.add(paintAccent);
  theme.apply();

  // ---------- estructura
  const main = document.querySelector('main');
  const topbar = document.querySelector('.topbar');
  const smallTitle = topbar.querySelector('.small-title');
  const back = document.querySelector('#back');
  const gear = document.querySelector('#settings');
  back.append(icon('atras'));
  gear.append(icon('ajustes'));
  if (!supportsRefraction()) setGlassFallback(createMirrorGlass());
  applyGlass(back, { edge: 18, bend: 26 });
  applyGlass(gear, { edge: 18, bend: 26 });

  const nav = document.querySelector('nav');
  nav.querySelector('.glass-bar').append(...TABS.map((t) => el('button', { type: 'button', role: 'tab' }, icon(t.id), el('span', { text: t.name }))));

  // ---------- rutas: #/pestaña y #/aprender/lección
  const screens = new Map();
  const route = () => {
    const [id, sub] = location.hash.replace(/^#\/?/, '').split('/');
    const index = Math.max(0, TABS.findIndex((t) => t.id === id));
    return { index, tab: TABS[index], sub };
  };
  const assistant = createAssistant(ctx, () => route().tab.id);
  ctx.ask = assistant.open;
  let tabbar;
  let visits = 0;
  function render() {
    const { index, tab, sub } = route();
    let screen = screens.get(tab.id);
    if (!screen) {
      screen = tab.create(ctx);
      screens.set(tab.id, screen);
      main.append(screen.el);
    }
    screens.forEach((other) => { if (other !== screen && !other.el.hidden) other.hide?.(); other.el.hidden = other !== screen; });
    const title = screen.show(sub) ?? screen.title;
    const detail = tab.id === 'aprender' && title !== screen.title;
    smallTitle.textContent = title;
    document.title = `${title} · CromaPaint`;
    back.hidden = !detail;
    nav.hidden = detail;
    document.body.classList.toggle('detail', detail);
    tabbar?.select(index, false);
    sidebar?.select(index);
    assistant.refresh();
    window.scrollTo(0, 0);
    onScroll();
    if (visits++) {
      // Las piezas de la pantalla entran una tras otra. Solo opacidad y posición: no recalcula nada.
      if (!reducedMotion()) {
        const pieces = [...screen.el.querySelectorAll(':scope > :not(.cols, .canvas-grid, .door, .studio, .levels), .cols > * > *, .canvas-grid > *, .door > *, .levels > *')].filter((n) => n.offsetParent).slice(0, 10);
        pieces.forEach((n, i) => n.animate([{ opacity: 0, transform: 'translateY(16px)' }, { opacity: 1, transform: 'none' }], { duration: 460, delay: i * 38, easing: 'cubic-bezier(0.16, 1, 0.3, 1)', fill: 'backwards' }));
      }
      // Tras navegar, el lector de pantalla empieza por la pantalla nueva.
      if (!nav.contains(document.activeElement)) main.focus({ preventScroll: true });
    }
  }
  function onScroll() { topbar.classList.toggle('scrolled', window.scrollY > 44); }
  addEventListener('scroll', onScroll, { passive: true });
  addEventListener('hashchange', render);
  back.addEventListener('click', () => { location.hash = '#/aprender'; });

  if (!location.hash) history.replaceState(null, '', '#/circulo');
  tabbar = createGlassTabBar(nav, { selected: route().index, onSelect: (i) => { location.hash = `#/${TABS[i].id}`; } });
  const openSettings = settings(gear);
  sidebar = createSidebar({ tabs: TABS, wheel: content.wheel, theme, openSettings, ask: assistant.open });
  sidebar.turn(ctx.color);
  render();
}

// ---------- ajustes y bienvenida
function settings(gear) {
  const welcome = createWelcome();
  const sheet = createSheet('Ajustes', 'settings');
  const range = el('input', { type: 'range', class: 'glass-slider', 'aria-label': 'Nivel del cristal' });
  const standalone = matchMedia('(display-mode: standalone)').matches || navigator.standalone === true;
  const ios = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.userAgent.includes('Macintosh') && navigator.maxTouchPoints > 1);
  const android = /Android/.test(navigator.userAgent);
  let install = null;
  if (!standalone && !window.chrome?.webview && (ios || android)) {
    install = el('section', {}, el('h3', { text: 'Instalar en tu pantalla de inicio' }), el('p', {
      text: ios ? 'En Safari, toca Compartir → Añadir a pantalla de inicio.' : 'En Chrome, abre el menú ⋮ → Añadir a pantalla de inicio o Instalar aplicación.',
    }));
  }
  const themePicker = choices([{ id: 'auto', name: 'Automático' }, { id: 'claro', name: 'Claro' }, { id: 'oscuro', name: 'Oscuro' }], theme.choice, (id) => theme.set(id), { label: 'Apariencia' });
  theme.listeners.add(() => themePicker.set(theme.choice));
  sheet.body.append(...[
    el('section', {}, el('h3', { text: 'Apariencia' }), themePicker),
    el('section', {}, el('h3', { text: 'Cristal' }), range, el('div', { class: 'ends muted' }, el('span', { text: 'Opaco' }), el('span', { text: 'Translúcido' }))),
    install,
    createUpdates()?.section,
    el('button', { type: 'button', class: 'button', text: 'Volver a ver la bienvenida', onclick: () => { sheet.close(); welcome(); } }),
    el('details', {}, el('summary', { text: 'Cómo se calculan las mezclas' }),
      el('p', { class: 'muted', text: 'Usamos el modelo de Kubelka-Munk, que calcula cuánta luz absorbe la pintura. Es una aproximación: tus tubos pueden variar según la marca y el pigmento.' })),
  ].filter(Boolean));
  bindClaritySlider(range);
  gear.addEventListener('click', () => sheet.open());
  if (!load('bienvenida', false)) welcome();
  return () => sheet.open();
}

function createWelcome() {
  const STEPS = [
    ['circulo', 'Elige un color del círculo', 'Gíralo con el dedo y mira qué colores combinan con él.'],
    ['mezclar', 'Mézclalo y mira qué pasa', 'Cambia las cantidades o píntalo sobre otro color.'],
    ['pintar', 'Pinta tu propia foto', 'La convierto en un dibujo y tú la pintas capa a capa.'],
  ];
  const sheet = createSheet('Bienvenida a CromaPaint', 'welcome');
  let at = 0;
  const next = el('button', { type: 'button', class: 'button primary' });
  const skip = el('button', { type: 'button', class: 'button plain', text: 'Saltar', onclick: () => sheet.close() });
  const stage = el('div', { class: 'welcome-step', 'aria-live': 'polite' });
  const show = () => {
    const [name, title, text] = STEPS[at];
    stage.replaceChildren(icon(name), el('p', { class: 'muted', text: `${at + 1} de ${STEPS.length}` }), el('h3', { text: title }), el('p', { text }));
    next.textContent = at === STEPS.length - 1 ? 'Empezar' : 'Siguiente';
    skip.style.visibility = at === STEPS.length - 1 ? 'hidden' : 'visible';
  };
  next.addEventListener('click', () => { if (at === STEPS.length - 1) sheet.close(); else { at++; show(); } });
  sheet.dialog.addEventListener('close', () => save('bienvenida', true));
  sheet.body.append(stage, next, skip);
  return () => { at = 0; show(); sheet.open(); next.focus(); };
}

// Soltar un archivo fuera de Pintar no debe abrirlo y sacar de la app.
for (const type of ['dragover', 'drop']) addEventListener(type, (event) => event.preventDefault());

boot().catch((error) => {
  console.error(error);
  document.querySelector('main').append(el('p', { class: 'fatal', role: 'alert', text: 'No se ha podido abrir CromaPaint. Comprueba la conexión y vuelve a cargar.' }));
});

if (location.protocol.startsWith('http') && 'serviceWorker' in navigator && !window.chrome?.webview) {
  addEventListener('load', () => navigator.serviceWorker.register('./sw.js', { updateViaCache: 'none' }).catch(() => {}));
}
