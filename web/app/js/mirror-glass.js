/**
 * Liquid Glass para Safari y Firefox, que no dibujan backdrop-filter: url(#svg).
 * Una web no puede leer lo que hay detrás de un elemento, así que se vuelve a dibujar: se recorren las
 * piezas de la página que caen bajo el cristal (fondos, textos, dibujos y lienzos), se pintan en un
 * lienzo pequeño y WebGL dobla el borde con la misma lente que en Chrome.
 * Si algo falla o va lento, se retira y queda el desenfoque normal.
 */
import { getGlassClarity, glassMaterial, onGlassChange } from './liquid-glass.js';

const VERTEX = '#version 300 es\nin vec2 p; void main() { gl_Position = vec4(p, 0., 1.); }';
const FRAGMENT = `#version 300 es
precision highp float;
uniform sampler2D scene; uniform vec2 room, middle, size, grow;
uniform float ratio, radius, edge, bend, spread, magnify, margin, blur, veil, dim, tone, drop;
out vec4 color;
vec3 look(vec2 q) {
  vec2 at = (middle + q * grow) / room;
  if (drop > .5) return textureLod(scene, at, 0.).rgb;
  float lod = max(log2(blur * ratio * .9), 0.);
  vec2 s = blur * .8 / room;
  return (textureLod(scene, at + s * vec2(1., .4), lod).rgb + textureLod(scene, at + s * vec2(-.4, 1.), lod).rgb
    + textureLod(scene, at + s * vec2(-1., -.4), lod).rgb + textureLod(scene, at + s * vec2(.4, -1.), lod).rgb) * .25;
}
void main() {
  vec2 q = vec2(gl_FragCoord.x, size.y * ratio - gl_FragCoord.y) / ratio - size * .5;
  vec2 h = size * .5 - margin;
  vec2 a = abs(q) - h + radius;
  vec2 n = a.x > 0. && a.y > 0. ? normalize(a) : a.x > a.y ? vec2(1., 0.) : vec2(0., 1.);
  float d = a.x > 0. && a.y > 0. ? length(a) - radius : max(a.x, a.y) - radius;
  n *= sign(q);
  float t = clamp(1. + d / min(edge, radius), 0., 1.);
  float push = bend * (1. - sqrt(max(1. - t * t, 0.))) * (drop > .5 ? 1. : -1.);
  vec3 c = vec3(0.), w = vec3(0.);
  for (int i = 0; i < 7; i++) {
    float f = (float(i) + .5) / 7.;
    vec3 hue = vec3(max(1. - 2. * f, 0.), 1. - abs(2. * f - 1.), max(2. * f - 1., 0.));
    c += hue * look(q + (n * push - q * magnify) * (1. + spread * (f * 2. - 1.))); w += hue;
  }
  c /= w;
  if (drop < .5) {
    vec3 weigh = vec3(.299, .587, .114);
    c = clamp(mix(vec3(dot(c, weigh)), c, 1.35), 0., 1.);
    c *= 1. - dim * dot(c, weigh);
    c = mix(c, vec3(tone), veil);
  }
  color = vec4(c, 1.);
}`;
const NAMES = ['room', 'middle', 'size', 'grow', 'ratio', 'radius', 'edge', 'bend', 'spread', 'magnify', 'margin', 'blur', 'veil', 'dim', 'tone', 'drop'];

const make = () => document.createElement('canvas');
const crosses = (r, box) => r.right > box.x && r.bottom > box.y && r.left < box.x + box.w && r.top < box.y + box.h;
const clear = (color) => !color || color === 'transparent' || /, 0\)$|\/ 0\)$/.test(color);

function rounded(g, r, style) {
  const corner = parseFloat(style.borderTopLeftRadius) || 0;
  const radius = Math.min(style.borderTopLeftRadius.endsWith('%') ? (corner / 100) * r.width : corner, r.width / 2, r.height / 2);
  g.beginPath();
  if (radius && g.roundRect) g.roundRect(r.left, r.top, r.width, r.height, radius);
  else g.rect(r.left, r.top, r.width, r.height);
}

/** Pinta en `g` lo que se ve de un elemento y sus hijos dentro de `box`. */
function walk(g, node, box, base, skip, alpha = 1) {
  if (skip(node)) return;
  const r = node.getBoundingClientRect();
  if (r.width && r.height && !crosses(r, box)) return;
  const style = getComputedStyle(node);
  if (style.display === 'none' || style.visibility === 'hidden') return;
  alpha *= +style.opacity;
  if (alpha < 0.01) return;
  g.globalAlpha = alpha;
  if (node.localName === 'svg') { drawing(g, node, base, alpha); return; }
  const clips = style.overflowX !== 'visible' && r.width > 0;
  if (clips) { g.save(); rounded(g, r, style); g.clip(); }
  if (!clear(style.backgroundColor)) { rounded(g, r, style); g.fillStyle = style.backgroundColor; g.fill(); }
  if (node.localName === 'canvas' || node.localName === 'img') {
    if (node.width && node.height && (node.localName === 'canvas' || node.complete)) g.drawImage(node, r.left, r.top, r.width, r.height);
  }
  for (const child of node.childNodes) {
    if (child.nodeType === 1) walk(g, child, box, base, skip, alpha);
    else if (child.nodeType === 3 && child.data.trim()) { g.globalAlpha = alpha; letters(g, child, style, box); }
  }
  if (clips) g.restore();
}

function letters(g, text, style, box) {
  const range = document.createRange();
  range.selectNodeContents(text);
  if (!crosses(range.getBoundingClientRect(), box)) return;
  g.fillStyle = style.color;
  g.font = `${style.fontStyle} ${style.fontWeight} ${style.fontSize} ${style.fontFamily}`;
  g.textBaseline = 'middle';
  g.textAlign = 'left';
  const put = (words, r) => { if (crosses(r, box)) g.fillText(words, r.left, r.top + r.height / 2 + 0.5); };
  if (range.getClientRects().length === 1) { put(text.data.trim(), range.getBoundingClientRect()); return; }
  for (const word of text.data.matchAll(/\S+/g)) {
    range.setStart(text, word.index);
    range.setEnd(text, word.index + word[0].length);
    put(word[0], range.getBoundingClientRect());
  }
}

function drawing(g, svg, base, alpha) {
  for (const shape of svg.querySelectorAll('path, circle, rect')) {
    if (shape.closest('mask, defs')) continue;
    const style = getComputedStyle(shape);
    let own = alpha * +style.opacity;
    for (let up = shape.parentNode; up !== svg; up = up.parentNode) {
      own *= +getComputedStyle(up).opacity;
      // La única máscara de la app atenúa la figura bajo el centro del círculo.
      if (up.getAttribute('mask')?.startsWith('url')) own *= 0.25;
    }
    const matrix = shape.getScreenCTM();
    if (!matrix || own < 0.01) continue;
    g.save();
    g.setTransform(base.multiply(matrix));
    g.globalAlpha = own;
    const at = (name) => +shape.getAttribute(name) || 0;
    const line = new Path2D(shape.getAttribute('d') ?? undefined);
    if (shape.localName === 'circle') line.arc(at('cx'), at('cy'), parseFloat(style.r) || at('r'), 0, 7);
    if (shape.localName === 'rect') line.rect(at('x'), at('y'), at('width'), at('height'));
    if (style.fill !== 'none') { g.fillStyle = style.fill; g.fill(line); }
    if (style.stroke !== 'none') {
      g.strokeStyle = style.stroke;
      g.lineWidth = parseFloat(style.strokeWidth) || 1;
      g.lineCap = style.strokeLinecap;
      g.lineJoin = style.strokeLinejoin;
      g.stroke(line);
    }
    g.restore();
  }
}

/** Devuelve { panel, drop } o null si el navegador no puede. */
export function createMirrorGlass() {
  if (matchMedia('(prefers-reduced-transparency: reduce)').matches) return null;
  const output = make();
  const gl = output.getContext('webgl2', { antialias: false, alpha: false });
  if (!gl) return null;
  const program = gl.createProgram();
  for (const [type, source] of [[gl.VERTEX_SHADER, VERTEX], [gl.FRAGMENT_SHADER, FRAGMENT]]) {
    const shader = gl.createShader(type);
    gl.shaderSource(shader, source);
    gl.compileShader(shader);
    gl.attachShader(program, shader);
  }
  gl.bindAttribLocation(program, 0, 'p');
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) { console.warn(gl.getProgramInfoLog(program)); return null; }
  gl.useProgram(program);
  gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  gl.enableVertexAttribArray(0);
  gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
  gl.bindTexture(gl.TEXTURE_2D, gl.createTexture());
  for (const [key, value] of [[gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE], [gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR]]) gl.texParameteri(gl.TEXTURE_2D, key, value);
  const where = Object.fromEntries(NAMES.map((n) => [n, gl.getUniformLocation(program, n)]));

  const scene = make();
  const g = scene.getContext('2d');
  const page = document.querySelector('main');
  const panels = new Set();
  const drops = new Set();
  let broken = false;
  let frame = 0;
  let until = 0;
  let cost = 0;

  const ratioNow = () => Math.min(devicePixelRatio || 1, 2);
  /** Dibuja la página bajo una caja y, si hay, la barra de encima. */
  function shoot(box, self, over) {
    const ratio = ratioNow();
    const w = Math.ceil(box.w * ratio);
    const h = Math.ceil(box.h * ratio);
    if (scene.width !== w || scene.height !== h) { scene.width = w; scene.height = h; }
    const base = new DOMMatrix([ratio, 0, 0, ratio, -box.x * ratio, -box.y * ratio]);
    g.setTransform(base);
    g.globalAlpha = 1;
    const ground = getComputedStyle(document.body).backgroundColor;
    g.fillStyle = ground;
    g.fillRect(box.x, box.y, box.w, box.h);
    walk(g, page, box, base, (node) => node === self);
    g.globalAlpha = 1;
    const top = document.querySelector('body:not(.in-studio) > .topbar.scrolled');
    if (top && box.y < top.offsetHeight) {
      const fade = g.createLinearGradient(0, 0, 0, top.offsetHeight);
      const clearGround = ground.replace('rgb(', 'rgba(').replace(')', ', 0)');
      fade.addColorStop(0.62, ground);
      fade.addColorStop(1, clearGround);
      g.fillStyle = fade;
      g.fillRect(box.x, box.y, box.w, top.offsetHeight - box.y);
    }
    over?.(base);
  }
  function lens(canvas, box, values) {
    const ratio = ratioNow();
    const w = Math.round(values.size[0] * ratio);
    const h = Math.round(values.size[1] * ratio);
    // El lienzo común solo crece: cambiarle el tamaño en cada cristal cuesta más que dibujar.
    if (output.width < w || output.height < h) { output.width = Math.max(output.width, w); output.height = Math.max(output.height, h); }
    gl.viewport(0, 0, w, h);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, scene);
    gl.generateMipmap(gl.TEXTURE_2D);
    for (const [name, value] of Object.entries({ room: [box.w, box.h], grow: [1, 1], ratio, magnify: 0, margin: 0, blur: 0, veil: 0, dim: 0, tone: 0, drop: 0, ...values })) {
      if (Array.isArray(value)) gl.uniform2f(where[name], ...value); else gl.uniform1f(where[name], value);
    }
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    canvas.getContext('2d').drawImage(output, 0, output.height - h, w, h, 0, 0, w, h);
  }
  const around = (r, pad) => ({ x: r.left - pad, y: r.top - pad, w: r.width + pad * 2, h: r.height + pad * 2 });

  function paintPanel({ element, canvas, settings }) {
    const r = element.getBoundingClientRect();
    if (!r.width || r.bottom < 0 || r.top > innerHeight) return;
    const box = around(r, 24);
    shoot(box, element);
    const { blur, veil, dim, tone, power } = glassMaterial(settings.clarity ?? getGlassClarity());
    const radius = Math.min(settings.radius ?? (getComputedStyle(element).borderTopLeftRadius.endsWith('%') ? r.width : parseFloat(getComputedStyle(element).borderTopLeftRadius) || 1), r.width / 2, r.height / 2);
    lens(canvas, box, { size: [r.width, r.height], middle: [box.w / 2, box.h / 2], radius, edge: settings.edge, bend: settings.bend * power, spread: settings.spread, blur, veil, dim, tone });
  }
  function guard(work) {
    if (broken) return;
    const begin = performance.now();
    try { work(); } catch (error) { console.warn(error); retire(); return; }
    cost = cost * 0.94 + (performance.now() - begin) * 0.06;
    // En un teléfono lento vale más la fluidez que la lente.
    if (cost > 11) retire();
  }
  function retire() {
    broken = true;
    panels.forEach((p) => p.remove());
    drops.forEach((d) => d.remove());
  }
  function tick(now) {
    frame = 0;
    guard(() => panels.forEach(paintPanel));
    if (now < until && !broken) frame = requestAnimationFrame(tick);
  }
  /** Repinta ahora y durante el tiempo que dure la animación que lo ha causado. */
  const wake = (ms = 0) => { until = Math.max(until, performance.now() + ms); if (!broken) frame ||= requestAnimationFrame(tick); };
  addEventListener('scroll', () => wake(80), { passive: true });
  addEventListener('resize', () => wake(300));
  document.fonts?.ready.then(() => wake(100));
  onGlassChange(() => wake(300));
  new MutationObserver((changes) => { if (changes.some((c) => !c.target.classList?.contains('glass-mirror'))) wake(520); })
    .observe(page, { subtree: true, childList: true, attributes: true, characterData: true });

  return {
    panel(element, settings) {
      if (broken) return () => {};
      const canvas = Object.assign(make(), { className: 'glass-mirror' });
      canvas.setAttribute('aria-hidden', 'true');
      element.append(canvas);
      element.classList.add('mirrored');
      const watch = new ResizeObserver(() => wake());
      watch.observe(element);
      const own = { element, canvas, settings, remove() { watch.disconnect(); panels.delete(own); canvas.remove(); element.classList.remove('mirrored'); } };
      panels.add(own);
      wake(200);
      return own.remove;
    },
    /** La gota de la barra: aumenta la barra ya dibujada, con sus iconos. */
    drop(holder, bar, margin) {
      if (broken) return () => {};
      const canvas = Object.assign(make(), { className: 'glass-mirror' });
      holder.append(canvas);
      holder.classList.add('mirrored');
      drops.add({ remove() { canvas.remove(); holder.classList.remove('mirrored'); } });
      return (sx, sy, strength) => {
        if (strength < 0.01) return;
        guard(() => {
          const width = holder.offsetWidth;
          const height = holder.offsetHeight;
          const box = around(holder.getBoundingClientRect(), 4);
          shoot(box, null, (base) => {
            const own = bar.querySelector('.glass-mirror');
            const r = bar.getBoundingClientRect();
            g.save();
            rounded(g, r, getComputedStyle(bar));
            g.clip();
            if (own) g.drawImage(own, r.left, r.top, r.width, r.height);
            g.restore();
            for (const tab of bar.querySelectorAll('[role=tab]')) walk(g, tab, box, base, () => false);
          });
          lens(canvas, box, { size: [width, height], middle: [box.w / 2, box.h / 2], grow: [sx, sy], margin, radius: height / 2 - margin, edge: 24, bend: 34 * strength, magnify: 0.12 * strength, spread: 0.42, drop: 1 });
        });
      };
    },
  };
}
