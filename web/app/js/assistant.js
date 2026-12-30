/** Asistente de color: el botón flotante y su conversación, escrita o hablada. Contestan /api/color y /api/voz. */
import { mix } from './color.js';
import { applyGlass, reducedMotion, supportsRefraction } from './liquid-glass.js';
import { el, icon } from './ui.js';
import { canRecord, MAX_SECONDS, record } from './voice.js';

// La app de Windows sirve estos archivos desde el disco: el servicio está siempre en la web.
const service = (name) => (window.chrome?.webview ? `https://cromapaint.pages.dev/api/${name}` : new URL(`../api/${name}`, import.meta.url).href);
const LIMIT = 400;
const MEMORY = 7; // mensajes que se envían para que entienda «¿y con blanco?»

const PROBLEMS = {
  red: ['Necesito internet para responder. Comprueba la conexión.', true],
  despacio: ['Vas muy rápido. Espera un minuto y vuelve a preguntar.', true],
  limite: ['Has llegado al máximo de preguntas de hoy. Mañana podrás seguir.', false],
  cupo: ['Hoy ya se han gastado las respuestas gratis de todos. Vuelve mañana.', false],
  pregunta: ['No he podido leer esa pregunta. Prueba a escribirla de otra forma.', false],
  fallo: ['No he podido responder. Inténtalo otra vez.', true],
  silencio: ['No te he oído bien. Acércate al micrófono y prueba otra vez.'],
  voz: ['No he podido usar esa grabación. Prueba otra vez.'],
  permiso: ['Necesito permiso para usar el micrófono. Puedes darlo en los ajustes del navegador.'],
  micro: ['No encuentro ningún micrófono. Conecta uno o escribe tu pregunta.'],
};

const plain = (text) => text.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');

export function createAssistant(ctx, where) {
  const primaries = ['amarillo', 'rojo', 'azul'].map((id) => ctx.colors.get(id).hex);
  const drops = (cls) => el('span', { class: cls, 'aria-hidden': 'true' }, primaries.map((hex) => el('i', { style: `background:${hex}` })));

  const blend = (...hexes) => mix(hexes.map((hex) => ({ hex, parts: 1 })));
  /** El círculo cromático hecho bocadillo. La silueta queda quieta; los colores giran dentro. */
  let marks = 0;
  function mark() {
    const id = `ask-mark-${++marks}`;
    const at = (deg, r = 26) => `${(20 + r * Math.sin(deg * Math.PI / 180)).toFixed(2)} ${(19 - r * Math.cos(deg * Math.PI / 180)).toFixed(2)}`;
    // Cada cuña se mete un poco bajo la siguiente para que no asome el fondo entre las dos.
    const wedges = ctx.content.wheel.map(({ hex }, i) => `<path d="M20 19L${at(i * 30 - 15)}A26 26 0 0 1 ${at(i * 30 + 15.8)}z" fill="${hex}"/>`).join('');
    const holder = el('span', { class: 'ask-mark', 'aria-hidden': 'true' });
    // Cadena fija: solo entran colores de la propia app.
    holder.innerHTML = `<svg viewBox="0 0 40 40"><clipPath id="${id}"><path clip-rule="evenodd" d="M4.970 24.470A16 16 0 1 1 14.530 34.030C12.300 35.900 8.800 37.300 5.400 37.300C3.700 37.300 3.200 35.900 4.200 34.700C6 32.500 6.200 28 4.970 24.470ZM26.600 19A6.600 6.600 0 1 0 13.400 19A6.600 6.600 0 1 0 26.600 19Z"/></clipPath><g clip-path="url(#${id})"><g class="ask-turn">${wedges}</g></g></svg>`;
    return holder;
  }
  /** Mientras piensa, los tres se juntan y sale su mezcla. */
  const stirring = () => { const node = drops('ask-stir'); node.append(el('b', { style: `background:${blend(...primaries)}` })); return node; };

  // ---------- piezas
  const orb = el('button', { type: 'button', class: 'ask-orb', 'aria-label': 'Preguntar sobre color', title: 'Preguntar sobre color', 'aria-haspopup': 'dialog', onclick: () => open() }, mark());
  const log = el('div', { class: 'ask-log', tabindex: '-1' });
  const spoken = el('p', { class: 'sr-only', role: 'status' });
  const field = el('textarea', { rows: 1, maxlength: LIMIT, placeholder: 'Pregunta sobre color', 'aria-label': 'Tu pregunta sobre color', enterkeyhint: 'send' });
  const send = el('button', { type: 'submit', class: 'ask-send' });
  const drop = el('button', { type: 'button', class: 'ask-drop', 'aria-label': 'Cancelar la grabación', title: 'Cancelar', onclick: () => hush() }, icon('cerrar'));
  const wave = el('canvas', { 'aria-hidden': 'true' });
  const state = el('span', { class: 'ask-state' });
  const voice = el('div', { class: 'ask-voice' }, drop, wave, state);
  const form = el('form', { class: 'ask-form' }, field, voice, send);
  const notice = el('div', { class: 'ask-notice', role: 'alert' });
  const fresh = el('button', { type: 'button', class: 'icon-button flat', 'aria-label': 'Empezar otra conversación', title: 'Empezar otra conversación', onclick: () => restart() }, icon('nuevo'));
  const shut = el('button', { type: 'button', class: 'icon-button flat', 'aria-label': 'Cerrar', onclick: () => close() }, icon('cerrar'));
  const dialog = el('dialog', { class: 'ask', 'aria-labelledby': 'ask-title' },
    el('header', {}, mark(), el('h2', { id: 'ask-title', text: 'Pregunta de color' }), fresh, shut),
    log,
    el('div', { class: 'ask-foot' }, notice, form, el('p', { text: 'Responde una IA de Cloudflare y puede equivocarse. No escribas datos personales.' })),
    spoken);
  document.body.append(orb, dialog);
  applyGlass(orb, { edge: 20, bend: 30 });
  applyGlass(dialog, { clarity: 14, lens: false });
  applyGlass(form, { clarity: 42, edge: 20, bend: 34, lens: supportsRefraction() });

  // ---------- conversación
  let turns = []; // { role, content }
  let running = null; // AbortController de la respuesta en curso

  const words = [...ctx.colors.values()].map((c) => [plain(c.name), c.hex]).sort((a, b) => b[0].length - a[0].length);
  const colorWord = new RegExp(`(?:${words.map(([w]) => w.replace(' ', '[ -]')).join('|')})(?![a-z])`, 'g');

  /** Texto con una muestra delante de cada color que se nombra. Quitar tildes no cambia la longitud. */
  function colored(text) {
    const parts = [];
    let from = 0;
    const flat = [...text].map((c) => plain(c)[0] ?? c).join('');
    if (flat.length !== text.length) return [text];
    for (const hit of flat.matchAll(colorWord)) {
      if (/[a-z]/.test(flat[hit.index - 1] ?? '')) continue; // «enrojo» no; sin (?<!), que falla en iPhones antiguos
      const hex = words.find(([w]) => w === hit[0].replace('-', ' '))[1];
      parts.push(text.slice(from, hit.index), el('span', { class: 'ask-color' }, el('i', { style: `background:${hex}`, 'aria-hidden': 'true' }), text.slice(hit.index, hit.index + hit[0].length)));
      from = hit.index + hit[0].length;
    }
    parts.push(text.slice(from));
    return parts.filter(Boolean);
  }
  const line = (tag, text) => el(tag, {}, text.split('**').map((part, i) => (i % 2 ? el('strong', {}, colored(part)) : colored(part))).flat());

  /** Párrafos, listas y **negrita**. Todo entra como texto, nunca como HTML. */
  function format(text) {
    const blocks = [];
    let list = null;
    // Una negrita a medio llegar no enseña sus asteriscos: se cierra sola.
    for (const raw of text.replace(/(^|[^*])\*$/, '$1').split('\n')) {
      const row = raw.trim();
      const title = row.match(/^#{1,6}\s+(.+)$/);
      if (title) { list = null; blocks.push(line('h4', title[1].replaceAll('**', ''))); continue; }
      if (/^#{1,6}$/.test(row)) continue; // El título todavía está llegando.
      const item = row.match(/^(?:([-•*])|\d+[.)])\s+(.*)$/);
      if (item) {
        const tag = item[1] ? 'UL' : 'OL';
        if (list?.tagName !== tag) { list = el(tag.toLowerCase()); blocks.push(list); }
        list.append(line('li', item[2]));
      } else if (row) { list = null; blocks.push(line('p', row)); }
    }
    return blocks;
  }

  const amount = (n) => `${n} ${n === 1 ? 'parte' : 'partes'}`;
  /** La mezcla, calculada con el mismo motor que Mezclar. */
  function mixCard({ title, name, hex, items }) {
    const paints = items.filter(([id]) => ctx.colors.has(id));
    return el('figure', { class: 'ask-mix' },
      el('div', { class: 'ask-pour', role: 'img', 'aria-label': `Mezcla: ${title ?? name}` },
        el('span', { class: 'ask-parts' }, paints.map(([id, n]) => el('i', { style: `flex:${n};background:${ctx.colors.get(id).hex}` }))),
        el('b', { style: `background:${hex}` })),
      el('figcaption', {},
        el('strong', { text: title ?? name }),
        el('span', { class: 'muted', text: paints.map(([id, n]) => `${amount(n)} de ${ctx.colors.get(id).name.toLowerCase()}`).join(' + ') })),
      el('button', { type: 'button', class: 'button small', text: 'Abrir en Mezclar', onclick: () => { if (!wide()) close(); ctx.mixWith(paints); } }));
  }

  // Se acompaña al texto que llega, pero sin perder de vista la pregunta: las respuestas se leen desde el principio.
  let asked = null;
  const goal = () => Math.min(log.scrollHeight - log.clientHeight, asked?.isConnected ? asked.offsetTop - 12 : Infinity);
  const following = () => goal() - log.scrollTop < 90;
  const follow = () => { log.scrollTop = goal(); };

  function welcome() {
    const color = ctx.content.wheel[ctx.color].name.toLowerCase();
    const ideas = {
      circulo: [`¿Qué colores combinan con el ${color}?`, '¿Qué es un color complementario?', '¿Cuáles son los colores cálidos?'],
      mezclar: ['¿Cómo hago marrón?', '¿Cómo oscurezco un color sin ensuciarlo?', '¿Por qué mi mezcla sale apagada?'],
      pintar: ['¿Cómo pinto una sombra?', '¿Por qué parte del cuadro empiezo?', '¿Cómo hago un tono de piel?'],
      aprender: ['¿Qué es la saturación?', '¿Qué transmite el rojo?', '¿Por qué hay colores fríos y cálidos?'],
    }[where()];
    log.replaceChildren(el('div', { class: 'ask-hello' },
      mark(),
      el('h3', { text: '¿Qué quieres saber del color?' }),
      el('p', { text: 'Mezclas, sombras, combinaciones… Pregunta como te salga.' }),
      el('div', { class: 'ask-ideas' }, ideas.map((text) => el('button', { type: 'button', onclick: () => ask(text) }, el('span', { text }), icon('siguiente')))),
      el('p', { class: 'ask-note', text: 'Solo se envía lo que escribes o grabas. Tus fotos y cuadros no salen de aquí.' })));
    fresh.hidden = true;
  }

  function restart() {
    running?.abort();
    hush();
    warn(null);
    turns = [];
    welcome();
    log.scrollTop = 0;
    if (wide()) field.focus();
  }

  // Un solo botón: micrófono con el campo vacío, enviar con texto o grabando, parar mientras contesta.
  let speaking = null; // { stage: 'pide' | 'graba' | 'pasa', mic, control }
  function paintSend() {
    const [name, label] = speaking ? ['enviar', 'Enviar la grabación'] : running ? ['parar', 'Parar la respuesta']
      : field.value.trim() || !canRecord() ? ['enviar', 'Enviar'] : ['micro', 'Preguntar con la voz'];
    if (send.dataset.icon !== name) { send.dataset.icon = name; send.replaceChildren(icon(name)); }
    send.setAttribute('aria-label', label);
    send.title = label;
    send.disabled = speaking ? speaking.stage !== 'graba' : name === 'enviar' && !field.value.trim();
    form.classList.toggle('recording', Boolean(speaking));
    voice.classList.toggle('passing', Boolean(speaking) && speaking.stage !== 'graba');
  }

  // ---------- voz
  const warn = (problem) => { notice.replaceChildren(...(problem ? [icon('aviso'), el('p', { text: PROBLEMS[problem][0] })] : [])); };
  /** Suelta el micrófono y olvida la grabación. */
  function hush() {
    if (!speaking) return;
    const { mic, control } = speaking;
    speaking = null;
    mic?.cancel();
    control.abort();
    paintSend();
    if (wide()) field.focus(); else send.focus({ preventScroll: true });
  }
  async function listen() {
    if (speaking || running) return;
    warn(null);
    const mine = speaking = { stage: 'pide', mic: null, control: new AbortController() };
    state.textContent = 'Permite el micrófono';
    paintSend();
    try {
      const mic = await record();
      if (speaking !== mine) return mic.cancel();
      Object.assign(mine, { stage: 'graba', mic });
      spoken.textContent = 'Grabando';
      paintSend();
      drawWave(mine);
    } catch (error) {
      if (speaking !== mine) return;
      hush();
      warn(PROBLEMS[error.message] ? error.message : 'micro');
    }
  }
  /** La voz, en barras que avanzan. Dice que se está oyendo de verdad. */
  function drawWave(mine) {
    const bars = [];
    let last = 0;
    let top = 0;
    const paint = (now) => {
      if (speaking !== mine || mine.stage !== 'graba') return;
      const seconds = mine.mic.seconds();
      if (seconds >= MAX_SECONDS) return say();
      top = Math.max(top, mine.mic.level());
      if (now - last > 70) { bars.push(top); top = 0; last = now; }
      const scale = devicePixelRatio || 1;
      const [w, h] = [wave.clientWidth, wave.clientHeight];
      if (wave.width !== Math.round(w * scale)) { wave.width = Math.round(w * scale); wave.height = Math.round(h * scale); }
      const pen = wave.getContext('2d');
      pen.setTransform(scale, 0, 0, scale, 0, 0);
      pen.clearRect(0, 0, w, h);
      pen.fillStyle = getComputedStyle(wave).color;
      const slots = Math.floor(w / 5);
      while (bars.length > slots) bars.shift();
      for (let i = 0; i < slots; i++) {
        const level = bars[bars.length - slots + i];
        const tall = level === undefined ? 3 : 3 + level * (h - 3);
        pen.globalAlpha = level === undefined ? 0.35 : 1;
        pen.beginPath();
        pen.roundRect(i * 5, (h - tall) / 2, 3, tall, 1.5);
        pen.fill();
      }
      state.textContent = `0:${String(Math.floor(seconds)).padStart(2, '0')}`;
      requestAnimationFrame(paint);
    };
    requestAnimationFrame(paint);
  }
  /** Termina de grabar, lo pasa a texto y pregunta. */
  async function say() {
    const mine = speaking;
    if (mine?.stage !== 'graba') return;
    mine.stage = 'pasa';
    state.textContent = 'Pasando tu voz a texto';
    spoken.textContent = 'Pasando tu voz a texto';
    paintSend();
    let problem = null;
    let text = '';
    const slow = setTimeout(() => mine.control.abort(), 30_000);
    try {
      const sound = await mine.mic.finish().catch(() => { throw new Error('voz'); });
      if (!sound) throw new Error('silencio');
      const response = await fetch(service('voz'), { method: 'POST', headers: { 'Content-Type': 'audio/wav' }, body: sound, signal: mine.control.signal });
      const answer = await response.json().catch(() => ({}));
      if (!response.ok || !answer.text) throw new Error(PROBLEMS[answer.error] ? answer.error : 'voz');
      text = answer.text;
    } catch (error) {
      problem = PROBLEMS[error.message] ? error.message : navigator.onLine && !(error instanceof TypeError) ? 'voz' : 'red';
    }
    clearTimeout(slow);
    if (speaking !== mine) return;
    speaking = null;
    paintSend();
    if (problem) warn(problem); else ask(text);
  }
  function fit() {
    field.style.height = 'auto';
    field.style.height = `${Math.min(field.scrollHeight, 120)}px`;
    paintSend();
  }

  async function ask(text, retry = null) {
    const question = text.trim().slice(0, LIMIT);
    if (!question || running) return;
    hush();
    warn(null);
    log.querySelector('.ask-hello')?.remove();
    fresh.hidden = false;
    if (!retry) log.append(asked = el('p', { class: 'ask-mine', text: question }));
    const words = el('div', { class: 'ask-words' });
    const wait = el('div', { class: 'ask-wait' }, stirring(), el('span', { text: 'Pensando' }));
    const reply = el('div', { class: 'ask-reply' }, wait, words);
    if (retry) retry.replaceWith(reply); else { log.append(reply); follow(); }
    spoken.textContent = 'Pensando la respuesta';
    const control = running = new AbortController();
    paintSend();

    // El texto llega a golpes; se enseña a ritmo constante para que se lea fluido.
    let full = '';
    let shown = 0;
    let frame = 0;
    let finished = false;
    let settle;
    const drained = new Promise((resolve) => { settle = resolve; });
    const step = () => {
      frame = 0;
      const stick = following();
      if (shown < full.length) {
        shown = reducedMotion() || document.hidden ? full.length : Math.min(full.length, shown + Math.max(2, Math.ceil((full.length - shown) / 16)));
        words.replaceChildren(...format(full.slice(0, shown)));
        if (stick) follow();
      }
      if (shown < full.length) tick(); else if (finished) settle();
    };
    const tick = () => { frame ||= document.hidden ? setTimeout(step, 30) : requestAnimationFrame(step); };

    let problem = null;
    const quiet = setTimeout(() => control.abort('lento'), 45_000);
    try {
      const response = await fetch(service('color'), {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, signal: control.signal,
        body: JSON.stringify({ messages: [...turns, { role: 'user', content: question }].slice(-MEMORY) }),
      });
      if (!response.ok || !response.body) {
        const { error } = await response.json().catch(() => ({}));
        throw new Error(PROBLEMS[error] ? error : 'fallo');
      }
      const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
      let rest = '';
      let ended = false;
      for (;;) {
        const { value, done } = await reader.read();
        if (done) break;
        const rows = (rest + value).split('\n');
        rest = rows.pop();
        for (const row of rows) {
          if (!row) continue;
          const event = JSON.parse(row);
          if (event.mix) reply.insertBefore(mixCard(event.mix), words);
          if (event.text) { full += event.text; wait.remove(); tick(); }
          if (event.end) ended = true;
        }
      }
      if (!full.trim() || !ended) throw new Error('fallo');
    } catch (error) {
      if (control.signal.aborted && control.signal.reason !== 'lento') problem = 'parado';
      else problem = PROBLEMS[error.message] ? error.message : navigator.onLine && !(error instanceof TypeError) ? 'fallo' : 'red';
    }
    clearTimeout(quiet);
    finished = true;
    if (problem !== 'parado') { tick(); await drained; }
    if (running === control) running = null;
    wait.remove();
    if (!reply.isConnected) return paintSend(); // Se empezó otra conversación mientras tanto.

    if (!problem || (problem === 'parado' && full.trim())) {
      if (problem) words.replaceChildren(...format(full = full.slice(0, shown)));
      if (full.trim()) turns.push({ role: 'user', content: question }, { role: 'assistant', content: full.trim() });
      spoken.textContent = full.replace(/\*\*|^#+\s*/gm, '');
    } else if (problem === 'parado') {
      reply.replaceChildren(el('p', { class: 'muted', text: 'Respuesta parada.' }));
    } else {
      const [message, again] = PROBLEMS[problem];
      reply.replaceChildren(el('div', { class: 'ask-problem', role: 'alert' }, icon('aviso'), el('p', { text: message }),
        again ? el('button', { type: 'button', class: 'button small', text: 'Reintentar', onclick: () => ask(question, reply) }) : null));
      spoken.textContent = '';
    }
    if (following()) follow();
    paintSend();
  }

  form.addEventListener('submit', (event) => {
    event.preventDefault();
    if (speaking) return say();
    if (running) return running.abort();
    const text = field.value;
    if (!text.trim()) return canRecord() ? listen() : undefined;
    field.value = '';
    fit();
    ask(text);
  });
  field.addEventListener('input', () => { warn(null); fit(); });
  field.addEventListener('keydown', (event) => {
    if (event.key !== 'Enter' || event.shiftKey || event.isComposing) return;
    event.preventDefault();
    if (!running && field.value.trim()) form.requestSubmit();
  });

  // ---------- abrir y cerrar
  const wide = () => matchMedia('(min-width: 900px)').matches;
  let opener = null;
  const pose = { opacity: 0, transform: 'translateY(18px) scale(0.9)' };

  function open() {
    if (dialog.open) return field.focus();
    opener = document.activeElement;
    if (!turns.length && !running) welcome();
    // En grande se puede seguir usando la app con el chat abierto.
    if (wide()) dialog.show(); else dialog.showModal();
    document.body.classList.add('asking');
    fit();
    place();
    if (wide()) field.focus(); else log.focus({ preventScroll: true });
    if (!reducedMotion()) dialog.animate([pose, { opacity: 1, transform: 'none' }], { duration: 420, easing: 'cubic-bezier(0.16, 1, 0.3, 1)' });
  }
  let leaving = null;
  function close() {
    if (!dialog.open || leaving) return;
    hush();
    warn(null);
    const end = () => {
      leaving = null;
      dialog.close();
      document.body.classList.remove('asking');
      [opener !== document.body && opener, orb, document.querySelector('main')].find((node) => node && node.isConnected && node.getClientRects().length)?.focus({ preventScroll: true });
    };
    if (reducedMotion()) return end();
    leaving = dialog.animate([{ opacity: 1, transform: 'none' }, pose], { duration: 170, easing: 'ease-in', fill: 'forwards' });
    leaving.onfinish = () => { leaving?.cancel(); end(); };
  }
  dialog.addEventListener('cancel', (event) => { event.preventDefault(); if (speaking) hush(); else close(); });
  dialog.addEventListener('keydown', (event) => { if (event.key === 'Escape') { event.preventDefault(); event.stopPropagation(); if (speaking) hush(); else close(); } });
  // Con la app detrás no se sigue grabando.
  document.addEventListener('visibilitychange', () => { if (document.hidden) hush(); });
  dialog.addEventListener('pointerdown', (event) => {
    const box = dialog.getBoundingClientRect();
    if (event.target === dialog && (event.clientY < box.top || event.clientX < box.left || event.clientX > box.right || event.clientY > box.bottom)) close();
  });

  // El teclado del móvil no encoge la página: la hoja sube y se ajusta a lo que queda a la vista.
  const view = window.visualViewport;
  function place() {
    if (!view || !dialog.open) return;
    const keys = Math.max(0, innerHeight - view.height - view.offsetTop);
    dialog.style.setProperty('--keys', `${keys > 80 ? keys : 0}px`);
    dialog.style.setProperty('--room', `${view.height}px`);
    if (keys > 80) log.scrollTop = log.scrollHeight;
  }
  view?.addEventListener('resize', place);
  view?.addEventListener('scroll', place);
  paintSend();

  return { open, refresh() { if (dialog.open && !turns.length && !running) welcome(); } };
}
