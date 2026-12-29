import { bytesToHex, inkFor } from '../color.js';
import { applyGlass, reducedMotion, supportsRefraction } from '../liquid-glass.js';
import { el, rich, icon, paintSwatch, choices } from '../ui.js';
import { load, save } from '../store.js';
import { Painter } from '../painter.js';
import { createZoom } from '../zoom.js';
import { reveal } from '../reveal.js';
import { SAMPLES, drawBall } from '../samples.js';

// Más resolución da más detalle; en el móvil se limita para no llenar la memoria.
const MAX = matchMedia('(pointer: coarse)').matches ? 960 : 1280;
const LAST = 6; // 0 mira, 1 a 5 capas, 6 listo
/** Cada material mezcla a su manera: partes en la paleta, agua en la acuarela, capas o pasadas en el papel. */
const UNITS = { acuarela: ['parte', 'partes'], lapices: ['capa', 'capas'], rotuladores: ['pasada', 'pasadas'] };
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
/** Qué paso de la guía personalizada acompaña a cada capa. */
const PERSONAL = ['observa', 'base', 'masas', 'sombras', 'acentos', null, 'final'];

function createEngine() {
  let worker;
  let next = 0;
  const waiting = new Map();
  const fail = () => {
    waiting.forEach(({ reject }) => reject(new Error('worker')));
    waiting.clear();
    worker?.terminate();
    worker = null;
  };
  return (type, payload) => new Promise((resolve, reject) => {
    if (!worker) {
      worker = new Worker(new URL('../worker.js', import.meta.url), { type: 'module' });
      worker.onmessage = ({ data }) => {
        const job = waiting.get(data.id);
        waiting.delete(data.id);
        if (data.error) job?.reject(new Error(data.error));
        else job?.resolve(data.result);
      };
      worker.onerror = fail;
    }
    waiting.set(++next, { resolve, reject });
    worker.postMessage({ id: next, type, payload });
  });
}

export function createPaint(ctx) {
  const engine = createEngine();
  const texts = ctx.content.studio;
  const { techniques, surfaces } = ctx.content.crafts;
  techniques.forEach((t) => { t.opaque = t.id === 'oleo' || t.id === 'acrilico'; });
  let data = null;
  let painter = null;
  let at = 0;
  let well = 0;
  let set = load('pinturas', 'basicas');
  let craft = techniques.some((t) => t.id === load('tecnica', '')) ? load('tecnica') : 'oleo';
  let surface = load('soporte', '');
  let loadToken = 0;
  let replaying = 0;
  let hand = null;
  const technique = () => techniques.find((t) => t.id === craft);
  const fixSurface = () => { if (!technique().surfaces.includes(surface)) [surface] = technique().surfaces; };
  fixSurface();
  const painting = () => at >= 1 && at < LAST;
  const phaseText = (n) => (n === 0 ? texts.mira : n === LAST ? texts.listo : technique().phases[['base', 'color', 'sombras', 'luces', 'detalles'][n - 1]]);

  // ---------------------------------------------------------------- Entrada: un cuadro que se pinta solo
  const file = el('input', { type: 'file', accept: 'image/*', class: 'sr-only', tabindex: -1, 'aria-hidden': 'true' });
  file.addEventListener('change', () => { if (file.files[0]) openFile(file.files[0]); file.value = ''; });
  const status = el('p', { class: 'status', role: 'status' });
  const demo = el('canvas', { class: 'demo-canvas', width: 480, height: 360, role: 'img', 'aria-label': 'Demostración: un paisaje que se pinta por capas con distintos materiales' });
  const demoBrush = brushMark();
  const demoLabel = el('span', { class: 'canvas-chip', 'aria-hidden': 'true' });
  const demoFrame = el('div', { class: 'easel' }, demo, demoBrush.el, demoLabel);
  const pickButton = el('button', { type: 'button', class: 'button primary big', onclick: () => file.click() }, icon('foto'), 'Elegir una foto');
  const door = el('div', { class: 'door' }, demoFrame,
    el('div', { class: 'door-text' },
      el('h1', { text: 'Pinta tu foto' }),
      el('p', { text: 'La convierto en un dibujo y tú la pintas con el dedo, capa a capa. Con óleo, acuarela, lápices…' }),
      pickButton,
      el('p', { class: 'muted hint', text: 'O empieza con uno de estos:' }),
      el('div', { class: 'samples' }, SAMPLES.map((sample) => {
        const thumb = sample.draw(240);
        thumb.setAttribute('aria-hidden', 'true');
        return el('button', { type: 'button', onclick: () => start(Promise.resolve(sample.draw(1200))) }, thumb, el('span', { text: sample.name }));
      })),
      el('p', { class: 'muted private' }, icon('candado'), 'La foto no sale de tu dispositivo.')));
  const busy = el('div', { class: 'studio-busy', role: 'status', hidden: true }, el('span', { class: 'drops', 'aria-hidden': 'true' }, el('i'), el('i'), el('i')), el('p', { text: 'Preparando tu dibujo…' }));

  /** Pincel que se ve moverse cuando la app pinta sola. Solo cambia transform. */
  function brushMark() {
    const node = el('span', { class: 'brush', 'aria-hidden': 'true' }, icon('pincel'));
    return {
      el: node,
      for: (canvas) => (x, y, hex) => {
        node.classList.toggle('on', x !== null);
        if (x === null) return;
        node.style.color = hex;
        const scale = canvas.clientWidth / canvas.width;
        node.style.transform = `translate3d(${x * scale}px, ${y * scale}px, 0) scale(var(--iz, 1))`;
      },
    };
  }

  const madeStages = new Map();
  const stagesOf = (key, id, base) => {
    const name = `${key} ${id} ${base}`;
    if (!madeStages.has(name)) madeStages.set(name, engine('stages', { key, technique: id, surface: base }).catch((error) => { madeStages.delete(name); throw error; }));
    return madeStages.get(name);
  };

  let demoRun = 0;
  async function playDemo() {
    const run = ++demoRun;
    const alive = () => run === demoRun && !root.hidden && !door.hidden;
    try {
      const own = await analyze(SAMPLES[0].draw(480), 480, 'portada');
      const auto = new Painter(demo, own, { onBrush: demoBrush.for(demo) });
      for (let k = 0; alive(); k = (k + 1) % techniques.length) {
        const t = techniques[k];
        auto.load(await stagesOf('portada', t.id, t.surfaces[0]));
        if (!k) paintCrafts().catch(() => {}); // así están listas al elegir la foto
        if (!alive()) break;
        if (reducedMotion()) { demoLabel.textContent = t.name; auto.still(auto.finished); return; }
        for (let n = 0; n < auto.layers.length && alive(); n++) {
          demoLabel.textContent = `${t.name} · ${Object.values(t.phases)[n].name}`;
          auto.show(n);
          await pause(350);
          for (let z = 0; z < auto.layer.wells.length && alive(); z++) { auto.fill(z, null, 620); await pause(210); }
          await pause(750);
        }
        await pause(1500);
      }
      auto.stop();
    } catch (error) { console.warn(error); /* Es un extra: sin ella, los botones siguen ahí. */ }
  }

  // ---------------------------------------------------------------- Taller
  const canvas = el('canvas', { class: 'work', tabindex: 0, role: 'img' });
  const hatch = el('canvas', { class: 'zone', 'aria-hidden': 'true' });
  const photo = el('canvas', { class: 'compare-photo', 'aria-hidden': 'true' });
  const veil = el('canvas', { class: 'zone veil', 'aria-hidden': 'true' });
  const values = el('canvas', { class: 'values', 'aria-hidden': 'true' });
  const divider = el('span', { class: 'divider', 'aria-hidden': 'true' });
  const marks = el('div', { class: 'marks', 'aria-hidden': 'true' });
  const brush = brushMark();
  const frame = el('div', { class: 'easel' }, canvas, photo, values, veil, hatch, marks, divider, brush.el);
  const peek = el('button', { type: 'button', class: 'tool', 'aria-pressed': false }, icon('ojo'), el('span', { text: 'Ver la foto' }));
  const erase = el('button', { type: 'button', class: 'tool', onclick: () => { painter.clear(); choose(0); refresh(); } }, icon('deshacer'), el('span', { text: 'Rehacer capa' }));
  const leave = el('button', { type: 'button', class: 'tool', onclick: () => reset() }, icon('cerrar'), el('span', { text: 'Otra foto' }));
  const guide = el('button', { type: 'button', class: 'tool', 'aria-pressed': true, onclick: () => setGuide(!guided) }, icon('foco'), el('span', { text: 'Solo mi zona' }));
  let guided = load('foco', true);
  function setGuide(on) { guided = on; save('foco', on); guide.setAttribute('aria-pressed', on); frame.classList.toggle('unveiled', !on); }

  // ---------- acercar
  const podButton = (name, label, onclick) => el('button', { type: 'button', 'aria-label': label, title: label, onclick }, icon(name));
  const toZone = podButton('diana', 'Ir a lo que falta por pintar', () => focusZone());
  const grab = podButton('mano', 'Mover el cuadro', () => setGrab(!grabbing));
  const level = el('button', { type: 'button', class: 'level', 'aria-label': 'Ver el cuadro entero', title: 'Ver el cuadro entero', onclick: () => zoom.reset() });
  const pod = el('div', { class: 'pod', role: 'group', 'aria-label': 'Acercar el cuadro' }, toZone, grab, podButton('quitar', 'Alejar', () => zoom.step(1 / 1.6)), level, podButton('mas', 'Acercar', () => zoom.step(1.6)));
  const hint = el('p', { class: 'canvas-chip zoom-hint', 'aria-hidden': 'true', hidden: true });
  const view = el('div', { class: 'window' }, frame, hint);
  let grabbing = false;
  function setGrab(on) { grabbing = on; grab.setAttribute('aria-pressed', on); view.classList.toggle('grabbing', on); }
  const zoom = createZoom(view, frame, (z) => {
    level.textContent = `${Math.round(z * 100)} %`;
    level.disabled = z === 1;
    view.parentNode?.parentNode?.classList.toggle('near', z > 1);
    grab.hidden = z === 1;
    if (z === 1) setGrab(false);
    else if (!hint.hidden) { hint.hidden = true; save('zoom-visto', true); }
  });
  zoom.reset(false);
  const share01 = (isle) => ({ left: isle.left / data.width, right: isle.right / data.width, top: isle.top / data.height, bottom: isle.bottom / data.height });
  /** Acerca el cuadro al siguiente trozo que falta de este color. */
  function focusZone() {
    const [isle] = painter.left(well);
    if (isle) zoom.fit(share01(isle));
  }
  /** Con el cuadro acercado, acompaña al color: si nada de lo que falta está a la vista, va hasta allí. */
  function follow() {
    if (zoom.z === 1 || !painting() || hand) return;
    const missing = painter.left(well);
    if (missing.length && !missing.some((isle) => zoom.sees((isle.x + 0.5) / data.width, (isle.y + 0.5) / data.height))) focusZone();
  }
  const tools = el('div', { class: 'easel-tools' }, peek, guide, erase, leave);
  const dock = el('div', { class: 'dock' });
  const bench = el('div', { class: 'bench' }, view, tools, dock);
  // En pantallas estrechas los mandos van en una fila bajo el cuadro, para no taparlo.
  const wide = matchMedia('(min-width: 900px)');
  setGuide(guided);

  const path = el('ol', { class: 'path' }, Array.from({ length: LAST + 1 }, (_, n) => el('li', {}, el('button', { type: 'button', onclick: () => go(n) }, el('i', {}, icon('hecho')), el('span')))));
  // ---------- pasos en el móvil: círculos sueltos de cristal
  const round = (name, label, cls, onclick) => el('button', { type: 'button', class: `orb ${cls}`, 'aria-label': label, onclick }, icon(name));
  const goBack = round('atras', 'Paso anterior', 'back', () => go(at - 1));
  const goOn = round('siguiente', 'Paso siguiente', 'on', () => go(at + 1));
  const more = round('puntos', 'Todos los pasos', 'more', () => openMenu(!menuOpen));
  const stepItems = ['ojo', 'cubo', 'pincel', 'luna', 'sol', 'diana', 'hecho'].map((name, n) => el('button', { type: 'button', role: 'menuitemradio', style: `--n:${LAST - n}`, onclick: () => { openMenu(false); go(n); } }, el('span'), el('i', { class: 'orb' }, icon(name))));
  const askItem = el('button', { type: 'button', role: 'menuitem', style: `--n:${LAST + 1}`, onclick: () => { openMenu(false); ctx.ask(); } }, el('span', { text: 'Preguntar' }), el('i', { class: 'orb' }, icon('charla')));
  const stepMenu = el('div', { class: 'step-menu', role: 'menu', 'aria-label': 'Pasos del cuadro' }, askItem, stepItems);
  const scrim = el('div', { class: 'step-scrim', 'aria-hidden': 'true', onclick: () => openMenu(false) });
  const stepNav = el('nav', { class: 'step-nav', 'aria-label': 'Pasos' }, scrim, goBack, goOn, stepMenu, more);
  document.body.append(stepNav);
  more.setAttribute('aria-haspopup', 'menu');
  let menuOpen = false;
  function openMenu(on) {
    if (menuOpen === on) return;
    menuOpen = on;
    stepNav.classList.toggle('open', on);
    more.setAttribute('aria-expanded', on);
    stepMenu.inert = !on;
    if (on) stepItems[at].focus({ preventScroll: true }); else if (stepMenu.contains(document.activeElement)) more.focus({ preventScroll: true });
  }
  stepMenu.inert = true;
  more.setAttribute('aria-expanded', false);
  stepNav.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') openMenu(false);
    const move = { ArrowDown: 1, ArrowUp: -1 }[event.key];
    const items = [...stepMenu.children];
    const now = items.indexOf(document.activeElement);
    if (!move || now < 0) return;
    event.preventDefault();
    items[(now + move + items.length) % items.length].focus();
  });
  [goBack, goOn, more].forEach((node) => applyGlass(node, { edge: 18, bend: 28 }));
  // Donde la lente se dibuja a mano, siete más serían demasiado: los del menú llevan solo desenfoque.
  [askItem, ...stepItems].forEach((node) => applyGlass(node.lastChild, { edge: 16, bend: 26, lens: supportsRefraction() }));
  const here = el('button', { type: 'button', class: 'here', onclick: () => side.scrollIntoView({ behavior: ctx.smooth(), block: 'start' }) }, el('strong'), el('span', {}, el('span'), icon('abajo')));
  const order = el('p', { class: 'order muted' });
  const title = el('h2');
  const text = el('p', { class: 'coach-text', 'aria-live': 'polite' });
  const wells = el('div', { class: 'wells', role: 'radiogroup', 'aria-label': 'Colores de esta capa' });
  const recipe = el('div', { class: 'mixing', 'aria-live': 'polite' });
  const task = el('div', { class: 'task', role: 'status' });
  const compare = el('input', { type: 'range', class: 'glass-slider', min: 0, max: 100, value: 50, 'aria-label': 'Comparar tu cuadro con la foto' });
  const compareBox = el('div', { class: 'range' }, compare, el('div', { class: 'ends muted' }, el('span', { text: 'Tu cuadro' }), el('span', { text: 'Foto' })));
  const fillOne = el('button', { type: 'button', class: 'button', onclick: () => painter.fill(well) }, icon('cubo'), 'Rellenar');
  const replay = el('button', { type: 'button', class: 'button', onclick: () => play() }, icon('repetir'), 'Repetir');
  const keep = el('button', { type: 'button', class: 'button', onclick: () => share() }, icon('guardar'), 'Guardar');
  const next = el('button', { type: 'button', class: 'button primary', onclick: () => (at === LAST ? reset() : go(at + 1)) });

  // ---------- material y soporte
  const crafts = el('div', { class: 'crafts', role: 'radiogroup', 'aria-label': 'Material' }, techniques.map((t) => el('button', {
    type: 'button', role: 'radio', 'data-id': t.id, onclick: () => setCraft(t.id),
  }, el('canvas', { width: 180, height: 120, 'aria-hidden': 'true' }), el('span', { text: t.name }))));
  crafts.addEventListener('keydown', (event) => {
    const move = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[event.key];
    if (!move) return;
    event.preventDefault();
    const n = (techniques.indexOf(technique()) + move + techniques.length) % techniques.length;
    setCraft(techniques[n].id);
    crafts.children[n].focus();
  });
  const craftText = el('p', { class: 'muted' });
  const surfaceSlot = el('div');
  const chooser = el('div', { class: 'chooser' }, crafts, craftText, surfaceSlot);
  function setCraft(id) {
    craft = id;
    save('tecnica', id);
    fixSurface();
    showCraft();
  }
  function showCraft() {
    [...crafts.children].forEach((button) => { const on = button.dataset.id === craft; button.setAttribute('aria-checked', on); button.tabIndex = on ? 0 : -1; });
    const about = () => { craftText.textContent = `${technique().text} ${surfaces.find((s) => s.id === surface).text}`; };
    surfaceSlot.replaceChildren(choices(surfaces.filter((s) => technique().surfaces.includes(s.id)), surface, (id) => { surface = id; save('soporte', id); about(); prepare(); }, { label: 'Soporte' }));
    about();
    namePath();
    prepare();
    if (at === 0) teach();
  }
  function namePath() { [...path.children].forEach((item, n) => { item.querySelector('span').textContent = stepItems[n].firstChild.textContent = phaseText(n).name; }); }
  /** Deja las capas hechas mientras se elige: al empezar ya están. */
  function prepare() { arrival.then(() => { if (data) stagesOf('foto', craft, surface).catch(() => {}); }); }
  let arrival = Promise.resolve(); // mientras llega el cuadro no se calcula nada más
  let muestra;
  /** La bola de muestra, pintada de verdad con cada material. */
  const sample = () => (muestra ??= analyze(drawBall(), 300, 'muestra'));
  async function paintCrafts() {
    if (paintCrafts.done) return;
    paintCrafts.done = true;
    await sample();
    for (const [n, t] of techniques.entries()) {
      const stages = await stagesOf('muestra', t.id, t.surfaces[0]);
      const picture = el('canvas', { width: 300, height: 200 });
      picture.getContext('2d').putImageData(new ImageData(stages.phases[2].image, 300, 200), 0, 0);
      crafts.children[n].firstChild.getContext('2d').drawImage(picture, 62, 28, 174, 116, 0, 0, 180, 120);
    }
  }

  const actions = el('div', { class: 'actions' }, fillOne, replay, keep, next);
  const coach = el('div', { class: 'coach' }, order, title, text);
  const steps = el('div', { class: 'panel-body' });
  const taskRow = el('div', { class: 'task-row' });
  const endRow = el('div', { class: 'end-row' });
  const panel = el('section', { class: 'panel', 'aria-label': 'Paso actual' }, steps, actions);
  const lesson = el('div', { class: 'lesson' });
  const tips = el('section', { class: 'tips', 'aria-label': 'Consejos y trucos' }, el('h2', {}, icon('bombilla'), 'Consejos y trucos'), lesson);
  const ambient = el('canvas', { class: 'ambient', width: 96, height: 72, 'aria-hidden': 'true' });
  const side = el('div', { class: 'side' }, panel, tips);
  const studio = el('div', { class: 'studio', hidden: true }, ambient, path, bench, side);
  // En grande, el paso va en su panel y los mandos flotan sobre la mesa. En el móvil, lo que se toca al
  // pintar flota bajo el cuadro, y la mezcla y los consejos esperan más abajo.
  let clearGlass = [];
  const settle = () => {
    clearGlass.forEach((remove) => remove());
    clearGlass = [];
    openMenu(false);
    if (wide.matches) {
      view.append(pod);
      steps.append(coach, chooser, compareBox, wells, task, recipe);
      actions.append(fillOne, replay, keep, next);
      clearGlass = [path, tools, pod].map((node) => applyGlass(node, { edge: 18, bend: 30 }));
    } else {
      tools.insertBefore(pod, leave);
      steps.append(coach, recipe);
      taskRow.append(task, fillOne);
      endRow.append(replay, keep);
      dock.append(chooser, compareBox, endRow, taskRow, wells, here);
    }
  };
  wide.addEventListener('change', settle);
  settle();
  new ResizeObserver(() => { if (dock.offsetHeight) studio.style.setProperty('--dock', `${dock.offsetHeight}px`); }).observe(dock);

  // ---------- la lección bajo el cuadro
  const card = (name, heading, iconName, ...body) => el('article', { class: `tile ${name}` }, el('h3', {}, icon(iconName), heading), body);
  let gestureRun = 0;
  function gestureCard(n) {
    const small = el('canvas', { width: 300, height: 200, role: 'img', 'aria-label': `Muestra de la capa ${phaseText(n).name} en ${technique().name}` });
    const tip = brushMark();
    const again = el('button', { type: 'button', class: 'button small', onclick: () => run() }, icon('repetir'), 'Ver otra vez');
    let auto;
    const run = async () => {
      const mine = ++gestureRun;
      const alive = () => mine === gestureRun && small.isConnected && !root.hidden;
      await sample();
      const stages = await stagesOf('muestra', craft, technique().surfaces.includes(surface) ? surface : technique().surfaces[0]);
      if (!alive()) return;
      auto ??= new Painter(small, { width: 300, height: 200 }, { onBrush: tip.for(small) });
      if (!auto.layers.length) auto.load(stages);
      auto.clearAll();
      auto.show(n - 1);
      await pause(500);
      for (let z = 0; z < auto.layer.wells.length && alive(); z++) { auto.fill(z, null, 1100); await pause(650); }
    };
    // Se mueve solo cuando se ve: abajo del todo no gasta nada.
    const watch = new IntersectionObserver(([entry]) => { if (entry.isIntersecting) { watch.disconnect(); run(); } }, { threshold: 0.4 });
    watch.observe(small);
    return el('article', { class: 'tile gesture' }, el('div', { class: 'easel' }, small, tip.el), el('div', {}, el('h3', { text: 'Así se ve el gesto' }), el('p', { class: 'muted', text: `${technique().name}, capa «${phaseText(n).name}».` }), again));
  }
  const list = (tag, cls, items) => el(tag, { class: cls }, items);
  const personal = (n) => {
    const step = data.steps.find((s) => s.id === PERSONAL[n]);
    // En las capas solo interesan las frases con los colores de esta foto.
    const lines = (step?.how ?? []).filter((line) => !painting() || (line.includes('**') && !line.includes('se seque')));
    return lines.length > 0 && card('mine', 'En tu imagen', 'ojo', list('ul', 'how', lines.map((line) => rich('li', line))));
  };
  const paletteCard = () => card('palette', 'Los colores de tu imagen', 'mezclar', el('ul', {}, data.palette.slice(0, 10).map((c) => el('li', {}, paintSwatch(c.hex), el('span', { text: c.name }), el('small', { class: 'muted', text: `${Math.max(1, Math.round(c.share * 100))} %` })))));
  const needCard = () => card('need', `Qué necesitas para ${technique().name.toLowerCase()}`, 'cubo', list('ul', 'need-list', technique().need.map((item) => el('li', {}, icon('hecho'), item))));
  // Cada consejo aparece al llegar a él.
  const arrive = new IntersectionObserver((entries) => entries.filter((e) => e.isIntersecting).forEach(({ target }, i) => {
    arrive.unobserve(target);
    target.classList.remove('waiting');
    target.animate([{ opacity: 0, transform: 'translateY(28px) scale(0.97)' }, { opacity: 1, transform: 'none' }], { duration: 560, delay: i * 60, easing: 'cubic-bezier(0.16, 1, 0.3, 1)', fill: 'backwards' });
  }), { threshold: 0.08 });
  function teach() {
    if (!data) return;
    gestureRun++;
    const f = phaseText(at);
    const tiles = at === 0 ? [personal(0), paletteCard(), needCard()]
      : at === LAST ? [
        card('steps', 'Llévalo al papel o al lienzo', 'pintar', list('ol', 'steps-list', Object.values(technique().phases).map((p) => el('li', {}, el('strong', { text: p.title }), el('span', { text: p.how[0].text }))))),
        needCard(), personal(LAST), paletteCard()]
      : [
        gestureCard(at),
        card('steps', 'Paso a paso', 'pintar', list('ol', 'steps-list', f.how.map((h) => el('li', {}, el('strong', { text: h.title }), el('span', { text: h.text }))))),
        card('tip', 'Truco', 'bombilla', el('p', { text: f.tip })),
        card('mistake', 'Si algo sale mal', 'aviso', el('p', { text: f.mistake })),
        card('why', 'Por qué funciona', 'aprender', el('p', { text: f.why })),
        // La base clara de acuarela, lápices y rotuladores no usa el color contrario.
        !(at === 1 && !technique().opaque) && personal(at)];
    lesson.replaceChildren(...tiles.filter(Boolean));
    lesson.scrollTop = 0;
    arrive.disconnect();
    if (!reducedMotion()) [...lesson.children].forEach((tile) => { tile.classList.add('waiting'); arrive.observe(tile); });
  }

  // ---------- receta en gotas
  const names = (items) => {
    const [one, many] = UNITS[craft] ?? ['parte', 'partes'];
    return new Intl.ListFormat('es').format(items.map((i) => `${i.parts} ${i.parts === 1 ? one : many} de ${i.name.toLowerCase()}`));
  };
  /** Traduce una receta de pinturas al material elegido. Devuelve lo que se mezcla y una nota. */
  function translate(items) {
    if (technique().opaque || !items.some((i) => i.id)) return [items, ''];
    const plain = items.map((i) => ({ ...i, name: i.name.split(' ')[0] }));
    const white = plain.find((i) => i.id === 'blanco');
    if (craft === 'acuarela') return [plain.map((i) => (i === white ? { ...i, name: 'agua', hex: '#dcebf2' } : i)), ''];
    const rest = plain.filter((i) => i !== white);
    if (!white || !rest.length) return [plain, ''];
    const total = plain.reduce((sum, i) => sum + i.parts, 0);
    const soft = white.parts / total > 0.6;
    return [rest, craft === 'lapices' ? (soft ? '. Aprieta muy poco: el papel hace de blanco' : '. Deja ver algo de papel') : (soft ? '. Usa la versión más clara de cada tono' : '. Usa tonos medios')];
  }
  function drops(items, hex) {
    return el('div', { class: 'drops-row' },
      el('div', { class: 'drops-in', role: 'img', 'aria-label': names(items) }, items.flatMap((item, n) => [
        n > 0 && el('b', { text: '+' }),
        el('span', { class: 'pile' }, Array.from({ length: Math.min(item.parts, 12) }, () => el('i', { style: `background:${item.hex}` }))),
      ])),
      el('b', { text: '=' }), el('i', { class: 'drop-out', style: `background:${hex}` }));
  }
  let recipeToken = 0;
  async function showRecipe(color) {
    const mine = ++recipeToken;
    const own = color.formula;
    const head = el('div', { class: 'mixing-head' }, el('strong', { text: painting() ? 'Cómo se mezcla' : color.name }), own
      ? null
      : choices([{ id: 'basicas', name: '4 colores' }, { id: 'completas', name: '8 colores' }], set, (id) => { set = id; save('pinturas', id); showRecipe(color); }, { label: 'Pinturas que tengo', cls: 'segmented mini' }));
    const put = (raw, hex, error = 0) => {
      const [items, note] = translate(raw);
      recipe.replaceChildren(head, drops(items, hex),
      el('p', { class: 'muted', text: `${names(items)}${note}${error > 6 ? '. Se acerca, pero no es igual.' : '.'}` }));
    };
    if (own) { put(own, color.mixed, color.error); return; }
    if (!recipe.querySelector('.drops-row')) recipe.replaceChildren(head);
    try {
      const [found] = await engine('recipes', { colors: [color.hex], set });
      if (mine !== recipeToken) return;
      const paint = (id) => ctx.content.paints.find((p) => p.id === id);
      put(found.items.map((i) => ({ ...i, hex: paint(i.id).hex })), found.hex, found.error);
    } catch {
      if (mine === recipeToken) recipe.replaceChildren(head, el('p', { class: 'muted', text: 'No se ha podido calcular la mezcla.' }));
    }
  }

  // ---------- pocillos y números
  function buildWells() {
    const { wells: colors } = painter.layer;
    wells.replaceChildren(...colors.map((c, n) => el('button', {
      type: 'button', role: 'radio', style: `--paint:${c.hex};--ink:${inkFor(c.hex)};--n:${n}`, onclick: () => choose(n),
    }, el('i', {}, el('span', { text: n + 1 }), icon('hecho')))));
  }
  /** Un número en cada trozo del color elegido. Los demás no se marcan: solo se señala lo que toca. */
  function number() {
    const missing = painter.left(well);
    // Con muchos trozos pequeños, un punto señala sin tapar.
    marks.classList.toggle('dots', missing.length > 3);
    marks.replaceChildren(...missing.map((isle) => Object.assign(el('span', {
      class: 'on', style: `left:${((isle.x + 0.5) / data.width) * 100}%;top:${((isle.y + 0.5) / data.height) * 100}%`, text: well + 1,
    }), { isle })));
  }
  function tell() {
    const color = painter.layer.wells[well];
    const missing = painter.left(well).length;
    task.hidden = painter.complete;
    const under = color.of && at === 1 && technique().opaque ? `, debajo de ${color.of}` : '';
    task.replaceChildren(el('i', { style: `background:${color.hex};color:${inkFor(color.hex)}`, text: well + 1 }), el('div', {},
      el('strong', {}, el('span', { text: color.name }), under && el('small', { text: under })),
      el('span', { text: missing === 0 ? 'Hecho. Elige otro color.' : missing === 1 ? 'Pinta la zona de rayas.' : `Pinta las rayas: ${missing} zonas.` })));
  }
  wells.addEventListener('keydown', (event) => {
    const move = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[event.key];
    if (!move) return;
    event.preventDefault();
    choose((well + move + wells.children.length) % wells.children.length);
    wells.children[well].focus();
  });
  function choose(n) {
    well = n;
    const button = wells.children[n];
    if (button) wells.scrollTo({ left: button.offsetLeft - wells.clientWidth / 2 + button.offsetWidth / 2, behavior: ctx.smooth() });
    showRecipe(painter.layer.wells[n]);
    painter.mark(n);
    number();
    if (!painter.layer.done[n] && !reducedMotion()) hatch.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 260, easing: 'ease-out' });
    refresh();
    follow();
  }

  function refresh() {
    const layer = painting() ? painter.layer : null;
    if (layer) [...wells.children].forEach((button, n) => {
      button.setAttribute('aria-checked', n === well);
      button.tabIndex = n === well ? 0 : -1;
      button.classList.toggle('done', layer.done[n]);
      button.setAttribute('aria-label', `${n + 1}, ${layer.wells[n].name}${layer.done[n] ? ', pintado' : ''}`);
    });
    if (layer) { [...marks.children].forEach((mark) => mark.classList.toggle('gone', mark.isle.done || layer.done[well])); tell(); toZone.disabled = layer.done[well]; }
    const ready = layer && painter.complete;
    const f = phaseText(at);
    text.textContent = ready ? f.done : f.text;
    panel.classList.toggle('ready', !!ready);
    fillOne.disabled = !!layer?.done[well];
    goBack.disabled = at === 0;
    goOn.disabled = at === LAST;
    goOn.classList.toggle('ready', !!ready || at === 0);
    [...path.children].forEach((item, n) => {
      const finished = n === 0 ? at > 0 : n < LAST && !!painter.layers[n - 1]?.done.every(Boolean);
      item.classList.toggle('done', finished && n !== at);
      stepItems[n].classList.toggle('done', finished && n !== at);
      stepItems[n].setAttribute('aria-checked', n === at);
      stepItems[n].setAttribute('aria-label', `${phaseText(n).name}${finished && n !== at ? ', hecho' : ''}`);
      item.firstChild.setAttribute('aria-current', n === at ? 'step' : 'false');
    });
  }

  const split = () => {
    compare.style.setProperty('--value', `${compare.value}%`);
    divider.style.opacity = compare.value % 100 ? 1 : 0;
    divider.style.transform = `translate3d(${((100 - compare.value) / 100) * frame.clientWidth}px, 0, 0) scaleX(var(--iz, 1))`;
    photo.style.clipPath = `inset(0 0 0 ${100 - compare.value}%)`;
  };
  compare.addEventListener('input', split);
  new ResizeObserver(() => { if (at === LAST) split(); }).observe(frame);

  let going = 0;
  async function go(n) {
    if (!data || n < 0 || n > LAST) return;
    const mine = ++going;
    replaying++;
    if (n > 0) {
      let stages;
      const wait = setTimeout(() => next.setAttribute('aria-busy', true), 120);
      try { stages = await stagesOf('foto', craft, surface); } catch { status.textContent = 'No se han podido preparar las capas. Vuelve a intentarlo.'; } finally { clearTimeout(wait); next.removeAttribute('aria-busy'); }
      if (!stages || mine !== going || !data) return;
      if (painter.stages !== stages) painter.load(stages);
    }
    const before = at;
    at = n;
    peekAt(false);
    const layered = painting();
    frame.dataset.mode = panel.dataset.mode = n === 0 ? 'look' : layered ? 'paint' : 'done';
    title.textContent = phaseText(n).title;
    order.textContent = layered ? `Capa ${n} de ${LAST - 1}` : '';
    here.firstChild.textContent = layered ? `${phaseText(n).name} ${n}/${LAST - 1}` : phaseText(n).name;
    here.lastChild.firstChild.textContent = 'Consejos';
    if (before !== n && scrollY > 0) window.scrollTo({ top: 0, behavior: ctx.smooth() });
    steps.scrollTop = 0;
    wells.hidden = recipe.hidden = fillOne.hidden = hatch.hidden = veil.hidden = marks.hidden = erase.hidden = task.hidden = guide.hidden = toZone.hidden = !layered;
    if (before !== n) zoom.reset(before !== null);
    chooser.hidden = n !== 0;
    values.style.opacity = 0;
    peek.lastChild.textContent = n === 0 ? 'Entrecerrar los ojos' : 'Ver la foto';
    compareBox.hidden = divider.hidden = replay.hidden = keep.hidden = n !== LAST;
    photo.style.clipPath = '';
    recipe.replaceChildren();
    next.replaceChildren(...(n === LAST ? ['Pintar otra'] : [n === 0 ? 'Empezar a pintar' : n === 5 ? 'Terminar' : 'Siguiente capa', icon('siguiente')]));
    canvas.setAttribute('aria-label', layered ? `Tu cuadro, capa ${phaseText(n).name}. Intro rellena la zona elegida.` : phaseText(n).title);
    if (n === 0) painter.still(photo);
    else if (n === LAST) { painter.still(painter.finished); compare.value = 50; split(); }
    else {
      painter.show(n - 1);
      buildWells();
      choose(Math.max(0, painter.layer.done.indexOf(false)));
    }
    refresh();
    teach();
    if (layered && !load('zoom-visto', false)) {
      hint.textContent = matchMedia('(pointer: coarse)').matches ? 'Pellizca con dos dedos para acercar' : 'Usa la rueda del ratón para acercar';
      hint.hidden = false;
    } else hint.hidden = true;
    if (before !== n && !reducedMotion()) {
      (wide.matches ? [...steps.children, actions] : [...dock.children]).filter((c) => !c.hidden).forEach((c, i) => c.animate([{ opacity: 0, transform: 'translateY(10px)' }, { opacity: 1, transform: 'none' }], { duration: 380, delay: i * 40, easing: 'cubic-bezier(0.16, 1, 0.3, 1)', fill: 'backwards' }));
      if (n === LAST) { frame.classList.remove('shine'); void frame.offsetWidth; frame.classList.add('shine'); }
    }
    const spot = path.children[n];
    path.scrollTo({ left: spot.offsetLeft - path.clientWidth / 2 + spot.offsetWidth / 2, behavior: ctx.smooth() });
  }

  /** Repite el cuadro entero, capa a capa. */
  async function play() {
    const run = ++replaying;
    const alive = () => run === replaying && !root.hidden && at === LAST;
    compare.value = 0;
    split();
    replay.disabled = true;
    painter.clearAll();
    for (let n = 0; n < painter.layers.length && alive(); n++) {
      text.textContent = `${phaseText(n + 1).name}: ${phaseText(n + 1).title.toLowerCase()}`;
      painter.show(n);
      await pause(260);
      for (let k = 0; k < painter.layer.wells.length && alive(); k++) { painter.fill(k, null, 700); await pause(170); }
      await pause(760);
    }
    replay.disabled = false;
    if (!alive()) return;
    painter.still(painter.finished);
    refresh();
  }

  async function share() {
    const blob = await new Promise((resolve) => painter.finished.toBlob(resolve, 'image/png'));
    const image = new File([blob], 'mi-cuadro-cromapaint.png', { type: 'image/png' });
    // En iPhone, guardar pasa por la hoja de compartir.
    if (matchMedia('(pointer: coarse)').matches && navigator.canShare?.({ files: [image] })) {
      try { await navigator.share({ files: [image] }); } catch { /* cancelado */ }
      return;
    }
    const link = el('a', { href: URL.createObjectURL(blob), download: image.name });
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 4000);
  }

  // ---------- la mano
  const place = (event) => {
    const box = canvas.getBoundingClientRect();
    return [((event.clientX - box.left) / box.width) * data.width, ((event.clientY - box.top) / box.height) * data.height];
  };
  const inside = ([x, y]) => x >= 0 && y >= 0 && x < data.width && y < data.height;
  let trail = [];
  let trailFrame = 0;
  // Un trazo por fotograma, con todos los puntos que haya dado el ratón o el dedo.
  const flush = () => {
    trailFrame = 0;
    if (trail.length < 2 || !painting() || !hand) return;
    painter.stroke(trail, hand.color, 1 / zoom.z ** 0.8);
    trail = [trail.at(-1)];
  };
  const fingers = new Map();
  let pinch = null;
  let space = false;
  const drop = () => { cancelAnimationFrame(trailFrame); flush(); hand = null; trail = []; bench.classList.remove('busy-hand'); };
  const spread = () => { const [a, b] = [...fingers.values()]; return { gap: Math.hypot(a[0] - b[0], a[1] - b[1]) || 1, x: (a[0] + b[0]) / 2, y: (a[1] + b[1]) / 2 }; };
  canvas.addEventListener('pointerdown', (event) => {
    if (!data) return;
    if (event.pointerType === 'touch') {
      fingers.set(event.pointerId, [event.clientX, event.clientY]);
      canvas.setPointerCapture(event.pointerId);
      // Dos dedos: acercar y mover. Lo que estuviera pintando el primero se deja ahí.
      if (fingers.size === 2) { if (hand) drop(); pinch = { ...spread(), z: zoom.z }; }
      if (fingers.size > 1 || pinch) return;
    }
    const move = event.button === 1 || (event.button === 0 && (grabbing || space || (at === 0 && zoom.z > 1)));
    if ((event.button !== 0 && !move) || hand) return;
    if (event.button === 1) event.preventDefault();
    const point = place(event);
    canvas.setPointerCapture(event.pointerId);
    const start = [event.clientX, event.clientY];
    if (move || at === 0) { hand = { id: event.pointerId, start, last: start, point, pan: move, pick: at === 0 && event.button === 0 }; return; }
    if (at === LAST) { hand = { id: event.pointerId, split: true }; dragSplit(event); return; }
    // El color solo cambia con un toque: empezar el trazo un poco fuera no lo pierde.
    hand = { id: event.pointerId, start, point, touched: inside(point) ? painter.wellAt(...point) : -1, moved: false, color: well };
    trail = [point];
    bench.classList.add('busy-hand');
  });
  canvas.addEventListener('pointermove', (event) => {
    if (fingers.has(event.pointerId)) {
      fingers.set(event.pointerId, [event.clientX, event.clientY]);
      if (pinch && fingers.size === 2) {
        const now = spread();
        zoom.pan(now.x - pinch.x, now.y - pinch.y);
        zoom.at(now.x, now.y, zoom.z * (now.gap / pinch.gap));
        Object.assign(pinch, now);
      }
      if (pinch) return;
    }
    if (event.pointerId !== hand?.id) return;
    if (hand.split) { dragSplit(event); return; }
    if (!hand.moved && Math.hypot(event.clientX - hand.start[0], event.clientY - hand.start[1]) < 5) return;
    hand.moved = true;
    if (hand.last) {
      if (hand.pan) zoom.pan(event.clientX - hand.last[0], event.clientY - hand.last[1]);
      hand.last = [event.clientX, event.clientY];
      return;
    }
    const more = event.getCoalescedEvents?.() ?? [];
    for (const e of more.length ? more : [event]) trail.push(place(e));
    trailFrame ||= requestAnimationFrame(flush);
  });
  const lift = (event) => {
    fingers.delete(event.pointerId);
    if (pinch) { if (!fingers.size) pinch = null; return; }
    if (event.pointerId !== hand?.id) return;
    const { moved, touched, point, pick, last, split: comparing, after } = hand;
    drop();
    if (event.type !== 'pointerup' || comparing) return;
    if (last) { if (pick && !moved) pickPoint(point); return; }
    if (after) { if (painting() && painter.layer.done[well] && !painter.complete) choose(painter.layer.done.indexOf(false)); return; }
    if (moved || touched < 0) return;
    if (touched !== well) { choose(touched); return; }
    const isle = painter.isleAt(...point);
    if (isle) painter.fillIsle(isle, point); else painter.fill(touched, point);
  };
  canvas.addEventListener('auxclick', (event) => event.preventDefault());
  // La rueda acerca donde está el ratón. Con el cuadro entero, girarla hacia abajo sigue bajando por la página.
  view.addEventListener('wheel', (event) => {
    if (!data || (zoom.z === 1 && (event.deltaY > 0 || (window.scrollY > 0 && !event.ctrlKey)))) return;
    event.preventDefault();
    const pixels = event.deltaY * (event.deltaMode === 1 ? 33 : 1);
    zoom.at(event.clientX, event.clientY, zoom.z * Math.exp(-pixels * (event.ctrlKey ? 0.01 : 0.0018)));
  }, { passive: false });
  addEventListener('keyup', (event) => { if (event.key === ' ') space = false; });
  canvas.addEventListener('pointerup', lift);
  canvas.addEventListener('pointercancel', lift);
  canvas.addEventListener('contextmenu', (event) => event.preventDefault());
  canvas.addEventListener('keydown', (event) => {
    const arrow = { ArrowLeft: [60, 0], ArrowRight: [-60, 0], ArrowUp: [0, 60], ArrowDown: [0, -60] }[event.key];
    if (event.key === '+') { zoom.step(1.6); return; }
    if (event.key === '-') { zoom.step(1 / 1.6); return; }
    if (event.key === '0') { zoom.reset(); return; }
    if (arrow && zoom.z > 1) { event.preventDefault(); zoom.pan(...arrow, true); return; }
    // Mantener espacio y arrastrar mueve el cuadro; Intro pinta.
    if (event.key === ' ') { event.preventDefault(); space = true; return; }
    if (event.key !== 'Enter') return;
    event.preventDefault();
    if (painting()) painter.fill(well);
    else if (at === 0) pickPoint([data.width / 2, data.height / 2]);
  });
  function dragSplit(event) {
    const box = canvas.getBoundingClientRect();
    compare.value = 100 - ((event.clientX - box.left) / box.width) * 100;
    split();
  }

  /** En «Mira», tocar la foto enseña cómo se mezcla ese punto. */
  function pickPoint([x, y]) {
    const cx = Math.min(Math.max(Math.floor(x), 2), data.width - 3);
    const cy = Math.min(Math.max(Math.floor(y), 2), data.height - 3);
    const spot = photo.getContext('2d').getImageData(cx - 2, cy - 2, 5, 5).data;
    const sum = [0, 0, 0];
    spot.forEach((v, i) => { if (i % 4 < 3) sum[i % 4] += v / 25; });
    const hex = bytesToHex(...sum);
    marks.hidden = recipe.hidden = false;
    marks.replaceChildren(el('span', { class: 'point', style: `left:${(cx / data.width) * 100}%;top:${(cy / data.height) * 100}%;background:${hex}` }));
    showRecipe({ hex, name: ctx.describe(hex) });
  }

  // Mantener el ojo enseña la foto; con teclado, se queda puesta.
  function peekAt(on) {
    peek.setAttribute('aria-pressed', on);
    if (at === 0) values.style.opacity = on ? 1 : 0;
    else frame.classList.toggle('peeking', on);
  }
  peek.addEventListener('pointerdown', () => peekAt(true));
  for (const type of ['pointerup', 'pointerleave', 'pointercancel']) peek.addEventListener(type, () => peekAt(false));
  peek.addEventListener('keydown', (event) => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); if (!event.repeat) peekAt(peek.getAttribute('aria-pressed') !== 'true'); } });


  // ---------------------------------------------------------------- Cargar
  async function analyze(picture, max, key) {
    const scale = Math.min(1, max / Math.max(picture.width, picture.height));
    const width = Math.max(8, Math.round(picture.width * scale));
    const height = Math.max(8, Math.round(picture.height * scale));
    const small = el('canvas', { width, height });
    const g = small.getContext('2d', { willReadFrequently: true });
    g.fillStyle = '#fff';
    g.fillRect(0, 0, width, height);
    g.imageSmoothingQuality = 'high';
    g.drawImage(picture, 0, 0, width, height);
    picture.close?.();
    const result = await engine('analyze', { rgba: g.getImageData(0, 0, width, height).data, width, height, data: ctx.content, key });
    return { ...result, picture: small };
  }
  /** Desenfoca una vez reduciendo y ampliando; un filtro CSS lo repetiría en cada cambio. */
  function blurInto(target, source) {
    let from = source;
    for (const [w, h] of [[24, 18], [9, 7], [24, 18], [48, 36]]) {
      const step = el('canvas', { width: w, height: h });
      const g = step.getContext('2d');
      g.imageSmoothingQuality = 'high';
      g.drawImage(from, 0, 0, w, h);
      from = step;
    }
    const g = target.getContext('2d');
    g.imageSmoothingQuality = 'high';
    g.drawImage(from, 0, 0, target.width, target.height);
  }
  function tint() { const on = !studio.hidden && !root.hidden; ctx.backdrop(on ? ambient : null, 0.42); }
  function show(state) {
    door.hidden = state !== 'door';
    busy.hidden = true;
    door.classList.remove('sending');
    door.inert = false;
    studio.hidden = state !== 'studio';
    document.body.classList.toggle('in-studio', state === 'studio' && !root.hidden);
    tint();
  }
  /** El estudio se monta alrededor del cuadro mientras este llega. */
  function assemble() {
    if (reducedMotion()) return;
    const pieces = wide.matches
      ? [[path, '0, -30px'], [tools, '-40px, 0'], [pod, '0, 40px'], [panel, '60px, 0'], [tips, '60px, 0']]
      : [[tools, '0, -20px'], [dock, '0, 40px'], [goBack, '0, 60px'], [goOn, '0, 60px'], [more, '0, 60px']];
    pieces.forEach(([node, move], i) => node.animate([{ opacity: 0, transform: `translate(${move})` }, { opacity: 1, transform: 'none' }], { duration: 620, delay: 260 + i * 70, easing: 'cubic-bezier(0.16, 1, 0.3, 1)', fill: 'backwards' }));
  }
  async function start(source) {
    const mine = ++loadToken;
    demoRun++;
    replaying++;
    going++;
    status.textContent = '';
    busy.hidden = false;
    door.classList.add('sending');
    door.inert = true;
    try {
      const result = await analyze(await source, MAX, 'foto');
      if (mine !== loadToken) return;
      painter?.release();
      [...madeStages.keys()].filter((name) => name.startsWith('foto')).forEach((name) => madeStages.delete(name));
      data = result;
      photo.width = data.width;
      photo.height = data.height;
      photo.getContext('2d').drawImage(data.picture, 0, 0);
      values.width = data.values.width;
      values.height = data.values.height;
      values.getContext('2d').putImageData(new ImageData(data.values.pixels, values.width, values.height), 0, 0);
      blurInto(ambient, photo);
      studio.style.setProperty('--ratio', data.width / data.height);
      painter = new Painter(canvas, data, {
        hatch,
        veil,
        onIsle: () => refresh(),
        onBrush: brush.for(canvas),
        onZone: (n) => {
          if (at === LAST) return;
          if (navigator.userActivation?.hasBeenActive) navigator.vibrate?.(12);
          refresh();
          // El siguiente color espera a que el pincel termine.
          const { layer } = painter;
          setTimeout(() => { 
            if (!painting() || painter?.layer !== layer || n !== well) return;
            if (painter.complete) { painter.mark(null); if (zoom.z > 1) zoom.reset(); } else if (hand) hand.after = true; else choose(layer.done.indexOf(false));
          }, 620);
        },
      });
      at = 0;
      let arrived;
      arrival = new Promise((resolve) => { arrived = resolve; });
      show('studio');
      zoom.reset(false);
      showCraft();
      go(0);
      window.scrollTo(0, 0);
      assemble();
      const tint = data.palette[0].hex;
      const move = brush.for(canvas);
      reveal(frame, data.picture, { onBrush: (x, y) => move(x, y, tint) }).then(() => { arrived(); paintCrafts().catch(() => {}); });
    } catch (error) {
      if (mine !== loadToken) return;
      console.warn(error);
      show(data ? 'studio' : 'door');
      if (!data) playDemo();
      status.textContent = 'No se ha podido abrir esa imagen. Prueba con una foto JPG o PNG.';
    }
  }
  const openFile = (blob) => start(createImageBitmap(blob, { imageOrientation: 'from-image' }));
  function reset() {
    loadToken++;
    replaying++;
    going++;
    painter?.release();
    openMenu(false);
    data = painter = null;
    [...madeStages.keys()].filter((name) => name.startsWith('foto')).forEach((name) => madeStages.delete(name));
    show('door');
    window.scrollTo(0, 0);
    playDemo();
    if (!reducedMotion()) [...door.children].forEach((node, i) => node.animate([{ opacity: 0, transform: 'scale(0.96)' }, { opacity: 1, transform: 'none' }], { duration: 480, delay: i * 70, easing: 'cubic-bezier(0.16, 1, 0.3, 1)', fill: 'backwards' }));
  }

  const root = el('section', { class: 'screen paint-screen' }, status, door, busy, studio, file);
  const image = (items) => [...(items ?? [])].find((f) => f.type.startsWith('image/'));
  addEventListener('drop', (event) => { const found = !root.hidden && image(event.dataTransfer?.files); if (found) openFile(found); });
  addEventListener('paste', (event) => { const found = !root.hidden && image(event.clipboardData?.files); if (found) openFile(found); });

  return {
    el: root,
    title: 'Pintar',
    show() { document.body.classList.toggle('in-studio', !studio.hidden); tint(); if (!door.hidden) playDemo(); else if (data && at === LAST) go(LAST); },
    hide() { openMenu(false); demoRun++; replaying++; gestureRun++; replay.disabled = false; document.body.classList.remove('in-studio'); ctx.backdrop(null); },
  };
}
