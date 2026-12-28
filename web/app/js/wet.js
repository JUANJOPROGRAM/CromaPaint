/**
 * Lienzo donde la pintura se mezcla. Sin DOM: se prueba con Node y se porta a Kotlin.
 *
 * Fresco: cada punto del lienzo y cada cerda del pincel guardan cuánta pintura tienen y qué parte es la
 * de encima. Al pasar, las dos intercambian pintura: el pincel arrastra la de abajo y se va ensuciando.
 * Seco: lo de abajo no se mueve; cada pasada añade una capa que deja ver la anterior.
 */
import { glaze, mix } from './color.js';

export const W = 480;
export const H = 360;
export const BRUSHES = [14, 26, 42];
/** Suave, media y fuerte: pintura que se intercambia en fresco y grosor de cada pasada en seco. */
export const PRESSURES = [{ flow: 0.05, coat: 0.1 }, { flow: 0.13, coat: 0.25 }, { flow: 0.34, coat: 0.7 }];
const SHARES = 96;
const FILMS = 24;
const COATS = 128;
const THICKEST = 4;
const LOADED = 8; // Pintura que carga una cerda, frente a 1 de un punto del lienzo.
const CLEAN = 0.6;

/** Huella del pincel: borde suave y cerdas. Siempre la misma para cada tamaño. */
function makeStamp(radius) {
  let seed = radius * 7919;
  const random = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
  const size = radius * 2 + 1;
  const row = Math.ceil(size / 4) + 2;
  const grain = Array.from({ length: row * row }, random);
  const at = (x, y) => grain[y * row + x];
  // Ruido suavizado: cerdas sin cuadrícula.
  const hairAt = (x, y) => {
    const [i, j] = [Math.floor(x / 4), Math.floor(y / 4)];
    const [u, v] = [x / 4 - i, y / 4 - j];
    return (at(i, j) * (1 - u) + at(i + 1, j) * u) * (1 - v) + (at(i, j + 1) * (1 - u) + at(i + 1, j + 1) * u) * v;
  };
  const data = new Float32Array(size * size);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const d = Math.hypot(x - radius, y - radius) / radius;
    if (d >= 1) continue;
    const hair = hairAt(x, y);
    data[y * size + x] = Math.min((1 - d * d) * 1.6, 1) * (0.25 + 1.1 * hair * hair);
  }
  return { radius, size, data };
}

const bytes = (color) => [1, 3, 5].map((i) => parseInt(color.slice(i, i + 2), 16));

export class WetCanvas {
  constructor() {
    this.stamps = BRUSHES.map(makeStamp);
    this.film = new Float32Array(W * H); // pintura fresca que hay
    this.share = new Float32Array(W * H); // qué parte de ella es la de encima
    this.coat = new Float32Array(W * H); // grosor de la capa de encima, en seco
    this.before = new Float32Array(W * H);
    this.pass = new Float32Array(W * H);
    this.wet = true;
    // El color de abajo ocupa el centro, con el borde algo irregular.
    this.covered = new Uint8Array(W * H);
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
      const wobbleX = 4 * Math.sin(y / 17) + 2 * Math.sin(y / 5);
      const wobbleY = 4 * Math.sin(x / 23) + 2 * Math.sin(x / 7);
      this.covered[y * W + x] = Math.abs(x - W / 2) < W * 0.33 + wobbleX && Math.abs(y - H / 2) < H * 0.33 + wobbleY ? 1 : 0;
    }
    this.clear();
  }

  clear() {
    this.film.set(this.covered);
    this.share.fill(0);
    this.coat.fill(0);
  }

  /** Colores de cada situación posible, calculados una vez. */
  setColors(under, over, white) {
    this.wetTable = new Uint8Array(FILMS * SHARES * 3);
    for (let s = 0; s < SHARES; s++) {
      const f = s / (SHARES - 1);
      for (let k = 0; k < FILMS; k++) {
        // Una capa fina sobre blanco se mezcla con él: si no, saldría fosforescente.
        const thin = (1 - k / (FILMS - 1)) ** 2;
        const hex = mix([{ hex: white, parts: thin }, { hex: under, parts: (1 - thin) * (1 - f) }, { hex: over, parts: (1 - thin) * f }]);
        this.wetTable.set(bytes(hex), (k * SHARES + s) * 3);
      }
    }
    this.dryTables = [0, 1].map((base) => {
      const table = new Uint8Array(COATS * 3);
      for (let k = 0; k < COATS; k++) {
        const thick = (k / (COATS - 1)) ** 2 * THICKEST;
        const thin = Math.exp(-3 * thick);
        table.set(bytes(base ? glaze(under, over, thick) : mix([{ hex: white, parts: thin }, { hex: over, parts: 1 - thin }])), k * 3);
      }
      return table;
    });
  }

  /** Empieza una pasada. clean: pincel sin pintura, solo mezcla lo que hay (en fresco). */
  begin(brush, pressure, clean = false) {
    this.stamp = this.stamps[brush];
    this.press = PRESSURES[pressure];
    this.clean = clean;
    this.capacity = clean ? CLEAN : LOADED;
    const n = this.stamp.data.length;
    this.held = new Float32Array(n).fill(clean ? 0 : LOADED);
    this.mine = new Float32Array(n).fill(clean ? 0 : 1);
    this.dipped = !clean;
    this.before.set(this.coat);
    this.pass.fill(0);
  }

  /** Un toque. force: presión del lápiz, 1 si no se sabe. Devuelve la zona tocada. */
  dab(cx, cy, force = 1) {
    const { radius, size, data } = this.stamp;
    const left = Math.round(cx) - radius;
    const up = Math.round(cy) - radius;
    const box = [Math.max(left, 0), Math.max(up, 0), Math.min(left + size, W), Math.min(up + size, H)];
    const flow = this.press.flow * force;
    const { film, share, held, mine, coat, before, pass, capacity } = this;
    if (!this.dipped) {
      // El pincel limpio se empapa donde se apoya: así reparte la pintura sin llevársela.
      this.dipped = true;
      for (let y = box[1]; y < box[3]; y++) for (let x = box[0]; x < box[2]; x++) {
        const c = (y - up) * size + (x - left);
        held[c] = capacity * film[y * W + x];
        mine[c] = share[y * W + x];
      }
    }
    for (let y = box[1]; y < box[3]; y++) for (let x = box[0]; x < box[2]; x++) {
      const c = (y - up) * size + (x - left);
      if (!data[c]) continue;
      const i = y * W + x;
      if (!this.wet) {
        if (this.clean) continue;
        pass[i] += Math.min(data[c] * 0.16, 1) * (1 - pass[i]);
        coat[i] = Math.min(Math.max(coat[i], before[i] + pass[i] * this.press.coat * force), THICKEST);
        continue;
      }
      const a = Math.min(data[c] * flow, 0.9);
      const taken = a * film[i];
      const given = (a * held[c]) / capacity;
      const left1 = film[i] - taken;
      const left2 = held[c] - given;
      const was = share[i];
      if (left1 + given > 1e-6) share[i] = (left1 * was + given * mine[c]) / (left1 + given);
      if (left2 + taken > 1e-6) mine[c] = (left2 * mine[c] + taken * was) / (left2 + taken);
      film[i] = Math.min(left1 + given, 1);
      held[c] = left2 + taken;
      if (!this.clean) {
        // El pincel sigue soltando pintura de su interior.
        const fresh = 0.01 * capacity;
        mine[c] = (held[c] * mine[c] + fresh) / (held[c] + fresh);
        held[c] = Math.min(held[c] + fresh, capacity);
      }
    }
    return box;
  }

  /** Un tramo, con toques muy juntos. */
  stroke(x0, y0, x1, y1, force = 1) {
    const count = Math.max(1, Math.round(Math.hypot(x1 - x0, y1 - y0) / (this.stamp.radius / 5)));
    const all = [W, H, 0, 0];
    for (let k = 1; k <= count; k++) {
      const box = this.dab(x0 + ((x1 - x0) * k) / count, y0 + ((y1 - y0) * k) / count, force);
      all[0] = Math.min(all[0], box[0]); all[1] = Math.min(all[1], box[1]); all[2] = Math.max(all[2], box[2]); all[3] = Math.max(all[3], box[3]);
    }
    return all;
  }

  /** Pincelada de muestra: cruza del blanco al color de abajo. */
  sample(offset, brush, pressure, clean) {
    this.begin(brush, pressure, clean);
    let last = null;
    for (let i = 0; i <= 40; i++) {
      const f = i / 40;
      const next = [40 + 400 * f, H * 0.62 + offset - 90 * f + 22 * Math.sin(f * 7)];
      if (last) this.stroke(...last, ...next);
      last = next;
    }
  }

  /** Deja en out[at..at+2] el color de un punto. */
  color(i, out, at) {
    let table;
    let k;
    if (this.wet) {
      table = this.wetTable;
      k = Math.round(this.film[i] * (FILMS - 1)) * SHARES + Math.round(this.share[i] * (SHARES - 1));
    } else {
      table = this.dryTables[this.covered[i]];
      k = Math.round(Math.sqrt(this.coat[i] / THICKEST) * (COATS - 1));
    }
    out[at] = table[k * 3];
    out[at + 1] = table[k * 3 + 1];
    out[at + 2] = table[k * 3 + 2];
  }

  /** Lo que hay alrededor de un punto: { rgb, film, share, coat, onBase }. */
  look(cx, cy) {
    const sum = { rgb: [0, 0, 0], film: 0, share: 0, coat: 0, onBase: 0 };
    const one = [0, 0, 0];
    let n = 0;
    for (let y = Math.round(cy) - 6; y <= Math.round(cy) + 6; y++) for (let x = Math.round(cx) - 6; x <= Math.round(cx) + 6; x++) {
      if (x < 0 || y < 0 || x >= W || y >= H) continue;
      const i = y * W + x;
      this.color(i, one, 0);
      one.forEach((v, c) => { sum.rgb[c] += v; });
      sum.film += this.film[i];
      sum.share += this.share[i] * this.film[i];
      sum.coat += this.coat[i];
      sum.onBase += this.covered[i];
      n++;
    }
    if (!n) return null;
    return { rgb: sum.rgb.map((v) => v / n), film: sum.film / n, share: sum.film ? sum.share / sum.film : 0, coat: sum.coat / n, onBase: sum.onBase / n > 0.5 };
  }
}
