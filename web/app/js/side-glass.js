/**
 * Cristal de la barra lateral dibujado con WebGL: detrás solo hay cosas conocidas (el fondo, el color
 * de la foto y la rueda), así que la lente se calcula en la tarjeta gráfica y solo cuando algo cambia.
 * Un backdrop-filter de este tamaño se recalcula con cada cambio cercano y frena toda la página.
 */
import { getGlassClarity, glassMaterial, onGlassChange, reducedMotion } from './liquid-glass.js';

const VERTEX = 'attribute vec2 p; void main() { gl_Position = vec4(p, 0., 1.); }';
const FRAGMENT = `precision highp float;
uniform vec2 size; uniform float ratio, turn, blur, veil, dim, power, tone, lit, tint; uniform vec3 bg; uniform vec3 colors[12];
uniform sampler2D photo; uniform vec2 room;
const vec2 MARGIN = vec2(16.); const float R = 30.;
// Lo que hay detrás en un punto: fondo, foto desenfocada y rueda.
vec3 back(vec2 p, float soft) {
  vec3 c = mix(bg, texture2D(photo, p / room).rgb, tint);
  vec2 q = p - vec2(14., size.y - 90.);
  float r = length(q);
  if (r < 224. && r > 70.) {
    float a = atan(q.x, -q.y) / 6.2831853 * 12. - turn;
    float i = floor(a + .5);
    float edge = (.5 - abs(a - i)) * r * .5236 - 2.;
    float k = mod(i, 12.);
    vec3 paint = vec3(0.);
    for (int n = 0; n < 12; n++) if (abs(float(n) - k) < .5) paint = colors[n];
    float s = .8 + soft;
    c = mix(c, paint, smoothstep(-s, s, edge) * smoothstep(-s, s, 206. - r) * smoothstep(-s, s, r - 88.));
  }
  return c;
}
float box(vec2 p) { vec2 h = (size - 2. * MARGIN) * .5; vec2 q = abs(p - MARGIN - h) - h + R; return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - R; }
void main() {
  vec2 p = vec2(gl_FragCoord.x, size.y * ratio - gl_FragCoord.y) / ratio;
  float d = box(p);
  vec3 outside = back(p, 0.);
  float shadow = lit > .5 ? .10 : .30;
  outside *= 1. - shadow * smoothstep(26., 0., box(p - vec2(0., 6.)));
  vec2 e = vec2(.5, 0.);
  vec2 n = normalize(vec2(box(p + e.xy) - box(p - e.xy), box(p + e.yx) - box(p - e.yx)) + 1e-5);
  float t = clamp(1. + d / 26., 0., 1.);
  float push = 52. * (1. - sqrt(max(1. - t * t, 0.))) * power;
  vec3 c = vec3(0.), w = vec3(0.);
  for (int i = 0; i < 7; i++) {
    float f = (float(i) + .5) / 7.;
    vec3 hue = vec3(max(1. - 2. * f, 0.), 1. - abs(2. * f - 1.), max(2. * f - 1., 0.));
    c += hue * back(p - n * push * (1. + .3 * (f * 2. - 1.)), blur * 1.4); w += hue;
  }
  c /= w;
  float l = dot(c, vec3(.299, .587, .114));
  c = clamp(mix(vec3(l), c, 1.35), 0., 1.);
  c *= 1. - dim * dot(c, vec3(.299, .587, .114));
  c = mix(c, vec3(tone), veil);
  // Filo de luz: menos de un píxel, más claro en dos esquinas.
  vec2 h = (p - size * .5) / size;
  float rim = smoothstep(1.4, .4, abs(d + .5)) * (lit > .5 ? .8 : .12 + .5 * pow(abs(h.x + h.y), 1.3));
  c = mix(c, vec3(1.), rim * step(d, .6));
  gl_FragColor = vec4(mix(c, outside, smoothstep(-.6, .6, d)), 1.);
}`;

export function createSideGlass(canvas, wheel, theme) {
  const gl = canvas.getContext('webgl', { antialias: false, alpha: false, powerPreference: 'high-performance' });
  if (!gl) return null;
  const program = gl.createProgram();
  for (const [type, source] of [[gl.VERTEX_SHADER, VERTEX], [gl.FRAGMENT_SHADER, FRAGMENT]]) {
    const shader = gl.createShader(type);
    gl.shaderSource(shader, source);
    gl.compileShader(shader);
    gl.attachShader(program, shader);
  }
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) { console.warn(gl.getProgramInfoLog(program)); return null; }
  gl.useProgram(program);
  gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  gl.enableVertexAttribArray(0);
  gl.bindAttribLocation(program, 0, 'p');
  gl.vertexAttribPointer(gl.getAttribLocation(program, 'p'), 2, gl.FLOAT, false, 0, 0);
  const at = (name) => gl.getUniformLocation(program, name);
  const where = Object.fromEntries(['size', 'ratio', 'turn', 'blur', 'veil', 'dim', 'power', 'tone', 'lit', 'tint', 'bg', 'colors', 'room'].map((n) => [n, at(n)]));
  const bytes = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255);
  gl.uniform3fv(where.colors, wheel.flatMap((c) => bytes(c.hex)));
  gl.bindTexture(gl.TEXTURE_2D, gl.createTexture());
  for (const [key, value] of [[gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE], [gl.TEXTURE_MIN_FILTER, gl.LINEAR]]) gl.texParameteri(gl.TEXTURE_2D, key, value);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(4));

  let turn = null;
  let goal = 0;
  let tint = 0;
  let tintGoal = 0;
  let frame = 0;
  let last = 0;
  function draw() {
    const width = canvas.clientWidth;
    const height = canvas.clientHeight;
    if (!width || !height || gl.isContextLost()) return;
    const ratio = Math.min(devicePixelRatio || 1, 2);
    const w = Math.round(width * ratio);
    const h = Math.round(height * ratio);
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    gl.viewport(0, 0, w, h);
    const m = glassMaterial(getGlassClarity());
    gl.uniform2f(where.size, width, height);
    gl.uniform2f(where.room, innerWidth, innerHeight);
    gl.uniform1f(where.ratio, ratio);
    gl.uniform1f(where.turn, turn ?? 0);
    gl.uniform1f(where.tint, tint);
    gl.uniform1f(where.lit, theme.light ? 1 : 0);
    for (const key of ['blur', 'veil', 'dim', 'power', 'tone']) gl.uniform1f(where[key], m[key]);
    gl.uniform3fv(where.bg, bytes(theme.light ? '#ececec' : '#161616'));
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  }
  function tick(now) {
    const dt = Math.min((now - (last || now)) / 1000, 0.05);
    last = now;
    const ease = reducedMotion() ? 1 : 1 - Math.exp(-dt * 6);
    turn += (goal - turn) * ease;
    tint += (tintGoal - tint) * ease;
    const still = Math.abs(goal - turn) < 0.002 && Math.abs(tintGoal - tint) < 0.003;
    if (still) { turn = goal; tint = tintGoal; }
    draw();
    frame = still ? 0 : requestAnimationFrame(tick);
    if (still) last = 0;
  }
  const run = () => { frame ||= requestAnimationFrame(tick); };
  onGlassChange(run);
  theme.listeners.add(run);
  new ResizeObserver(run).observe(canvas);
  addEventListener('resize', run);
  canvas.addEventListener('webglcontextlost', () => canvas.parentNode.classList.add('plain'));
  return {
    /** Gira por el camino más corto. */
    turn(steps) {
      if (turn === null) turn = goal = steps;
      goal += ((((steps - goal) % 12) + 18) % 12) - 6;
      run();
    },
    /** Color de la foto que llena el fondo del taller; null lo quita. */
    backdrop(source, amount) {
      if (source) gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, source);
      tintGoal = source ? amount : 0;
      run();
    },
  };
}
