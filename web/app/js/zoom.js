import { reducedMotion } from './liquid-glass.js';

const MAX = 5;
const clamp = (v, a, b) => Math.min(Math.max(v, a), b);

/**
 * Acerca y mueve el cuadro dentro de su ventana. Solo cambia transform: no se redibuja nada.
 * La posición de la mano sale de getBoundingClientRect, así que pintar funciona igual con zoom.
 */
export function createZoom(view, sheet, onChange = () => {}) {
  let z = 1;
  let x = 0;
  let y = 0;
  let timer = 0;
  function put(nz, nx, ny, glide = false) {
    const w = sheet.offsetWidth;
    const h = sheet.offsetHeight;
    if (!w || !h) return;
    // El cuadro puede no estar en el centro de su ventana: cuenta desde donde lo pone la página.
    const roomX = view.clientWidth;
    const roomY = view.clientHeight;
    const left = sheet.offsetLeft;
    const top = sheet.offsetTop;
    z = clamp(nz, 1, MAX);
    if (z < 1.02) z = 1;
    // Sin huecos: el cuadro llena la ventana, o se centra si aún es más estrecho que ella.
    const settle = (free, size, room, start) => {
      const near = -start;
      const far = room - size * z - start;
      return size * z <= room ? clamp((size - size * z) / 2, near, far) : clamp(free, far, near);
    };
    x = z === 1 ? 0 : settle(nx, w, roomX, left);
    y = z === 1 ? 0 : settle(ny, h, roomY, top);
    clearTimeout(timer);
    sheet.classList.toggle('gliding', glide && !reducedMotion());
    if (glide) timer = setTimeout(() => sheet.classList.remove('gliding'), 460);
    sheet.style.transform = z === 1 ? '' : `translate(${x}px, ${y}px) scale(${z})`;
    sheet.style.setProperty('--iz', 1 / z);
    view.classList.toggle('zoomed', z > 1);
    onChange(z);
  }
  const local = (clientX, clientY) => {
    const box = view.getBoundingClientRect();
    return [clientX - box.left - sheet.offsetLeft, clientY - box.top - sheet.offsetTop];
  };
  const self = {
    get z() { return z; },
    /** Acerca dejando quieto el punto que hay bajo el dedo o el ratón. */
    at(clientX, clientY, next, glide) {
      const [px, py] = local(clientX, clientY);
      const f = clamp(next, 1, MAX) / z;
      put(z * f, px - (px - x) * f, py - (py - y) * f, glide);
    },
    step(factor) {
      const box = view.getBoundingClientRect();
      self.at(box.left + box.width / 2, box.top + box.height / 2, z * factor, true);
    },
    pan(dx, dy, glide) { put(z, x + dx, y + dy, glide); },
    reset(glide = true) { put(1, 0, 0, glide); },
    /** Encuadra una caja dada en partes del cuadro, de 0 a 1. */
    fit({ left, top, right, bottom }) {
      const w = sheet.offsetWidth;
      const h = sheet.offsetHeight;
      const midX = view.clientWidth / 2 - sheet.offsetLeft;
      const midY = view.clientHeight / 2 - sheet.offsetTop;
      const nz = clamp(Math.min((view.clientWidth * 0.62) / Math.max((right - left) * w, 1), (view.clientHeight * 0.62) / Math.max((bottom - top) * h, 1)), 1, 4);
      put(nz, midX - ((left + right) / 2) * w * nz, midY - ((top + bottom) / 2) * h * nz, true);
    },
    /** ¿Se ve ese punto, dado de 0 a 1? */
    sees(u, v) {
      const px = u * sheet.offsetWidth * z + x + sheet.offsetLeft;
      const py = v * sheet.offsetHeight * z + y + sheet.offsetTop;
      return px > 16 && py > 16 && px < view.clientWidth - 16 && py < view.clientHeight - 16;
    },
  };
  new ResizeObserver(() => { if (z > 1) put(z, x, y); }).observe(view);
  return self;
}
