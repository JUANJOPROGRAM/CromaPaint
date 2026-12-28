/**
 * Taller: de una foto a un dibujo que se pinta en cinco capas y acaba siendo la foto.
 * Sin DOM. El análisis se hace en pequeño; los bordes y los detalles salen de la imagen grande.
 */
import { bytesToHex, describe, difference, hexToLab, hexToLch, hexToLinear, labToHex, linearToLab, mix } from './color.js';
import { NEUTRAL, extractPalette, near, soften, underpaint } from './guide.js';

export const PHASES = ['base', 'color', 'sombras', 'luces', 'detalles'];
const PAPERS = { lienzo: [246, 242, 232], hoja: [253, 253, 251], grueso: [250, 247, 240] };

/**
 * Cómo deja la pintura cada técnica. opaque: la base es el color contrario; si no, una capa clara del propio.
 * cover: cuánto tapa cada capa. streak: marcas del pincel. grain: poro del soporte. rim: borde de la aguada.
 */
export const TECHNIQUES = {
  oleo: { opaque: true, cover: [0.95, 0.93, 0.94, 0.97, 1], streak: 0.09, grain: 0.03, rim: 0 },
  acrilico: { opaque: true, cover: [0.97, 0.96, 0.96, 0.98, 1], streak: 0.05, grain: 0.03, rim: 0 },
  acuarela: { opaque: false, cover: [0.95, 0.9, 0.88, 0.94, 1], streak: 0, grain: 0.09, rim: 0.12 },
  lapices: { opaque: false, cover: [0.8, 0.82, 0.86, 0.92, 1], streak: 0.12, grain: 0.14, rim: 0 },
  rotuladores: { opaque: false, cover: [1, 0.97, 0.95, 0.98, 1], streak: 0.03, grain: 0.01, rim: 0 },
};

const rgbOf = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
const luma = (r, g, b) => (0.299 * r + 0.587 * g + 0.114 * b) / 255;

/** Reduce una imagen promediando bloques, para que el análisis no dependa de su tamaño. */
export function shrink(rgba, width, height, max) {
  const scale = Math.min(1, max / Math.max(width, height));
  if (scale === 1) return { rgba, width, height };
  const w = Math.max(1, Math.round(width * scale));
  const h = Math.max(1, Math.round(height * scale));
  const out = new Uint8ClampedArray(w * h * 4);
  for (let y = 0; y < h; y++) {
    const y0 = Math.floor((y * height) / h);
    const y1 = Math.max(y0 + 1, Math.floor(((y + 1) * height) / h));
    for (let x = 0; x < w; x++) {
      const x0 = Math.floor((x * width) / w);
      const x1 = Math.max(x0 + 1, Math.floor(((x + 1) * width) / w));
      let r = 0; let g = 0; let b = 0;
      for (let v = y0; v < y1; v++) for (let u = x0; u < x1; u++) { const p = (v * width + u) * 4; r += rgba[p]; g += rgba[p + 1]; b += rgba[p + 2]; }
      const n = (y1 - y0) * (x1 - x0);
      const p = (y * w + x) * 4;
      out[p] = r / n; out[p + 1] = g / n; out[p + 2] = b / n; out[p + 3] = 255;
    }
  }
  return { rgba: out, width: w, height: h };
}

/** Cada píxel a su color de la paleta, sin motas sueltas. */
function labelZones(soft, width, height, palette) {
  const count = width * height;
  let labels = new Uint8Array(count);
  const nearest = (j, allowed) => {
    let best = allowed[0];
    let distance = Infinity;
    for (const k of allowed) { const d = near(soft, j, palette[k].lab); if (d < distance) { distance = d; best = k; } }
    return best;
  };
  const all = palette.map((_, k) => k);
  for (let i = 0; i < count; i++) labels[i] = nearest(i * 3, all);
  // Dos pasadas de mayoría 5 x 5: los bordes quedan como un dibujo y no como ruido.
  const votes = new Uint8Array(palette.length);
  for (let round = 0; round < 2; round++) {
    const next = new Uint8Array(count);
    for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) {
      votes.fill(0);
      const top = Math.max(y - 2, 0); const bottom = Math.min(y + 2, height - 1);
      const left = Math.max(x - 2, 0); const right = Math.min(x + 2, width - 1);
      for (let v = top; v <= bottom; v++) for (let i = v * width + left, end = v * width + right; i <= end; i++) votes[labels[i]]++;
      let best = labels[y * width + x];
      for (let k = 0; k < votes.length; k++) if (votes[k] > votes[best]) best = k;
      next[y * width + x] = best;
    }
    labels = next;
  }
  const sizes = all.map(() => 0);
  for (const k of labels) sizes[k]++;
  const kept = all.filter((k) => sizes[k] >= count * 0.005);
  if (kept.length && kept.length < all.length) {
    for (let i = 0; i < count; i++) if (sizes[labels[i]] < count * 0.005) labels[i] = nearest(i * 3, kept);
  }
  return labels;
}

/** Redondea los bordes: cada píxel de frontera pasa a la zona que manda a su alrededor. */
function roundZones(labels, width, height) {
  const out = new Uint8Array(labels);
  const votes = new Uint8Array(256);
  for (let y = 2; y < height - 2; y++) for (let x = 2, i = y * width + 2; x < width - 2; x++, i++) {
    const own = labels[i];
    if (labels[i - 1] === own && labels[i + 1] === own && labels[i - width] === own && labels[i + width] === own) continue;
    let best = own;
    for (let v = -2; v <= 2; v++) for (let j = i + v * width - 2, end = j + 5; j < end; j++) { const k = labels[j]; if (++votes[k] > votes[best]) best = k; }
    for (let v = -2; v <= 2; v++) for (let j = i + v * width - 2, end = j + 5; j < end; j++) votes[labels[j]] = 0;
    out[i] = best;
  }
  return out;
}

/** Suaviza la imagen solo en las fronteras de `map`, para que al ampliarla no salgan escalones. */
function softenEdges(image, map, width, height) {
  const near = [];
  for (let y = 1; y < height - 1; y++) for (let x = 1, i = y * width + 1; x < width - 1; x++, i++) {
    const own = map[i];
    if (map[i - 1] !== own || map[i + 1] !== own || map[i - width] !== own || map[i + width] !== own) near.push(i);
  }
  const fresh = new Uint8ClampedArray(near.length * 3);
  for (let round = 0; round < 2; round++) {
    near.forEach((i, n) => {
      for (let c = 0; c < 3; c++) {
        const p = i * 4 + c;
        const u = p - width * 4;
        const d = p + width * 4;
        fresh[n * 3 + c] = (image[p] * 4 + (image[p - 4] + image[p + 4] + image[u] + image[d]) * 2 + image[u - 4] + image[u + 4] + image[d - 4] + image[d + 4]) / 16;
      }
    });
    near.forEach((i, n) => { for (let c = 0; c < 3; c++) image[i * 4 + c] = fresh[n * 3 + c]; });
  }
}

/** Por zona: tamaño, caja y el punto más metido dentro, donde va su número. */
function measure(owner, wells, width, height) {
  const depth = new Uint16Array(owner.length);
  for (const well of wells) Object.assign(well, { count: 0, deep: 0, x: 0, y: 0, left: width, top: height, right: 0, bottom: 0 });
  for (let y = 0, i = 0; y < height; y++) for (let x = 0; x < width; x++, i++) {
    const own = owner[i];
    if (own) depth[i] = 1 + Math.min(x && owner[i - 1] === own ? depth[i - 1] : 0, y && owner[i - width] === own ? depth[i - width] : 0);
  }
  for (let y = height - 1, i = owner.length - 1; y >= 0; y--) for (let x = width - 1; x >= 0; x--, i--) {
    const own = owner[i];
    if (!own) continue;
    depth[i] = Math.min(depth[i], 1 + Math.min(x < width - 1 && owner[i + 1] === own ? depth[i + 1] : 0, y < height - 1 && owner[i + width] === own ? depth[i + width] : 0));
    const well = wells[own - 1];
    well.count++;
    if (depth[i] > well.deep) { well.deep = depth[i]; well.x = x; well.y = y; }
    if (x < well.left) well.left = x;
    if (x > well.right) well.right = x;
    if (y < well.top) well.top = y;
    if (y > well.bottom) well.bottom = y;
  }
}

/**
 * Trozos sueltos que hay que pintar de cada color. Las motas no cuentan: se completan solas, porque buscarlas
 * una a una cansa y confunde. Como mucho ocho por color. isle[i] es el número del trozo, 0 si no se marca.
 */
function findIsles(owner, count, width, height) {
  const raw = new Uint32Array(owner.length);
  const stack = new Int32Array(owner.length);
  const all = [];
  for (let start = 0; start < owner.length; start++) {
    const own = owner[start];
    if (!own || raw[start]) continue;
    const id = all.length + 1;
    let top = 0;
    let size = 0;
    stack[top++] = start;
    raw[start] = id;
    while (top) {
      const i = stack[--top];
      const x = i % width;
      size++;
      for (const j of [x ? i - 1 : -1, x < width - 1 ? i + 1 : -1, i - width, i + width]) {
        if (j >= 0 && j < owner.length && !raw[j] && owner[j] === own) { raw[j] = id; stack[top++] = j; }
      }
    }
    all.push({ id, well: own - 1, size });
  }
  const isles = [];
  const place = new Uint16Array(all.length + 1);
  for (let well = 0; well < count; well++) {
    const mine = all.filter((a) => a.well === well).sort((a, b) => b.size - a.size);
    mine.slice(0, 8).filter((a, n) => !n || a.size >= owner.length * 0.0012).forEach((a) => { isles.push({ well }); place[a.id] = isles.length; });
  }
  const isle = new Uint16Array(owner.length);
  for (let i = 0; i < isle.length; i++) isle[i] = place[raw[i]];
  measure(isle, isles, width, height);
  return { isle, isles };
}

/** Lo que no depende de la técnica: zonas nítidas, versión sin detalle y color medio de cada zona. */
export function prepareStudio(analysis, full, wheel) {
  const { rgba, width, height } = full;
  const { width: w, height: h, soft } = analysis;
  const count = width * height;
  const palette = extractPalette(soft, 14).map((c) => {
    const neutral = hexToLch(c.hex).chroma < NEUTRAL;
    return { ...c, neutral, name: describe(c.hex, wheel), complement: neutral ? wheel.colors[2].hex : wheel.complement(c.hex), rgb: rgbOf(c.hex) };
  });
  const small = labelZones(soft, w, h, palette);
  const bytes = new Float32Array(w * h * 3);
  for (let i = 0, j = 0; j < bytes.length; i += 4, j += 3) for (let c = 0; c < 3; c++) bytes[j + c] = analysis.rgba[i + c];
  const blurred = soften(bytes, w, h, Math.max(1, Math.round(Math.max(w, h) / 170)));

  // Ampliación guiada: cada píxel grande elige entre las zonas vecinas la que más se le parece,
  // y promedia solo dentro de ella. Así el color no se derrama al cruzar un borde.
  let labels = new Uint8Array(count);
  const mid = new Uint8ClampedArray(count * 3);
  for (let y = 0, i = 0; y < height; y++) {
    const fy = Math.min(Math.max(((y + 0.5) * h) / height - 0.5, 0), h - 1);
    const y0 = Math.floor(fy); const y1 = Math.min(y0 + 1, h - 1); const ty = fy - y0;
    for (let x = 0; x < width; x++, i++) {
      const fx = Math.min(Math.max(((x + 0.5) * w) / width - 0.5, 0), w - 1);
      const x0 = Math.floor(fx); const x1 = Math.min(x0 + 1, w - 1); const tx = fx - x0;
      const a = y0 * w + x0; const b = y0 * w + x1; const c = y1 * w + x0; const d = y1 * w + x1;
      const la = small[a]; const lb = small[b]; const lc = small[c]; const ld = small[d];
      let own = la;
      const p = i * 4;
      if (lb !== la || lc !== la || ld !== la) {
        let distance = Infinity;
        for (const k of [la, lb, lc, ld]) {
          const q = palette[k].rgb;
          const far = (rgba[p] - q[0]) ** 2 + (rgba[p + 1] - q[1]) ** 2 + (rgba[p + 2] - q[2]) ** 2;
          if (far < distance) { distance = far; own = k; }
        }
      }
      labels[i] = own;
    }
  }
  labels = roundZones(labels, width, height);
  for (let y = 0, i = 0; y < height; y++) {
    const fy = Math.min(Math.max(((y + 0.5) * h) / height - 0.5, 0), h - 1);
    const y0 = Math.floor(fy); const y1 = Math.min(y0 + 1, h - 1); const ty = fy - y0;
    for (let x = 0; x < width; x++, i++) {
      const fx = Math.min(Math.max(((x + 0.5) * w) / width - 0.5, 0), w - 1);
      const x0 = Math.floor(fx); const x1 = Math.min(x0 + 1, w - 1); const tx = fx - x0;
      const a = y0 * w + x0; const b = y0 * w + x1; const c = y1 * w + x0; const d = y1 * w + x1;
      let own = labels[i];
      // Tras redondear, puede no quedar cerca ningún punto de su zona: vale el más próximo.
      if (small[a] !== own && small[b] !== own && small[c] !== own && small[d] !== own) own = small[a];
      const la = small[a]; const lb = small[b]; const lc = small[c]; const ld = small[d];
      const wa = la === own ? (1 - tx) * (1 - ty) + 1e-4 : 0; const wb = lb === own ? tx * (1 - ty) + 1e-4 : 0;
      const wc = lc === own ? (1 - tx) * ty + 1e-4 : 0; const wd = ld === own ? tx * ty + 1e-4 : 0;
      const sum = wa + wb + wc + wd;
      for (let k = 0; k < 3; k++) mid[i * 3 + k] = (blurred[a * 3 + k] * wa + blurred[b * 3 + k] * wb + blurred[c * 3 + k] * wc + blurred[d * 3 + k] * wd) / sum;
    }
  }
  const sums = palette.map(() => [0, 0, 0, 0]);
  for (let i = 0, j = 0; i < count; i++, j += 3) { const s = sums[labels[i]]; s[0] += mid[j]; s[1] += mid[j + 1]; s[2] += mid[j + 2]; s[3]++; }
  const zones = palette.map((_, k) => k).filter((k) => sums[k][3]);
  zones.forEach((k) => {
    const c = palette[k];
    c.rgb = sums[k].slice(0, 3).map((v) => Math.round(v / sums[k][3]));
    c.hex = bytesToHex(...c.rgb);
    c.lab = hexToLab(c.hex);
    c.name = describe(c.hex, wheel);
    c.light = luma(...c.rgb);
    c.share = sums[k][3] / count;
  });
  const { hue, chroma } = hexToLch(analysis.accent.hex);
  return { width, height, rgba, labels, mid, palette, zones, wheel, accent: { hue, chroma } };
}

/** Partes del color y de su contrario que más se acercan a una sombra. */
function shadeFormula(color, target, wheel) {
  let best;
  for (const parts of [[8, 1], [6, 1], [4, 1], [3, 1], [2, 1], [3, 2], [1, 1]]) {
    const hex = mix([{ hex: color.hex, parts: parts[0] }, { hex: color.complement, parts: parts[1] }]);
    const error = difference(hex, target);
    if (!best || error < best.error) best = { hex, error, parts };
  }
  // Si el contrario no lleva hasta esa sombra, mejor la receta con pinturas reales.
  if (best.error > 9) return {};
  return {
    mixed: best.hex,
    error: best.error,
    formula: [{ hex: color.hex, name: color.name, parts: best.parts[0] }, { hex: color.complement, name: describe(color.complement, wheel), parts: best.parts[1] }],
  };
}

// Ruido de valor, continuo y siempre igual: el poro del papel no debe bailar.
const NOISE = 128;
const noise = new Float32Array(NOISE * NOISE);
for (let i = 0, seed = 7; i < noise.length; i++) { seed = (seed * 16807) % 2147483647; noise[i] = seed / 2147483647; }
const smooth = new Float32Array(noise.length);
for (let y = 0; y < NOISE; y++) for (let x = 0; x < NOISE; x++) {
  let sum = 0;
  for (let v = -2; v <= 2; v++) for (let u = -2; u <= 2; u++) sum += noise[((y + v) & 127) * NOISE + ((x + u) & 127)];
  smooth[y * NOISE + x] = (sum / 25 - 0.5) * 3 + 0.5;
}

/**
 * Las cinco capas para una técnica y un soporte. `drawing` es el dibujo de partida; en cada capa `image` es
 * el cuadro al terminarla y `owner` dice de qué pocillo (1, 2...) es cada píxel; 0 no se pinta.
 */
export function buildStages(studio, technique, surface) {
  const { width, height, rgba, labels, mid, palette, zones, wheel, accent } = studio;
  const count = width * height;
  const look = TECHNIQUES[technique];
  const paper = PAPERS[surface];
  const unit = Math.max(width, height) / 900; // la textura mide lo mismo en cualquier tamaño

  // Marca del pincel, entre -1 y 1, y poro del soporte, entre 0 y 1.
  const pore = new Uint8Array(count);
  const mark = new Int8Array(count);
  const turns = palette.map((_, k) => { const angle = technique === 'lapices' ? 0.85 + (k % 3) * 0.12 : technique === 'rotuladores' ? 0.5 : k * 1.1 + 0.4; return [Math.cos(angle), Math.sin(angle)]; });
  const pitch = { oleo: 1.5, acrilico: 1.15, lapices: 2.1, rotuladores: 0.42, acuarela: 1 }[technique];
  for (let y = 0, i = 0; y < height; y++) {
    const v = y / unit;
    for (let x = 0; x < width; x++, i++) {
      const u = x / unit;
      const weave = surface === 'lienzo' ? 0.5 + 0.25 * (Math.sin(u * 1.7) * (((v / 3.7) & 1) ? 1 : -1) + Math.sin(v * 1.7) * (((u / 3.7) & 1) ? 1 : -1)) : 0;
      const fiber = (surface === 'grueso' ? smooth[((v / 1.6) & 127) * NOISE + ((u / 1.6) & 127)] : noise[(y & 127) * NOISE + (x & 127)]);
      pore[i] = Math.min(Math.max(surface === 'lienzo' ? weave * 0.8 + fiber * 0.2 : fiber, 0), 1) * 255;
      if (!look.streak) continue;
      const [cos, sin] = turns[labels[i]];
      const across = -u * sin + v * cos;
      const along = u * cos + v * sin;
      mark[i] = 127 * (0.6 * Math.sin(across * pitch + 1.6 * Math.sin(along * 0.04)) + 0.4 * Math.sin(across * pitch * 0.37 + along * 0.02));
    }
  }

  // Distancia corta al borde de la zona, para el cerco de la acuarela y las líneas del dibujo.
  const border = new Uint8Array(count);
  for (let y = 0, i = 0; y < height; y++) for (let x = 0; x < width; x++, i++) {
    const own = labels[i];
    if ((x + 1 < width && labels[i + 1] !== own) || (y + 1 < height && labels[i + width] !== own)) border[i] = 2;
    else if ((x > 1 && labels[i - 2] !== own) || (x + 3 < width && labels[i + 3] !== own) || (y > 1 && labels[i - 2 * width] !== own) || (y + 3 < height && labels[i + 3 * width] !== own)) border[i] = 1;
  }

  const drawing = new Uint8ClampedArray(count * 4);
  const isLine = (i) => (border[i] === 2 ? 1 : 0);
  for (let i = 0, p = 0, j = 0; i < count; i++, p += 4, j += 3) {
    // Lo que en la foto es más oscuro que su entorno se dibuja como línea.
    const line = Math.min(Math.max((luma(mid[j], mid[j + 1], mid[j + 2]) - luma(rgba[p], rgba[p + 1], rgba[p + 2]) - 0.05) * 5, 0), 0.62);
    const keep = (1 - Math.max(line, 0.42 * Math.min((isLine(i) * 4 + (isLine(i - 1) + isLine(i + 1) + isLine(i - width) + isLine(i + width)) * 2 + isLine(i - width - 1) + isLine(i - width + 1) + isLine(i + width - 1) + isLine(i + width + 1)) / 9, 1))) * (1 - (pore[i] / 255) * 0.05);
    for (let c = 0; c < 3; c++) drawing[p + c] = paper[c] * keep;
    drawing[p + 3] = 255;
  }

  let under = drawing;
  function layer(id, belongs, paint, describeWell, limit) {
    const n = PHASES.indexOf(id);
    const owner = new Uint8Array(count);
    const found = palette.map(() => 0);
    for (let i = 0; i < count; i++) { const k = belongs(i); if (k >= 0) { owner[i] = k + 1; found[k]++; } }
    let used = zones.filter((k) => found[k] >= Math.max(count * 0.002, 1)).sort((a, b) => found[b] - found[a]).slice(0, limit);
    if (!used.length) {
      // Imagen casi lisa: se pinta la zona mayor para que la capa no quede vacía.
      used = [zones.reduce((a, b) => (palette[b].share > palette[a].share ? b : a))];
      for (let i = 0; i < count; i++) owner[i] = labels[i] + 1;
    }
    // Las zonas demasiado pequeñas se unen a la que más se les parece.
    const place = new Uint8Array(palette.length + 1);
    palette.forEach((c, k) => {
      const home = used.includes(k) ? k : used.reduce((a, b) => (difference(palette[b].hex, c.hex) < difference(palette[a].hex, c.hex) ? b : a));
      place[k + 1] = used.indexOf(home) + 1;
    });
    const image = new Uint8ClampedArray(under);
    const sums = used.map(() => [0, 0, 0]);
    const color = [0, 0, 0];
    const cover = look.cover[n];
    // Cada capa tapa más textura que la anterior; la última apenas la deja ver.
    const strength = [1, 0.8, 0.6, 0.45, 0.22][n];
    const last = n === PHASES.length - 1;
    for (let i = 0, p = 0; i < count; i++, p += 4) {
      const own = place[owner[i]];
      owner[i] = own;
      if (!own && !last) continue;
      paint(color, labels[i], i, p);
      if (own) { const s = sums[own - 1]; s[0] += color[0]; s[1] += color[1]; s[2] += color[2]; }
      const grain = pore[i] / 255 - 0.5;
      const gain = 1 + strength * (look.streak * (mark[i] / 127) * 0.5 + look.grain * grain - (border[i] ? look.rim : 0));
      const part = last ? 1 : Math.min(1, cover - look.grain * grain * strength * 2);
      for (let c = 0; c < 3; c++) image[p + c] = under[p + c] * (1 - part) + color[c] * gain * part;
    }
    if (!last) softenEdges(image, owner, width, height);
    const wells = used.map((k) => ({ zone: k, of: palette[k].name }));
    measure(owner, wells, width, height);
    wells.forEach((well, k) => {
      well.hex = bytesToHex(...sums[k].map((v) => Math.min(v / Math.max(well.count, 1), 255)));
      well.name = describe(well.hex, wheel);
      Object.assign(well, describeWell?.(palette[well.zone], well.hex));
    });
    under = image;
    const kept = wells.filter((well) => well.count);
    return { id, image, owner, wells: kept, ...findIsles(owner, kept.length, width, height) };
  }

  const start = palette.map((c) => {
    if (look.opaque) return rgbOf(underpaint(c));
    const [L, a, b] = c.lab;
    return rgbOf(labToHex([L + (0.95 - L) * 0.6, a * 0.5, b * 0.5]));
  });
  const copy = (out, from, at) => { out[0] = from[at]; out[1] = from[at + 1]; out[2] = from[at + 2]; };
  const lightAt = (i) => luma(mid[i * 3], mid[i * 3 + 1], mid[i * 3 + 2]);

  // Color más cercano de la paleta, con memoria: los detalles repiten mucho los mismos tonos.
  const table = new Uint8Array(32768);
  const nearest = (r, g, b) => {
    const key = ((r >> 3) << 10) | ((g >> 3) << 5) | (b >> 3);
    if (!table[key]) {
      const lab = linearToLab(hexToLinear(bytesToHex((r & 248) + 4, (g & 248) + 4, (b & 248) + 4)));
      table[key] = 1 + zones.reduce((best, k) => (near(lab, 0, palette[k].lab) < near(lab, 0, palette[best].lab) ? k : best));
    }
    return table[key] - 1;
  };

  const phases = [
    layer('base', (i) => labels[i], (out, k) => copy(out, start[k], 0), null, 14),
    layer('color', (i) => labels[i], (out, k) => copy(out, palette[k].rgb, 0), null, 14),
    layer('sombras', (i) => (lightAt(i) < palette[labels[i]].light - 0.025 ? labels[i] : -1), (out, k, i) => copy(out, mid, i * 3), (c, hex) => shadeFormula(c, hex, wheel), 10),
    layer('luces', (i) => {
      const k = labels[i];
      const j = i * 3;
      if (lightAt(i) > palette[k].light + 0.02) return k;
      // También lo más vivo de la imagen, aunque no sea lo más claro.
      return accent.chroma > 0.05 && Math.abs(mid[j] - palette[k].rgb[0]) + Math.abs(mid[j + 1] - palette[k].rgb[1]) + Math.abs(mid[j + 2] - palette[k].rgb[2]) > 24 && lightAt(i) >= palette[k].light - 0.025 ? k : -1;
    }, (out, k, i) => copy(out, mid, i * 3), null, 10),
    layer('detalles', (i) => {
      const p = i * 4;
      const j = i * 3;
      const change = Math.abs(rgba[p] - mid[j]) + Math.abs(rgba[p + 1] - mid[j + 1]) + Math.abs(rgba[p + 2] - mid[j + 2]);
      return change > 40 ? nearest(rgba[p], rgba[p + 1], rgba[p + 2]) : -1;
    }, (out, k, i, p) => copy(out, rgba, p), null, 9),
  ];
  return { drawing, phases };
}
