/**
 * Lienzo que se pinta por capas. La pintura ya está calculada: cada pincelada solo descubre su trozo,
 * así que la mano mueve imágenes en la tarjeta gráfica y no píxeles uno a uno.
 */
import { reducedMotion } from './liquid-glass.js';

const FULL = 0.7; // Con esta parte cubierta, el trozo se completa solo.
const CELL = 5; // La cuenta de lo pintado se lleva en una rejilla.

/** Huella de cada útil: grosor, número de cerdas y cuánto cubre una pasada. */
const BRUSHES = {
  oleo: { size: 1, hairs: 15, alpha: 0.72, soft: 0.5 },
  acrilico: { size: 1, hairs: 11, alpha: 0.85, soft: 0.7 },
  acuarela: { size: 1.15, hairs: 0, alpha: 0.5, soft: 0.5 },
  lapices: { size: 0.6, hairs: 9, alpha: 0.6, soft: 0.12 },
  rotuladores: { size: 0.75, hairs: 0, alpha: 0.95, soft: 0.95 },
};

const make = (width, height) => Object.assign(document.createElement('canvas'), { width, height });
const canvasOf = (pixels, width, height) => {
  const canvas = make(width, height);
  canvas.getContext('2d').putImageData(new ImageData(pixels, width, height), 0, 0);
  return canvas;
};

export class Painter {
  /** `hatch`: lienzo donde se raya lo que falta. `veil`: el que apaga todo lo demás. onIsle(): un trozo listo. onBrush(x, y, color): dónde va el pincel cuando pinta solo. */
  constructor(canvas, data, { hatch = null, veil = null, onZone = () => {}, onIsle = () => {}, onBrush = () => {} } = {}) {
    Object.assign(this, { canvas, data, hatch, veil, onIsle, onZone, onBrush, width: data.width, height: data.height, layers: [], images: [], at: 0, jobs: new Set(), frame: 0 });
    canvas.width = this.width;
    canvas.height = this.height;
    this.context = canvas.getContext('2d');
    for (const sheet of [hatch, veil]) if (sheet) { sheet.width = this.width; sheet.height = this.height; }
    this.radius = Math.max(this.width, this.height) * 0.045;
    this.scratch = make(1, 1);
  }

  /** Capas de una técnica: {drawing, phases, technique}. */
  load(stages) {
    this.stop();
    this.brush = BRUSHES[stages.technique];
    this.stages = stages;
    this.images = [];
    this.layers = stages.phases.map((phase) => ({ ...phase, done: phase.wells.map(() => false), zones: [], isles: phase.isles.map((isle) => ({ ...isle, done: false })), ...this.grid(phase) }));
  }

  grid({ isle, isles }) {
    const across = Math.ceil(this.width / CELL);
    const down = Math.ceil(this.height / CELL);
    const cells = new Uint16Array(across * down);
    const total = isles.map(() => 0);
    for (let y = 0; y < down; y++) for (let x = 0; x < across; x++) {
      const own = isle[Math.min(y * CELL + 2, this.height - 1) * this.width + Math.min(x * CELL + 2, this.width - 1)];
      cells[y * across + x] = own;
      if (own) total[own - 1]++;
    }
    // Una línea muy fina puede no caer en la rejilla: cuenta por su punto central.
    isles.forEach(({ x, y }, n) => { if (!total[n]) { cells[Math.floor(y / CELL) * across + Math.floor(x / CELL)] = n + 1; total[n] = 1; } });
    return { across, down, cells, total, touched: new Uint8Array(cells.length), painted: isles.map(() => 0) };
  }

  /** Cuadro antes de la capa n; con n = 5, terminado. */
  image(n) {
    this.images[n] ??= canvasOf(n ? this.stages.phases[n - 1].image : this.stages.drawing, this.width, this.height);
    return this.images[n];
  }

  /** La pintura de un pocillo, transparente fuera de su zona. */
  zone(n) { return (this.layer.zones[n] ??= this.cut(this.layer.owner, n + 1, this.layer.wells[n])); }

  /** Recorta de la capa lo que tenga ese número. */
  cut(map, id, box) {
    const reach = 2; // la pintura se funde un poco con la de al lado
    const left = Math.max(box.left - reach, 0);
    const top = Math.max(box.top - reach, 0);
    const w = Math.min(box.right + reach, this.width - 1) - left + 1;
    const h = Math.min(box.bottom + reach, this.height - 1) - top + 1;
    const part = this.cover((i) => map[i] === id, left, top, w, h);
    const from = this.layer.image;
    const pixels = new ImageData(w, h);
    const to = pixels.data;
    for (let y = 0; y < h; y++) for (let x = 0, i = (y + top) * this.width + left, o = y * w; x < w; x++, i++, o++) {
      if (!part[o]) continue;
      const alpha = map[i] === id ? 255 : (part[o] - 2) * 16;
      if (alpha <= 0) continue;
      to[o * 4] = from[i * 4]; to[o * 4 + 1] = from[i * 4 + 1]; to[o * 4 + 2] = from[i * 4 + 2]; to[o * 4 + 3] = alpha;
    }
    const canvas = make(w, h);
    canvas.getContext('2d').putImageData(pixels, 0, 0);
    return { canvas, left, top };
  }

  /** De los 25 píxeles que rodean a cada uno, cuántos cumplen. Da bordes suaves en vez de escalones. */
  cover(test, left, top, w, h) {
    const one = new Uint8Array(w * h);
    const row = new Uint8Array(w * h);
    const out = new Uint8Array(w * h);
    for (let y = 0, o = 0; y < h; y++) for (let x = 0, i = (y + top) * this.width + left; x < w; x++, i++, o++) one[o] = test(i) ? 1 : 0;
    // Fuera de la caja se repite el último píxel: el borde del cuadro no se desvanece.
    for (let y = 0; y < h; y++) {
      const at = y * w;
      let sum = one[at] * 3 + one[at + Math.min(1, w - 1)] + one[at + Math.min(2, w - 1)];
      for (let x = 0; x < w; x++) { row[at + x] = sum; sum += one[at + Math.min(x + 3, w - 1)] - one[at + Math.max(x - 2, 0)]; }
    }
    for (let x = 0; x < w; x++) {
      let sum = row[x] * 3 + row[Math.min(1, h - 1) * w + x] + row[Math.min(2, h - 1) * w + x];
      for (let y = 0; y < h; y++) { out[y * w + x] = sum; sum += row[Math.min(y + 3, h - 1) * w + x] - row[Math.max(y - 2, 0) * w + x]; }
    }
    return out;
  }

  get layer() { return this.layers[this.at]; }
  get complete() { return this.layer.done.every(Boolean); }
  get finished() { return this.image(this.layers.length); }

  show(at) {
    this.stop();
    if (this.at !== at) this.layer.zones = [];
    this.at = at;
    this.context.drawImage(this.image(at), 0, 0);
    const layer = this.layer;
    layer.done.forEach((done, n) => { if (done) this.stamp(n); else this.forget(n); });
    this.exact();
  }

  still(canvas) {
    this.stop();
    this.context.drawImage(canvas, 0, 0, this.width, this.height);
  }

  stamp(n) {
    const zone = this.zone(n);
    this.context.drawImage(zone.canvas, zone.left, zone.top);
  }

  forget(n) {
    const layer = this.layer;
    layer.isles.forEach((isle, k) => { if (isle.well === n) { isle.done = false; layer.painted[k] = 0; } });
    for (let i = 0; i < layer.cells.length; i++) if (layer.isles[layer.cells[i] - 1]?.well === n) layer.touched[i] = 0;
  }

  /** Trozos de un color que faltan por pintar. */
  left(n) { return this.layer.done[n] ? [] : this.layer.isles.filter((isle) => isle.well === n && !isle.done); }

  /** Señala un color: raya sus trozos y apaga lo demás. Se dibuja una vez; después solo se borra. */
  mark(n) {
    if (!this.hatch) return;
    const g = this.hatch.getContext('2d');
    g.clearRect(0, 0, this.width, this.height);
    const mask = this.shade(n);
    if (!mask) return;
    g.drawImage(mask, 0, 0);
    g.globalCompositeOperation = 'source-in';
    g.fillStyle = g.createPattern(this.stripes(this.layer.wells[n].hex), 'repeat');
    g.fillRect(0, 0, this.width, this.height);
    g.globalCompositeOperation = 'source-over';
  }

  /** Rayas del propio color, para que se vea qué pintura va ahí. */
  stripes(hex) {
    const size = Math.max(8, Math.round(Math.max(this.width, this.height) / 62));
    const tile = make(size, size);
    const t = tile.getContext('2d');
    const rgb = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
    const pale = 0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2] > 185;
    t.fillStyle = 'rgb(255 255 255 / 0.86)';
    t.fillRect(0, 0, size, size);
    t.strokeStyle = pale ? `rgb(${rgb.map((v) => Math.round(v * 0.74)).join(' ')})` : hex;
    t.lineWidth = size / 3.2;
    for (const o of [-size, 0, size]) { t.beginPath(); t.moveTo(o - size, size * 2); t.lineTo(o + size * 2, -size); t.stroke(); }
    return tile;
  }

  /** Velo sobre lo que no toca, con el contorno de lo que sí. Devuelve la silueta de lo que falta. */
  shade(n) {
    const { width, height, veil } = this;
    const v = veil?.getContext('2d');
    v?.clearRect(0, 0, width, height);
    const missing = n === null ? [] : this.left(n);
    if (!missing.length) return null;
    const { isle, isles } = this.layer;
    const wanted = new Uint8Array(isles.length + 1);
    isles.forEach((one, k) => { if (missing.includes(one)) wanted[k + 1] = 1; });
    const pixels = new ImageData(width, height);
    const to = new Uint32Array(pixels.data.buffer);
    const part = this.cover((i) => wanted[isle[i]], 0, 0, width, height);
    for (let i = 0; i < to.length; i++) if (part[i] > 6) to[i] = (Math.min((part[i] - 6) * 20, 255) << 24) | 0x141414;
    const mask = make(width, height);
    mask.getContext('2d').putImageData(pixels, 0, 0);
    if (v) {
      v.fillStyle = 'rgb(236 236 236 / 0.66)';
      v.fillRect(0, 0, width, height);
      const line = Math.max(2, Math.max(width, height) / 420);
      for (let k = 0; k < 8; k++) v.drawImage(mask, Math.cos(k * 0.7854) * line, Math.sin(k * 0.7854) * line);
      v.globalCompositeOperation = 'destination-out';
      v.drawImage(mask, 0, 0);
      v.globalCompositeOperation = 'source-over';
    }
    return mask;
  }

  wellAt(x, y) { return this.layer.owner[Math.floor(y) * this.width + Math.floor(x)] - 1; }

  /** Una pasada de pincel por varios puntos; no se sale de la zona del color. */
  dab(points, radius, zone) {
    const pad = radius + 2;
    const xs = points.map((p) => p[0]);
    const ys = points.map((p) => p[1]);
    const left = Math.floor(Math.min(...xs) - pad);
    const top = Math.floor(Math.min(...ys) - pad);
    const w = Math.ceil(Math.max(...xs) + pad) - left;
    const h = Math.ceil(Math.max(...ys) + pad) - top;
    const { scratch, brush } = this;
    if (scratch.width < w || scratch.height < h) { scratch.width = Math.max(scratch.width, w); scratch.height = Math.max(scratch.height, h); }
    const g = scratch.getContext('2d');
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.globalCompositeOperation = 'source-over';
    g.clearRect(0, 0, w, h);
    g.translate(-left, -top);
    g.lineCap = g.lineJoin = 'round';
    const line = (context, width, alpha, dx = 0, dy = 0) => {
      context.globalAlpha = alpha;
      context.lineWidth = width;
      context.beginPath();
      points.forEach(([x, y], i) => (i ? context.lineTo(x + dx, y + dy) : context.moveTo(x + dx, y + dy)));
      if (points.length === 1) context.lineTo(points[0][0] + dx + 0.01, points[0][1] + dy);
      context.stroke();
    };
    g.strokeStyle = '#000';
    line(g, radius * 1.7, brush.alpha * brush.soft);
    const [first] = points;
    const end = points.at(-1);
    const long = Math.hypot(end[0] - first[0], end[1] - first[1]) || 1;
    const nx = -(end[1] - first[1]) / long;
    const ny = (end[0] - first[0]) / long;
    for (let k = 0; k < brush.hairs; k++) {
      // Cerdas repartidas de lado a lado, unas más cargadas que otras.
      const off = ((k + 0.5) / brush.hairs * 2 - 1) * radius * 0.92;
      line(g, (radius * 2.1) / brush.hairs, brush.alpha * (0.55 + 0.45 * Math.sin(k * 2.4) ** 2), nx * off, ny * off);
    }
    g.globalAlpha = 1;
    g.globalCompositeOperation = 'source-in';
    g.drawImage(zone.canvas, zone.left, zone.top);
    // source-in solo borra dentro de lo dibujado: se recorta al trozo limpio.
    this.context.drawImage(scratch, 0, 0, w, h, left, top, w, h);
    if (this.hatch) {
      const u = this.hatch.getContext('2d');
      u.globalCompositeOperation = 'destination-out';
      u.strokeStyle = '#000';
      line(u, radius * 1.8, 1);
      u.globalAlpha = 1;
      u.globalCompositeOperation = 'source-over';
    }
  }

  count(points, radius, n) {
    const layer = this.layer;
    const reach = (radius * 0.9) ** 2;
    points.forEach(([bx, by], s) => {
      const [ax, ay] = points[Math.max(s - 1, 0)];
      const dx = bx - ax;
      const dy = by - ay;
      const long = dx * dx + dy * dy || 1;
      const x1 = Math.min(layer.across - 1, Math.floor((Math.max(ax, bx) + radius) / CELL));
      const y1 = Math.min(layer.down - 1, Math.floor((Math.max(ay, by) + radius) / CELL));
      for (let y = Math.max(0, Math.floor((Math.min(ay, by) - radius) / CELL)); y <= y1; y++) {
        for (let x = Math.max(0, Math.floor((Math.min(ax, bx) - radius) / CELL)); x <= x1; x++) {
          const i = y * layer.across + x;
          const id = layer.cells[i] - 1;
          if (id < 0 || layer.touched[i] || layer.isles[id].well !== n) continue;
          const px = x * CELL + 2 - ax;
          const py = y * CELL + 2 - ay;
          const t = Math.min(Math.max((px * dx + py * dy) / long, 0), 1);
          if ((px - dx * t) ** 2 + (py - dy * t) ** 2 < reach) { layer.touched[i] = 1; layer.painted[id]++; }
        }
      }
    });
  }

  /** Pincelada de la mano. `fine`: con el cuadro acercado, el pincel es más fino. */
  stroke(points, n, fine = 1) {
    const layer = this.layer;
    if (layer.done[n]) return;
    const radius = this.radius * this.brush.size * fine;
    this.dab(points, radius, this.zone(n));
    this.count(points, radius, n);
    layer.isles.forEach((isle, k) => {
      if (isle.well !== n || isle.done || layer.painted[k] < layer.total[k] * FULL) return;
      isle.done = true;
      this.press(this.cut(layer.isle, k + 1, isle));
      this.shade(n);
      this.onIsle(n);
    });
    this.settle(n);
  }

  /** Deja un trozo exacto y sin rayas. */
  press({ canvas, left, top }) {
    this.context.drawImage(canvas, left, top);
    const g = this.hatch?.getContext('2d');
    if (!g) return;
    g.globalCompositeOperation = 'destination-out';
    g.drawImage(canvas, left, top);
    g.globalCompositeOperation = 'source-over';
  }

  /** Con todos sus trozos listos, el color se da por hecho y se completan las motas. */
  settle(n) {
    const layer = this.layer;
    if (layer.done[n] || this.left(n).length) return;
    layer.done[n] = true;
    this.stamp(n);
    this.exact();
    this.onZone(n);
  }

  /** Con la capa entera pintada se pone la imagen calculada: así las uniones quedan perfectas. */
  exact() { if (this.complete && !this.jobs.size) this.context.drawImage(this.image(this.at + 1), 0, 0); }

  /** Número del trozo marcado en un punto, o 0. */
  isleAt(x, y) { return this.layer.isle[Math.floor(y) * this.width + Math.floor(x)]; }

  /** Pinta solo un trozo. */
  fillIsle(id, from) {
    const layer = this.layer;
    const isle = layer.isles[id - 1];
    if (!isle || isle.done || layer.done[isle.well]) return;
    isle.done = true;
    this.onIsle(isle.well);
    this.sweep(isle.well, this.cut(layer.isle, id, isle), isle, from, 620);
  }

  /** Completa un color entero. */
  fill(n, from = null, ms = 900) {
    const layer = this.layer;
    if (layer.done[n]) return;
    layer.done[n] = true;
    this.onZone(n);
    this.sweep(n, this.zone(n), layer.wells[n], from, ms);
  }

  /** Pasadas de pincel en zigzag, que empiezan por el lado de la mano. */
  sweep(n, zone, { left, top, right, bottom }, from, ms) {
    if (reducedMotion()) { this.press(zone); this.settle(n); return; }
    const w = right - left;
    const h = bottom - top;
    const radius = Math.max(Math.min(w, h) / 5, Math.max(w, h) / 13, 6);
    const rows = Math.max(2, Math.ceil((h + w * 0.3) / (radius * 1.45)));
    const path = [];
    // Pasadas inclinadas, como mueve la mano una persona diestra.
    for (let k = 0; k <= rows; k++) {
      const y = top + (k / rows) * (h + w * 0.3);
      const ends = [[left, y], [right, y - w * 0.3]];
      path.push(...(k % 2 ? ends.reverse() : ends));
    }
    if (from && from[1] > top + h / 2) path.reverse();
    let length = 0;
    const marks = path.map((p, i) => (length += i ? Math.hypot(p[0] - path[i - 1][0], p[1] - path[i - 1][1]) : 0));
    this.jobs.add({ n, zone, path, marks, length, radius, ms, start: 0, at: 0, last: path[0] });
    this.run();
  }

  run() { this.frame ||= requestAnimationFrame((now) => this.tick(now)); }

  tick(now) {
    this.frame = 0;
    const [lead] = this.jobs;
    for (const job of this.jobs) {
      job.start ||= now;
      const f = Math.min((now - job.start) / job.ms, 1);
      if (f < 0.86) {
        const t = f / 0.86;
        const goal = job.length * (t < 0.5 ? 2 * t * t : 1 - (2 - 2 * t) ** 2 / 2);
        const points = [job.last];
        while (job.marks[job.at + 1] <= goal) points.push(job.path[++job.at]);
        const a = job.path[job.at];
        const b = job.path[job.at + 1] ?? a;
        const part = (goal - job.marks[job.at]) / ((job.marks[job.at + 1] ?? goal + 1) - job.marks[job.at]);
        job.last = [a[0] + (b[0] - a[0]) * part, a[1] + (b[1] - a[1]) * part];
        points.push(job.last);
        this.dab(points, job.radius, job.zone);
        if (job === lead) this.onBrush(job.last[0], job.last[1], this.layer.wells[job.n].hex);
        continue;
      }
      // Remate: la zona queda exacta con un fundido corto.
      this.context.globalAlpha = f >= 1 ? 1 : 0.35;
      if (f >= 1) this.press(job.zone); else this.context.drawImage(job.zone.canvas, job.zone.left, job.zone.top);
      this.context.globalAlpha = 1;
      if (f >= 1) { this.jobs.delete(job); this.settle(job.n); this.exact(); if (!this.jobs.size) this.onBrush(null); }
    }
    if (this.jobs.size) this.run();
  }

  /** Termina de golpe lo que estuviera pintándose. */
  stop() {
    cancelAnimationFrame(this.frame);
    this.frame = 0;
    const jobs = [...this.jobs];
    this.jobs.clear();
    if (jobs.length) this.onBrush(null);
    for (const { n, zone } of jobs) { this.press(zone); if (!this.left(n).length) { this.layer.done[n] = true; this.stamp(n); } }
  }

  clear(at = this.at) {
    this.stop();
    this.layers[at].done.fill(false);
    if (at === this.at) this.show(at);
  }

  /** Suelta los lienzos guardados: en iPhone la memoria para dibujos es poca y tarda en liberarse sola. */
  release() {
    this.stop();
    const held = [...this.images, ...this.layers.flatMap((layer) => layer.zones.map((zone) => zone?.canvas))];
    held.forEach((canvas) => { if (canvas) canvas.width = canvas.height = 0; });
    this.images = [];
    this.layers = [];
  }

  clearAll() { this.stop(); this.layers.forEach((layer) => layer.done.fill(false)); }
}
