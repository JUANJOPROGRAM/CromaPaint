import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createWheel, curveToLinear, describe, difference, glaze, hexToLch, linearToHex, mix, recipe, reflectance } from '../app/js/color.js';
import { blend, compare, matchLight, verdict } from '../app/js/compare.js';
import { H, W, WetCanvas } from '../app/js/wet.js';
import { analyze, renderView } from '../app/js/guide.js';
import { buildStages, prepareStudio, shrink, PHASES, TECHNIQUES } from '../app/js/studio.js';
import { samplePhoto } from './sample.js';

const content = JSON.parse(readFileSync(new URL('../app/data/content.json', import.meta.url)));
const wheel = createWheel(content.wheel);
const by = Object.fromEntries([...content.wheel, ...content.paints, { id: 'negro', hex: content.black }].map((c) => [c.id, c.hex]));
const pair = (a, b, x = 1, y = 1) => mix([{ hex: by[a], parts: x }, { hex: by[b], parts: y }]);
const chroma = (hex) => hexToLch(hex).chroma;

test('la reflectancia reproduce cada color de partida', () => {
  for (const c of [...content.wheel, ...content.paints]) {
    assert.ok(difference(c.hex, linearToHex(curveToLinear(reflectance(c.hex)))) < 1, c.name);
  }
});

test('los primarios dan los secundarios', () => {
  assert.match(wheel.nearest(pair('amarillo', 'azul')).id, /verde/);
  assert.match(wheel.nearest(pair('amarillo', 'rojo')).id, /naranja/);
  assert.match(wheel.nearest(pair('rojo', 'azul')).id, /violeta/);
});

test('los complementarios se apagan y los análogos no', () => {
  for (let i = 0; i < 6; i++) {
    const [a, b] = [content.wheel[i], content.wheel[i + 6]];
    assert.ok(chroma(pair(a.id, b.id)) < 0.6 * Math.max(chroma(a.hex), chroma(b.hex)), `${a.name} + ${b.name}`);
  }
  assert.ok(chroma(pair('azul', 'azul-verde')) > 0.09);
});

test('las proporciones y el orden importan', () => {
  assert.ok(difference(pair('amarillo', 'azul', 4, 1), by.amarillo) < difference(pair('amarillo', 'azul', 1, 4), by.amarillo));
  assert.ok(difference(glaze(by.rojo, by.verde, 0.5), glaze(by.verde, by.rojo, 0.5)) > 5);
});

test('una capa fina deja ver la base y una gruesa la cubre', () => {
  assert.equal(glaze(by.rojo, by.verde, 0), by.rojo);
  assert.ok(difference(glaze(by.rojo, by.verde, 8), by.verde) < 2);
});

test('el círculo es coherente', () => {
  content.wheel.forEach((c, i) => {
    assert.ok(wheel.gap(wheel.position(c.hex), i) < 0.01, c.name);
    assert.ok(difference(wheel.complement(c.hex), content.wheel[(i + 6) % 12].hex) < 1, c.name);
  });
});

test('las recetas se acercan a colores habituales', () => {
  for (const target of ['#c89a7c', '#4a6b3a', '#87a9c9', '#e8d9c0', '#d9291c']) {
    const r = recipe(target, content.paints);
    assert.ok(r.error < 6, `${target}: ${r.error}`);
    assert.ok(difference(mix(r.items.map((i) => ({ ...i.paint, parts: i.parts }))), r.hex) < 1);
  }
});

test('los contenidos no tienen referencias rotas', () => {
  const ids = new Set([...Object.keys(by), 'blanco', 'negro']);
  content.mixPresets.forEach((p) => p.items.forEach(([id]) => assert.ok(ids.has(id), id)));
  for (const lesson of content.lessons) {
    assert.ok(lesson.quiz.options[lesson.quiz.answer]);
    for (const b of lesson.blocks) for (const id of [b.a, b.b, b.left, b.right, b.color, ...(b.colors ?? [])]) if (id) assert.ok(ids.has(id), id);
  }
});

test('la guía lee un paisaje sencillo', () => {
  const photo = samplePhoto();
  const a = analyze(photo.data, photo.width, photo.height, wheel, content);
  assert.match(a.dominant.name, /azul/);
  assert.match(a.accent.name, /naranja/);
  assert.ok(Math.abs(a.palette.reduce((s, c) => s + c.share, 0) - 1) < 0.05);
  assert.doesNotMatch(JSON.stringify(a.steps), /[{]\w+[}]|undefined/);
  for (const step of a.steps) assert.equal(renderView(a, step.view).length, photo.data.length);
});

test('imágenes extremas no rompen la guía', () => {
  for (const value of [0, 128, 255]) {
    const data = new Uint8ClampedArray(20 * 20 * 4).fill(value);
    const a = analyze(data, 20, 20, wheel, content);
    assert.ok(a.palette.length >= 1);
    assert.doesNotMatch(JSON.stringify(a.steps), /undefined|NaN/);
  }
  assert.equal(describe('#ffffff', wheel), 'blanco');
});

// Imagen con zonas, degradados, líneas finas y manchas pequeñas: lo que hace difícil una ilustración.
function complexPhoto(width = 300, height = 220) {
  const data = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) {
    let c = y < 90 ? [90 + y, 30, 60 + y / 2] : [40, 34 + y / 4, 90];
    const r = Math.hypot(x - 150, y - 110);
    if (r < 70) c = [235 - r, 190 - r * 0.9, 160 - r * 0.7];
    if (Math.abs(r - 70) < 1.5 || (r < 70 && (x + y) % 23 === 0)) c = [18, 14, 16];
    if (Math.hypot(x - 170, y - 90) < 7) c = [180, 20, 30];
    data.set([...c, 255], (y * width + x) * 4);
  }
  return { data, width, height };
}
const studioOf = (p) => {
  const small = shrink(p.data, p.width, p.height, 480);
  return prepareStudio(analyze(small.rgba, small.width, small.height, wheel, content), { rgba: p.data, width: p.width, height: p.height }, wheel);
};
const gapTo = (image, photo) => { let sum = 0; for (let i = 0; i < photo.length; i++) if (i % 4 !== 3) sum += Math.abs(image[i] - photo[i]); return sum / (photo.length * 0.75); };

test('el taller reparte cada píxel en sus pocillos', () => {
  const smooth = { width: 30, height: 20, data: new Uint8ClampedArray(2400).fill(128) };
  for (const p of [samplePhoto(), smooth, complexPhoto()]) {
    const { drawing, phases } = buildStages(studioOf(p), 'oleo', 'lienzo');
    assert.equal(drawing.length, p.data.length);
    assert.deepEqual(phases.map((f) => f.id), PHASES);
    for (const f of phases) {
      assert.ok(f.wells.length >= 1, f.id);
      const counted = f.wells.map(() => 0);
      f.owner.forEach((o) => { if (o) counted[o - 1]++; });
      f.wells.forEach((w, n) => {
        assert.equal(w.count, counted[n]);
        assert.match(w.hex, /^#[0-9a-f]{6}$/);
        assert.ok(w.name);
        assert.equal(f.owner[w.y * p.width + w.x], n + 1, 'el número cae dentro de su zona');
      });
    }
    for (const f of phases) {
      const marked = f.wells.map(() => 0);
      f.isles.forEach((isle, k) => {
        marked[isle.well]++;
        assert.equal(f.isle[isle.y * p.width + isle.x], k + 1, 'el número cae dentro de su trozo');
      });
      assert.ok(marked.every((n) => n >= 1 && n <= 8), 'cada color señala entre 1 y 8 trozos');
      f.isle.forEach((id, i) => { if (id && f.owner[i] !== f.isles[id - 1].well + 1) assert.fail('un trozo se sale de su color'); });
    }
    assert.equal(phases[0].owner.indexOf(0), -1, 'la base cubre todo');
  }
});

test('el cuadro terminado es fiel a la imagen con cualquier técnica', () => {
  const p = complexPhoto();
  const studio = studioOf(p);
  for (const id of Object.keys(TECHNIQUES)) for (const surface of ['lienzo', 'hoja', 'grueso']) {
    const gaps = buildStages(studio, id, surface).phases.map((f) => gapTo(f.image, p.data));
    assert.ok(gaps[4] < 4, `${id} en ${surface}: ${gaps.map((g) => g.toFixed(1))}`);
    for (let n = 2; n < 5; n++) assert.ok(gaps[n] < gaps[n - 1], `${id}: cada capa acerca a la foto (${gaps.map((g) => g.toFixed(1))})`);
  }
});

test('comparar: complementario y negro', () => {
  const sides = [{ base: by.rojo, add: by.verde }, { base: by.rojo, add: by.negro }];
  const light = (hex) => hexToLch(hex).light;
  const [a, b] = compare(sides, 5, false);
  assert.ok(light(b.hex) < light(a.hex) && light(a.hex) < light(by.rojo));
  const [c, d] = compare(sides, 5, true);
  assert.equal(c.hex, a.hex);
  assert.ok(Math.abs(light(c.hex) - light(d.hex)) < 0.02 && d.parts < 5 && !d.missed);
  // El negro no puede aclarar.
  assert.equal(matchLight(by.violeta, by.negro, 0.9).parts, 0);
  assert.equal(blend(by.rojo, by.verde, 0), by.rojo);
  const named = [{ ...sides[0], ...a, name: 'verde', baseName: 'rojo' }, { ...sides[1], ...b, name: 'negro', baseName: 'rojo' }];
  assert.equal(verdict(wheel, 'oscurecer', named, 5, false)[0], '**Con negro** queda más oscuro.');
});

test('lienzo: en fresco se mezcla, y más si se aprieta o se insiste', () => {
  const box = new WetCanvas();
  box.setColors(by.rojo, by.verde, content.white);
  const pass = (pressure, times, clean = false) => {
    for (let k = 0; k < times; k++) { box.begin(1, pressure, clean); box.stroke(180, 180, 300, 180); }
    return box.look(240, 180);
  };
  const shares = [0, 1, 2].map((p) => { box.clear(); return pass(p, 1).share; });
  assert.ok(shares[0] > 0.05 && shares[0] < shares[1] && shares[1] < shares[2] && shares[2] < 0.95, shares.join());
  box.clear();
  const [one, many] = [pass(1, 1).share, pass(1, 3).share];
  assert.ok(many > one + 0.1, `${one} ${many}`);
  // Un pincel limpio reparte la pintura: no añade.
  const spread = () => { let [lo, hi] = [1, 0]; for (let y = 150; y <= 210; y++) { const s = box.share[y * W + 240]; lo = Math.min(lo, s); hi = Math.max(hi, s); } return hi - lo; };
  box.clear();
  pass(2, 1);
  const total = () => box.share.reduce((sum, v, i) => sum + v * box.film[i], 0);
  const had = total();
  const before = spread();
  for (let k = 0; k < 2; k++) { box.begin(1, 1, true); box.stroke(240, 120, 240, 240); box.stroke(240, 240, 240, 120); }
  assert.ok(spread() < before * 0.75, `${before} ${spread()}`);
  assert.ok(Math.abs(total() - had) / had < 0.3, `${had} ${total()}`);
  box.clear();
  box.begin(1, 1, true); box.stroke(180, 180, 300, 180);
  assert.equal(box.look(240, 180).share, 0);
  assert.ok(spread() === 0);
});

test('lienzo: en seco cada pasada suma una capa y lo de abajo no se mueve', () => {
  const box = new WetCanvas();
  box.wet = false;
  box.setColors(by.rojo, by.verde, content.white);
  const coats = [1, 2, 3].map(() => { box.begin(1, 1); box.stroke(180, 180, 300, 180); return box.look(240, 180).coat; });
  assert.ok(coats[0] > 0.05 && coats[1] > coats[0] * 1.6 && coats[2] > coats[1]);
  assert.ok(box.share.every((v) => v === 0));
  assert.equal(box.coat[(H - 1) * W], 0);
});
