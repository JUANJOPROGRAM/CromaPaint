import { reducedMotion } from './liquid-glass.js';

const ROWS = 5;
const BRISTLES = 34;
const ease = (t) => (t < 0.5 ? 2 * t * t : 1 - (2 - 2 * t) ** 2 / 2);

/**
 * La foto se pinta a brochazos sobre un lienzo en blanco: cinco pasadas anchas, de lado a lado.
 * Cada cerda es una línea que usa la foto como color, así que solo se dibuja lo que avanza la brocha.
 */
export function reveal(frame, image, { ms = 1500, onBrush = () => {} } = {}) {
  if (reducedMotion()) return Promise.resolve();
  const scale = Math.min(1, 1000 / Math.max(image.width, image.height));
  const w = Math.round(image.width * scale);
  const h = Math.round(image.height * scale);
  const sheet = Object.assign(document.createElement('canvas'), { width: w, height: h, className: 'reveal' });
  sheet.setAttribute('aria-hidden', 'true');
  const g = sheet.getContext('2d');
  g.fillStyle = '#fbfaf5';
  g.fillRect(0, 0, w, h);
  const small = Object.assign(document.createElement('canvas'), { width: w, height: h });
  small.getContext('2d').drawImage(image, 0, 0, w, h);
  g.strokeStyle = g.createPattern(small, 'no-repeat');
  g.lineCap = 'round';
  frame.append(sheet);
  frame.animate([{ opacity: 0, transform: 'scale(0.9)' }, { opacity: 1, transform: 'none' }], { duration: 460, easing: 'cubic-bezier(0.16, 1, 0.3, 1)' });

  const wide = (h / ROWS) * 1.5; // las pasadas se pisan: al final no queda blanco
  const tilt = h * 0.05;
  const hairs = Array.from({ length: ROWS * BRISTLES }, () => ({ lag: Math.random() ** 2 * 0.16, thick: 0.7 + Math.random() * 0.9, sway: Math.random() * 6.28, at: 0 }));
  /** Punto de una cerda: `t` de 0 a 1 a lo ancho, con los extremos fuera del cuadro. */
  const point = (row, n, t) => {
    const go = row % 2 ? 1 - t : t;
    const x = (go * 1.3 - 0.15) * w;
    const y = ((row + 0.5) / ROWS) * h + (n / (BRISTLES - 1) - 0.5) * wide + (0.5 - go) * tilt * 2 + Math.sin(go * 5 + row) * h * 0.012;
    return [x, y + Math.sin(go * 9 + hairs[row * BRISTLES + n].sway) * h * 0.003];
  };
  return new Promise((resolve) => {
    let begin = 0;
    let last = 0;
    let wait = 12;
    function draw(now) {
      // El reloj empieza cuando la página ya va suelta: montar el estudio no se come el principio.
      if (!begin && ((last && now - last < 24) || !wait--)) begin = now + 160;
      last = now;
      const p = begin ? Math.min(Math.max((now - begin) / ms, 0), 1) : 0;
      for (let row = 0; row < ROWS; row++) {
        // Cada pasada empieza un poco antes de que acabe la anterior.
        const own = Math.min(Math.max((p * (ROWS * 0.8 + 0.2) - row * 0.8), 0), 1);
        if (own <= 0) continue;
        for (let n = 0; n < BRISTLES; n++) {
          const hair = hairs[row * BRISTLES + n];
          const to = own === 1 ? 1 : Math.max(ease(own) * 1.05 - hair.lag, 0);
          if (to <= hair.at) continue;
          g.lineWidth = (wide / BRISTLES) * 1.7 * hair.thick;
          g.beginPath();
          g.moveTo(...point(row, n, hair.at));
          const pieces = Math.ceil((to - hair.at) * 24);
          for (let k = 1; k <= pieces; k++) g.lineTo(...point(row, n, hair.at + ((to - hair.at) * k) / pieces));
          g.stroke();
          hair.at = to;
        }
        if (own < 1) { const [x, y] = point(row, BRISTLES >> 1, ease(own)); onBrush(x / scale, y / scale); }
      }
      if (p < 1) { requestAnimationFrame(draw); return; }
      onBrush(null);
      sheet.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 260, easing: 'ease-out', fill: 'forwards' }).onfinish = () => { sheet.remove(); resolve(); };
    }
    requestAnimationFrame(draw);
  });
}
