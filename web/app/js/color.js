/**
 * Motor de color de CromaPaint. Sin dependencias ni DOM: se prueba con Node y se porta a Kotlin.
 *
 * La pantalla mezcla luz (amarillo + azul = gris), pero la pintura absorbe luz (amarillo + azul = verde).
 * Aquí cada color se convierte en una curva de reflectancia de 400 a 700 nm y se mezcla con
 * Kubelka-Munk, el modelo con el que se estudian los pigmentos. Es una aproximación didáctica:
 * no conoce la marca ni la fórmula de cada tubo.
 */

export const SAMPLES = 31; // 400, 410 ... 700 nm

const D65 = [82.75, 91.49, 93.43, 86.68, 104.86, 117.01, 117.81, 114.86, 115.92, 108.81, 109.35, 107.8,
  104.79, 107.69, 104.41, 104.05, 100, 96.33, 95.79, 88.69, 90.01, 89.6, 87.7, 83.29, 83.7, 80.03, 80.21,
  82.28, 78.28, 69.72, 71.61];
const WHITE = [0.4124564 + 0.3575761 + 0.1804375, 1, 0.0193339 + 0.119192 + 0.9503041];
const XYZ_TO_RGB = [
  [3.2404542, -1.5371385, -0.4985314],
  [-0.969266, 1.8760108, 0.041556],
  [0.0556434, -0.2040259, 1.0572252],
];

const lobe = (x, center, left, right) => Math.exp(-0.5 * ((x - center) / (x < center ? left : right)) ** 2);

/** Matriz 3 x SAMPLES que pasa de reflectancia a RGB lineal. El blanco perfecto da exactamente 1, 1, 1. */
const TO_RGB = (() => {
  // Aproximación analítica del observador CIE 1931 (Wyman, Sloan y Shirley, 2013).
  const rows = [[], [], []];
  for (let i = 0; i < SAMPLES; i++) {
    const nm = 400 + i * 10;
    rows[0].push(D65[i] * (1.056 * lobe(nm, 599.8, 37.9, 31) + 0.362 * lobe(nm, 442, 16, 26.7) - 0.065 * lobe(nm, 501.1, 20.4, 26.2)));
    rows[1].push(D65[i] * (0.821 * lobe(nm, 568.8, 46.9, 40.5) + 0.286 * lobe(nm, 530.9, 16.3, 31.1)));
    rows[2].push(D65[i] * (1.217 * lobe(nm, 437, 11.8, 36) + 0.681 * lobe(nm, 459, 26, 13.8)));
  }
  rows.forEach((row, c) => {
    const total = row.reduce((sum, v) => sum + v, 0);
    row.forEach((v, i) => { row[i] = (v / total) * WHITE[c]; });
  });
  return XYZ_TO_RGB.map((m) => Array.from({ length: SAMPLES }, (_, i) => m[0] * rows[0][i] + m[1] * rows[1][i] + m[2] * rows[2][i]));
})();

const clamp = (v, lo = 0, hi = 1) => Math.min(Math.max(v, lo), hi);
const toLinear = (v) => (v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4);
const toGamma = (v) => (v <= 0.0031308 ? v * 12.92 : 1.055 * v ** (1 / 2.4) - 0.055);

/** '#rrggbb' → [0..1, 0..1, 0..1] lineal. */
export const hexToLinear = (hex) => [1, 3, 5].map((i) => toLinear(parseInt(hex.slice(i, i + 2), 16) / 255));
export const linearToHex = (rgb) => `#${rgb.map((v) => Math.round(clamp(toGamma(clamp(v))) * 255).toString(16).padStart(2, '0')).join('')}`;
export const bytesToHex = (r, g, b) => `#${[r, g, b].map((v) => Math.round(v).toString(16).padStart(2, '0')).join('')}`;
const luminance = ([r, g, b]) => 0.2126 * r + 0.7152 * g + 0.0722 * b;

// ---------------------------------------------------------------- OKLab: distancias como las ve el ojo

export function linearToLab([r, g, b]) {
  const l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  return [
    0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
    1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
    0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
  ];
}

export function labToLinear([L, a, b]) {
  const l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const s = (L - 0.0894841775 * a - 1.291485548 * b) ** 3;
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
}

export const hexToLab = (hex) => linearToLab(hexToLinear(hex));
export const labToHex = (lab) => linearToHex(labToLinear(lab));
export const labDistance = (p, q) => 100 * Math.hypot(p[0] - q[0], p[1] - q[1], p[2] - q[2]);
/** Diferencia visible: menos de 2 casi no se nota; más de 10 es claramente otro color. */
export const difference = (a, b) => labDistance(hexToLab(a), hexToLab(b));
/** Claridad 0..1, intensidad (croma) y tono en grados. */
export function hexToLch(hex) {
  const [L, a, b] = hexToLab(hex);
  return { light: L, chroma: Math.hypot(a, b), hue: ((Math.atan2(b, a) * 180) / Math.PI + 360) % 360 };
}
/** Texto legible encima de un color. */
export const inkFor = (hex) => (hexToLab(hex)[0] > 0.66 ? '#111111' : '#ffffff');

// ---------------------------------------------------------------- Reflectancia y Kubelka-Munk

/** Resuelve A x = b por Gauss con pivote; modifica sus argumentos. */
function solve(A, b) {
  const n = b.length;
  for (let c = 0; c < n; c++) {
    let pivot = c;
    for (let r = c + 1; r < n; r++) if (Math.abs(A[r][c]) > Math.abs(A[pivot][c])) pivot = r;
    [A[c], A[pivot]] = [A[pivot], A[c]];
    [b[c], b[pivot]] = [b[pivot], b[c]];
    for (let r = c + 1; r < n; r++) {
      const f = A[r][c] / A[c][c];
      if (!f) continue;
      for (let k = c; k < n; k++) A[r][k] -= f * A[c][k];
      b[r] -= f * b[c];
    }
  }
  for (let r = n - 1; r >= 0; r--) {
    for (let k = r + 1; k < n; k++) b[r] -= A[r][k] * b[k];
    b[r] /= A[r][r];
  }
  return b;
}

const curves = new Map();

/**
 * Curva de reflectancia más suave que da ese color (método LHTSS de Scott Burns): se busca z con la
 * menor pendiente posible, con R = (tanh z + 1) / 2, que nunca sale de 0..1.
 */
export function reflectance(hex) {
  const cached = curves.get(hex);
  if (cached) return cached;
  // Ningún pigmento refleja todo ni absorbe todo.
  const target = hexToLinear(hex).map((v) => clamp(v, 0.004, 0.97));
  const n = SAMPLES;
  const z = new Array(n).fill(Math.atanh(clamp(2 * luminance(target) - 1, -0.98, 0.98)));
  const multipliers = [0, 0, 0];
  for (let round = 0; round < 60; round++) {
    const A = Array.from({ length: n + 3 }, () => new Array(n + 3).fill(0));
    const F = new Array(n + 3).fill(0);
    for (let c = 0; c < 3; c++) F[n + c] = target[c];
    for (let i = 0; i < n; i++) {
      const th = Math.tanh(z[i]);
      const d1 = (1 - th * th) / 2;
      const d2 = -(1 - th * th) * th;
      const pull = TO_RGB[0][i] * multipliers[0] + TO_RGB[1][i] * multipliers[1] + TO_RGB[2][i] * multipliers[2];
      let slope = 0;
      if (i > 0) { slope += 2 * (z[i] - z[i - 1]); A[i][i] += 2; A[i][i - 1] = -2; }
      if (i < n - 1) { slope += 2 * (z[i] - z[i + 1]); A[i][i] += 2; A[i][i + 1] = -2; }
      A[i][i] += d2 * pull;
      F[i] = -(slope + d1 * pull);
      for (let c = 0; c < 3; c++) {
        A[i][n + c] = d1 * TO_RGB[c][i];
        A[n + c][i] = d1 * TO_RGB[c][i];
        F[n + c] -= (TO_RGB[c][i] * (th + 1)) / 2;
      }
    }
    const step = solve(A, F);
    const largest = step.slice(0, n).reduce((m, v) => Math.max(m, Math.abs(v)), 0);
    const damp = largest > 1 ? 1 / largest : 1;
    for (let i = 0; i < n; i++) z[i] += step[i] * damp;
    for (let c = 0; c < 3; c++) multipliers[c] += step[n + c] * damp;
    if (largest < 1e-8) break;
  }
  const curve = z.map((v) => clamp((Math.tanh(v) + 1) / 2, 0.0005, 0.9995));
  if (curves.size > 600) curves.clear();
  curves.set(hex, curve);
  return curve;
}

export function curveToLinear(curve) {
  return TO_RGB.map((row) => row.reduce((sum, w, i) => sum + w * curve[i], 0));
}

const absorption = (R) => ((1 - R) * (1 - R)) / (2 * R); // K/S
const fromAbsorption = (q) => 1 + q - Math.sqrt(q * q + 2 * q);

/**
 * Peso de una pintura en la mezcla. Con partes iguales, un color oscuro domina a uno claro; la raíz de
 * la luminosidad lo modera hasta lo que se ve con pinturas de tubo, que llevan carga blanca.
 */
const weight = (paint) => paint.parts * (paint.strength ?? 1) * Math.sqrt(Math.max(luminance(hexToLinear(paint.hex)), 0.004));

/** Mezcla en la paleta (húmedo). paints: [{ hex, parts, strength? }]. Devuelve '#rrggbb'. */
export function mix(paints) {
  const used = paints.filter((p) => p.parts > 0);
  if (!used.length) return '#ffffff';
  if (used.every((p) => p.hex === used[0].hex)) return used[0].hex;
  const weights = used.map(weight);
  const total = weights.reduce((a, b) => a + b, 0);
  const q = new Array(SAMPLES).fill(0);
  used.forEach((paint, k) => {
    reflectance(paint.hex).forEach((R, i) => { q[i] += (absorption(R) * weights[k]) / total; });
  });
  return linearToHex(curveToLinear(q.map(fromAbsorption)));
}

/**
 * Una capa sobre otra ya seca. thickness: 0 nada, ~0,5 veladura transparente, 4 o más cubre del todo.
 * Ecuación completa de Kubelka-Munk para una capa finita sobre un fondo.
 */
export function glaze(base, top, thickness) {
  if (thickness <= 0) return base;
  const under = reflectance(base);
  return linearToHex(curveToLinear(reflectance(top).map((R, i) => {
    const a = 1 + absorption(R);
    const b = Math.sqrt(a * a - 1);
    const coth = 1 / Math.tanh(Math.max(b * thickness, 1e-6));
    return (1 - under[i] * (a - b * coth)) / (a - under[i] + b * coth);
  })));
}

// ---------------------------------------------------------------- Círculo cromático de pintor

/** colors: los 12 del círculo, en orden, empezando por el amarillo. */
export function createWheel(colors) {
  const labs = colors.map((c) => hexToLab(c.hex));
  const hues = colors.map((c) => hexToLch(c.hex).hue);
  const n = colors.length;
  const wrap = (v) => ((v % n) + n) % n;

  /** Lugar 0..12 de cualquier color en el círculo, según su tono. */
  function position(hex) {
    const { hue } = hexToLch(hex);
    for (let i = 0; i < n; i++) {
      const span = (hues[i] - hues[(i + 1) % n] + 360) % 360;
      const into = (hues[i] - hue + 360) % 360;
      if (into <= span) return wrap(i + into / span);
    }
    return 0;
  }
  /** Color puro en un lugar cualquiera del círculo. */
  function at(pos) {
    const p = wrap(pos);
    const i = Math.floor(p);
    const f = p - i;
    if (f < 1e-6) return colors[i].hex;
    return labToHex(labs[i].map((v, c) => v + (labs[(i + 1) % n][c] - v) * f));
  }
  const nearest = (hex) => colors[Math.round(position(hex)) % n];
  const complement = (hex) => at(position(hex) + n / 2);
  /** Distancia más corta entre dos lugares, 0..6. */
  const gap = (a, b) => { const d = Math.abs(wrap(a) - wrap(b)); return Math.min(d, n - d); };
  return { colors, position, at, nearest, complement, gap, wrap };
}

const GREYS = {
  'amarillo': 'gris amarillento',
  'amarillo-naranja': 'gris cálido',
  'naranja': 'gris cálido',
  'rojo-naranja': 'gris rojizo',
  'rojo': 'gris rojizo',
  'rojo-violeta': 'gris rosado',
  'violeta': 'gris violáceo',
  'azul-violeta': 'gris violáceo',
  'azul': 'gris azulado',
  'azul-verde': 'gris azulado',
  'verde': 'gris verdoso',
  'amarillo-verde': 'gris oliva',
};

/** Nombre sencillo en español de cualquier color. */
export function describe(hex, wheel) {
  const { light, chroma, hue } = hexToLch(hex);
  if (light < 0.2) return 'casi negro';
  if (chroma < 0.025) return light > 0.94 ? 'blanco' : light > 0.75 ? 'gris claro' : light > 0.45 ? 'gris' : 'gris oscuro';
  const warm = hue > 20 && hue < 105;
  if (warm && chroma < 0.12 && light < 0.62) return light < 0.36 ? 'marrón oscuro' : chroma < 0.05 ? 'gris cálido' : 'marrón';
  if (warm && chroma < 0.1) return light > 0.85 ? 'crema' : 'ocre claro';
  const near = wheel.nearest(hex);
  if (chroma < 0.06) return GREYS[near.id];
  const name = near.name.toLowerCase();
  if (light > 0.82 && chroma < 0.13) return `${name} pálido`;
  if (light < 0.36) return `${name} oscuro`;
  if (chroma < 0.1) return `${name} apagado`;
  return name;
}

// ---------------------------------------------------------------- Recetas

const PARTS = [1, 2, 3, 4, 6, 8, 12];
const divisor = (a, b) => (b ? divisor(b, a % b) : a);

/**
 * Receta en partes enteras que más se acerca a un color con esas pinturas.
 * Devuelve { items: [{ paint, parts }], hex, error }; error es la diferencia visible.
 */
export function recipe(target, paints, maxPaints = 3, amounts = PARTS) {
  const goal = hexToLab(target);
  const n = paints.length;
  const curvesQ = paints.map((p) => reflectance(p.hex).map(absorption));
  const unit = paints.map((p) => weight({ ...p, parts: 1 }));
  let best = { score: Infinity };
  const q = new Float64Array(SAMPLES);

  const test = (chosen, parts) => {
    if (parts.reduce(divisor) !== 1) return;
    let total = 0;
    q.fill(0);
    chosen.forEach((p, k) => {
      const w = parts[k] * unit[p];
      total += w;
      for (let i = 0; i < SAMPLES; i++) q[i] += curvesQ[p][i] * w;
    });
    const rgb = [0, 0, 0];
    for (let i = 0; i < SAMPLES; i++) {
      const R = fromAbsorption(q[i] / total);
      for (let c = 0; c < 3; c++) rgb[c] += TO_RGB[c][i] * R;
    }
    const error = labDistance(linearToLab(rgb.map((v) => clamp(v))), goal);
    // Entre dos recetas casi iguales gana la más sencilla.
    const score = error + chosen.length * 0.5 + parts.reduce((a, b) => a + b, 0) * 0.03;
    if (score < best.score) best = { score, error, chosen: [...chosen], parts: [...parts], rgb };
  };
  const fill = (chosen, parts) => {
    if (parts.length === chosen.length) { test(chosen, parts); return; }
    for (const p of amounts) fill(chosen, [...parts, p]);
  };
  const choose = (start, chosen) => {
    if (chosen.length) fill(chosen, []);
    if (chosen.length === maxPaints) return;
    for (let i = start; i < n; i++) choose(i + 1, [...chosen, i]);
  };
  choose(0, []);
  return {
    items: best.chosen.map((p, k) => ({ paint: paints[p], parts: best.parts[k] })).sort((a, b) => b.parts - a.parts),
    hex: best.chosen.length === 1 ? paints[best.chosen[0]].hex : linearToHex(best.rgb),
    error: best.error,
  };
}
