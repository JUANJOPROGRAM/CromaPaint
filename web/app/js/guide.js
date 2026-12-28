/**
 * De una imagen a una guía de pintura. Sin DOM: recibe píxeles RGBA y devuelve datos y píxeles.
 * La imagen conviene que ya venga reducida (lado mayor de unos 480 px).
 */
import { bytesToHex, hexToLab, hexToLch, hexToLinear, labDistance, labToHex, linearToLab, describe } from './color.js';

const linear = Float64Array.from({ length: 256 }, (_, i) => hexToLinear(bytesToHex(i, i, i))[0]);

/** Píxeles → OKLab, tres números por píxel. Lo transparente cuenta como blanco. */
export function toLabPixels(rgba) {
  const out = new Float32Array((rgba.length / 4) * 3);
  for (let i = 0, j = 0; i < rgba.length; i += 4, j += 3) {
    const a = rgba[i + 3] / 255;
    const over = (v) => linear[Math.round(v * a + 255 * (1 - a))];
    const lab = linearToLab([over(rgba[i]), over(rgba[i + 1]), over(rgba[i + 2])]);
    out[j] = lab[0]; out[j + 1] = lab[1]; out[j + 2] = lab[2];
  }
  return out;
}

/** Desenfoque de caja separable: quita el detalle para ver manchas. */
export function soften(lab, width, height, radius) {
  let source = lab;
  for (const horizontal of [true, false, true, false]) {
    const target = new Float32Array(source.length);
    const length = horizontal ? width : height;
    const lines = horizontal ? height : width;
    const stride = (horizontal ? 1 : width) * 3;
    const jump = (horizontal ? width : 1) * 3;
    for (let line = 0; line < lines; line++) {
      for (let c = 0; c < 3; c++) {
        const start = line * jump + c;
        const read = (i) => source[start + Math.min(Math.max(i, 0), length - 1) * stride];
        let sum = 0;
        for (let i = -radius; i <= radius; i++) sum += read(i);
        for (let i = 0; i < length; i++) {
          target[start + i * stride] = sum / (2 * radius + 1);
          sum += read(i + radius + 1) - read(i - radius);
        }
      }
    }
    source = target;
  }
  return source;
}

// El tono pesa más que la claridad: una casa naranja no debe fundirse con su tejado rojo.
export const near = (lab, j, center) => (lab[j] - center[0]) ** 2 + HUE * ((lab[j + 1] - center[1]) ** 2 + (lab[j + 2] - center[2]) ** 2);
const HUE = 4;

/** Colores principales, de más a menos superficie: [{ hex, lab, share }]. Siempre da lo mismo con la misma imagen. */
export function extractPalette(lab, count = 9) {
  const pixels = lab.length / 3;
  const every = Math.max(1, Math.floor(pixels / 12000));
  const sample = [];
  for (let i = 0; i < pixels; i += every) sample.push(i * 3);
  const mean = [0, 1, 2].map((c) => sample.reduce((sum, j) => sum + lab[j + c], 0) / sample.length);
  // Primer centro, el más cercano a la media; los demás, el más alejado de los que ya hay.
  let centers = [mean];
  const closest = sample.map((j) => near(lab, j, mean));
  while (centers.length < count) {
    let far = 0;
    closest.forEach((d, i) => { if (d > closest[far]) far = i; });
    if (closest[far] < 0.0009) break;
    const next = [lab[sample[far]], lab[sample[far] + 1], lab[sample[far] + 2]];
    centers.push(next);
    sample.forEach((j, i) => { closest[i] = Math.min(closest[i], near(lab, j, next)); });
  }
  let sizes = [];
  for (let round = 0; round < 16; round++) {
    const sums = centers.map(() => [0, 0, 0, 0]);
    for (const j of sample) {
      let best = 0;
      let distance = Infinity;
      centers.forEach((center, k) => { const d = near(lab, j, center); if (d < distance) { distance = d; best = k; } });
      const s = sums[best];
      s[0] += lab[j]; s[1] += lab[j + 1]; s[2] += lab[j + 2]; s[3]++;
    }
    centers = centers.map((center, k) => (sums[k][3] ? [0, 1, 2].map((c) => sums[k][c] / sums[k][3]) : center));
    sizes = sums.map((s) => s[3]);
  }
  // Dos manchas casi iguales son una sola mezcla.
  const merged = [];
  centers.map((center, k) => ({ lab: center, share: sizes[k] / sample.length }))
    .filter((c) => c.share > 0.004).sort((a, b) => b.share - a.share)
    .forEach((c) => {
      const twin = merged.find((m) => labDistance(m.lab, c.lab) < 5);
      if (twin) twin.share += c.share; else merged.push(c);
    });
  return merged.map((c) => ({ ...c, hex: labToHex(c.lab) }));
}

/** Qué armonía explica mejor los colores vivos de una paleta. */
export function detectHarmony(palette, wheel, harmonies) {
  const vivid = palette.map((c) => ({ pos: wheel.position(c.hex), weight: c.share * Math.min(hexToLch(c.hex).chroma, 0.2), chroma: hexToLch(c.hex).chroma }))
    .filter((c) => c.chroma > 0.035);
  const total = vivid.reduce((sum, c) => sum + c.weight, 0);
  if (total < 0.012) return { id: 'neutra', root: 0 };
  let best = { cost: Infinity };
  for (const { id, offsets } of harmonies) {
    for (const base of vivid) {
      let cost = 0;
      const used = new Set();
      for (const c of vivid) {
        const gaps = offsets.map((o) => wheel.gap(c.pos, base.pos + o));
        const arm = gaps.indexOf(Math.min(...gaps));
        if (c.weight / total > 0.05) used.add(arm);
        cost += (c.weight / total) * Math.min(gaps[arm], 3);
      }
      // Una armonía con brazos vacíos no es esa armonía; y ante la duda, la más simple.
      cost += (offsets.length - used.size) * 0.8 + offsets.length * 0.12;
      if (cost < best.cost) best = { cost, id, root: base.pos };
    }
  }
  return { id: best.id, root: best.root };
}

/** Por debajo de esta intensidad el tono no significa nada. Su base es una tierra anaranjada, la clásica. */
export const NEUTRAL = 0.025;

/** Lee la imagen y prepara todo lo que necesitan los pasos y las vistas. */
export function analyze(rgba, width, height, wheel, content) {
  const lab = toLabPixels(rgba);
  const soft = soften(lab, width, height, Math.max(1, Math.round(Math.max(width, height) / 110)));
  const palette = extractPalette(soft).map((c) => ({ ...c, name: describe(c.hex, wheel), neutral: hexToLch(c.hex).chroma < NEUTRAL, complement: hexToLch(c.hex).chroma < NEUTRAL ? wheel.colors[2].hex : wheel.complement(c.hex) }));
  const lights = Float32Array.from({ length: lab.length / 3 }, (_, i) => soft[i * 3]).sort();
  const at = (f) => lights[Math.floor((lights.length - 1) * f)];
  const range = at(0.97) - at(0.03);
  const chroma = (c) => hexToLch(c.hex).chroma;
  // Dos azules distintos de un cielo cuentan juntos: manda la familia, no la mancha suelta.
  const family = (c) => palette.filter((o) => (c.neutral || o.neutral ? c.neutral === o.neutral : wheel.gap(wheel.position(c.hex), wheel.position(o.hex)) < 1.2))
    .reduce((sum, o) => sum + o.share, 0);
  const dominant = palette.reduce((a, b) => (family(b) > family(a) + 1e-9 ? b : a));
  // Lo más vivo que ocupa poco; si nada es vivo, lo más vivo que haya.
  const score = (c) => chroma(c) * (1 - Math.min(c.share, 0.8));
  const accent = palette.reduce((a, b) => (score(b) > score(a) ? b : a));
  const darks = palette.filter((c) => c.lab[0] <= at(0.4));
  const shadow = (darks.length ? darks : palette).reduce((a, b) => (b.share > a.share ? b : a));
  let warm = 0;
  let cold = 0;
  for (const c of palette) {
    const { hue } = hexToLch(c.hex);
    const w = c.share * chroma(c);
    if (hue > 340 || hue < 112) warm += w; else cold += w;
  }
  const temperature = warm > cold * 1.8 ? 'calida' : cold > warm * 1.8 ? 'fria' : 'equilibrada';
  const contrast = range > 0.6 ? 'alto' : range > 0.35 ? 'medio' : 'bajo';
  const harmony = detectHarmony(palette, wheel, content.harmonies);
  const opposite = (c) => wheel.nearest(c.complement).name.toLowerCase();
  const { guide } = content;
  const words = {
    dominante: dominant.name,
    complementario: opposite(dominant),
    armonia: guide.harmonyText[harmony.id],
    temperatura: guide.temperatureText[temperature],
    contraste: guide.contrastText[contrast],
    sombra: `la sombra de color ${shadow.name}`,
    sombraComplementario: opposite(shadow),
    acento: accent.name,
    acentoComplementario: opposite(accent),
  };
  words.base = dominant.neutral ? guide.neutralText.base : guide.colorText.base;
  words.oscurecer = shadow.neutral ? guide.neutralText.oscurecer : guide.colorText.oscurecer;
  words.vivo = accent.neutral ? guide.neutralText.vivo : guide.colorText.vivo;
  words.pareja = accent.neutral ? guide.neutralText.pareja : guide.colorText.pareja;
  // Dos pasadas: las frases elegidas llevan a su vez nombres de colores.
  const fill = (text) => text.replace(/\{(\w+)\}/g, (_, key) => words[key]);
  const write = (text) => fill(fill(text));
  const steps = guide.steps.map((step) => ({ ...step, how: step.how.map(write) }));
  return { width, height, rgba, lab, soft, palette, dominant, accent, shadow, harmony, temperature, contrast, steps, dark: at(0.35), levels: [0.2, 0.45, 0.7, 0.9].map(at) };
}

const labBytes = (lab) => { const hex = labToHex(lab); return [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)); };

/** Color de la base bajo una mancha: su opuesto, apagado y algo más claro. */
export function underpaint(color) {
  const [L, a, b] = hexToLab(color.complement);
  const light = Math.min(Math.max(color.lab[0] * 0.75 + 0.2, 0.35), 0.88);
  return labToHex([light, a * 0.6, b * 0.6]);
}

/** Píxeles de una vista: original, values, underpaint, masses, shadows, accents. */
export function renderView(analysis, view) {
  const { rgba, lab, soft, palette, levels, dark, accent } = analysis;
  if (view === 'original') return Uint8ClampedArray.from(rgba);
  const out = new Uint8ClampedArray(rgba.length);
  const greys = [0.24, 0.42, 0.6, 0.78, 0.95].map((L) => labBytes([L, 0, 0]));
  const flat = palette.map((c) => labBytes(c.lab));
  const under = palette.map((c) => labBytes(hexToLab(underpaint(c))));
  const accentHue = hexToLch(accent.hex).hue;
  const accentChroma = hexToLch(accent.hex).chroma;
  for (let i = 0, j = 0; i < rgba.length; i += 4, j += 3) {
    let color;
    if (view === 'values') {
      let level = 0;
      while (level < 4 && soft[j] > levels[level]) level++;
      color = greys[level];
    } else if (view === 'masses' || view === 'underpaint') {
      let best = 0;
      let distance = Infinity;
      for (let k = 0; k < palette.length; k++) { const d = near(soft, j, palette[k].lab); if (d < distance) { distance = d; best = k; } }
      color = (view === 'masses' ? flat : under)[best];
    } else {
      let keep;
      if (view === 'shadows') keep = soft[j] <= dark;
      else {
        const hue = ((Math.atan2(soft[j + 2], soft[j + 1]) * 180) / Math.PI + 360) % 360;
        const turn = Math.abs(hue - accentHue);
        keep = Math.min(turn, 360 - turn) < 28 && Math.hypot(soft[j + 1], soft[j + 2]) > accentChroma * 0.6;
      }
      // Lo que no toca en este paso queda en gris claro, como un dibujo.
      color = keep ? [rgba[i], rgba[i + 1], rgba[i + 2]] : greyOf(0.72 + lab[j] * 0.22);
    }
    out[i] = color[0]; out[i + 1] = color[1]; out[i + 2] = color[2]; out[i + 3] = 255;
  }
  return out;
}

const greyCache = new Map();
function greyOf(L) {
  const key = Math.round(L * 255);
  if (!greyCache.has(key)) greyCache.set(key, labBytes([key / 255, 0, 0]));
  return greyCache.get(key);
}
