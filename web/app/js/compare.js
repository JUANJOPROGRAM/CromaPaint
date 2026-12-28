/** Comparar dos mezclas. Sin DOM: se prueba con Node y se porta a Kotlin. */
import { difference, hexToLab, hexToLch, mix } from './color.js';

/** Partes de cada color de partida. Lo que se añade va de 0 a 10. */
export const BASE_PARTS = 10;
export const STEPS = [0, 1, 2, 3, 5, 7, 10];
const MOST = 40;

export const blend = (base, add, parts) => mix([{ hex: base, parts: BASE_PARTS }, { hex: add, parts }]);
const light = (hex) => hexToLab(hex)[0];

/** Partes de `add`, de décima en décima, que dejan `base` lo más cerca posible de esa claridad. */
export function matchLight(base, add, goal) {
  let best = { parts: 0, off: Infinity };
  for (let n = 0; n <= MOST * 10; n++) {
    const off = Math.abs(light(blend(base, add, n / 10)) - goal);
    if (off < best.off - 1e-9) best = { parts: n / 10, off };
  }
  return best;
}

/** sides: dos { base, add }. Con sameLight, la segunda se ajusta hasta igualar la claridad de la primera. */
export function compare([a, b], parts, sameLight) {
  const first = blend(a.base, a.add, parts);
  const matched = sameLight ? matchLight(b.base, b.add, light(first)) : { parts, off: 0 };
  return [{ hex: first, parts }, { hex: blend(b.base, b.add, matched.parts), parts: matched.parts, missed: matched.off > 0.03 }];
}

/** Qué le pasa al color: se aclara (1), se oscurece (-1) o queda igual (0). */
export function shift(base, hex) {
  const d = light(hex) - light(base);
  return d > 0.02 ? 1 : d < -0.02 ? -1 : 0;
}

/**
 * Frases de «Qué cambia». sides: dos { base, add, name, baseName, hex, missed }, con name en minúsculas.
 * goal: oscurecer, aclarar, apagar o libre.
 */
export function verdict(wheel, goal, sides, parts, sameLight) {
  if (!parts) return ['Todavía no has añadido nada. **Mueve el control** para empezar.'];
  const own = (s) => (goal === 'libre' ? `${s.baseName} con ${s.name}` : `con ${s.name}`);
  const say = (s) => { const t = own(s); return `**${t[0].toUpperCase()}${t.slice(1)}**`; };
  const [a, b] = sides;
  const lines = [];
  if (sameLight && b.missed) lines.push(`${say(b)} no llega a la misma claridad: esto es lo más cerca que queda.`);
  if (difference(a.hex, b.hex) < 3) lines.push('**Casi no se distinguen**: aquí da igual cuál uses.');
  else {
    const [p, q] = sides.map((s) => hexToLch(s.hex));
    if (Math.abs(p.light - q.light) > 0.03) {
      const [dark, pale] = p.light < q.light ? [a, b] : [b, a];
      lines.push(goal === 'aclarar' ? `${say(pale)} queda más claro.` : `${say(dark)} queda más oscuro.`);
    } else lines.push('Los dos quedan **igual de claros**: la diferencia está en el tono.');
    if (Math.abs(p.chroma - q.chroma) > 0.012) {
      const [vivid, dull] = p.chroma > q.chroma ? [a, b] : [b, a];
      lines.push(`${say(vivid)} conserva más color; ${own(dull)} queda más gris.`);
    } else lines.push('Los dos quedan **igual de vivos**.');
  }
  for (const s of sides) {
    const turn = shift(s.base, s.hex);
    if (goal === 'oscurecer' && turn >= 0) lines.push(`${say(s)} **no se oscurece**${turn ? ': se aclara' : ''}, porque ${s.name} no es más oscuro.`);
    if (goal === 'aclarar' && turn <= 0) lines.push(`${say(s)} **no se aclara**, porque ${s.name} no es bastante claro.`);
    const from = wheel.nearest(s.base);
    const to = wheel.nearest(s.hex);
    if (hexToLch(s.hex).chroma > 0.03 && wheel.gap(wheel.position(s.base), wheel.position(s.hex)) >= 1 && from.id !== to.id) lines.push(`${say(s)}: el tono se va hacia el **${to.name.toLowerCase()}**.`);
  }
  return lines;
}
