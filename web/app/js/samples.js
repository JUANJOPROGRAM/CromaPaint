import { el } from './ui.js';

// Tres escenas propias, dibujadas aquí: sirven sin conexión y sin fotos ajenas.
const W = 640;
const H = 480;

function scene(paint, size = W) {
  const canvas = el('canvas', { width: size, height: (size * H) / W });
  const g = canvas.getContext('2d');
  g.scale(size / W, size / W);
  const shape = (color, points) => { g.fillStyle = color; g.beginPath(); points.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y))); g.fill(); };
  const ball = (color, x, y, rx, ry = rx, turn = 0) => { g.fillStyle = color; g.beginPath(); g.ellipse(x, y, rx, ry, turn, 0, 7); g.fill(); };
  const path = (color, d) => { g.fillStyle = color; g.fill(new Path2D(d)); };
  const fade = (top, bottom, y0, y1) => { const f = g.createLinearGradient(0, y0, 0, y1); f.addColorStop(0, top); f.addColorStop(1, bottom); return f; };
  paint({ g, shape, ball, path, fade });
  return canvas;
}

const landscape = (size) => scene(({ g, shape, ball, path, fade }) => {
  g.fillStyle = fade('#4a86c9', '#c3dcec', 0, 300);
  g.fillRect(0, 0, W, H);
  ball('#f8e8ae', 118, 92, 36);
  path('#eef4f6', 'M330 96c8-24 44-28 56-8 20-10 44 2 44 22H308c-4-10 8-18 22-14z');
  path('#7480b0', 'M0 290 110 170l92 82L336 138l140 128 84-54 80 62v90H0z');
  path('#5d689a', 'M336 138l140 128-60 6-40-46-22 14zM110 170l92 82-46 8-24-40z');
  path('#6a9c4e', 'M0 290c80-34 190-30 290-6s240-8 350-18v214H0z');
  path('#3f6f3c', 'M0 402c110-50 220-46 330-8s210-6 310-18v104H0z');
  path('#dcb96e', 'M250 480c30-60 90-96 124-134h28c-16 46-10 90-6 134z');
  shape('#e27a30', [[346, 272], [482, 272], [482, 366], [346, 366]]);
  shape('#c4611f', [[440, 272], [482, 272], [482, 366], [440, 366]]);
  shape('#a03b2a', [[328, 280], [412, 212], [500, 280]]);
  shape('#3d2b27', [[398, 314], [428, 314], [428, 366], [398, 366]]);
  shape('#f5dda0', [[360, 294], [384, 294], [384, 318], [360, 318]]);
  shape('#4d3728', [[126, 300], [150, 300], [154, 400], [122, 400]]);
  ball('#2d5738', 138, 268, 56);
  ball('#3c6f48', 104, 298, 38);
  ball('#244a30', 178, 300, 40);
}, size);

const fruit = (size) => scene(({ g, ball, path, fade }) => {
  g.fillStyle = fade('#3f7c86', '#2c5f6b', 0, 320);
  g.fillRect(0, 0, W, H);
  path('#d9c3a0', 'M0 308h640v172H0z');
  path('#b99b74', 'M0 410c200-26 420-20 640-6v76H0z');
  path('#2b4c9b', 'M168 130h84l-8 48c44 30 58 74 50 122-6 36-28 56-84 56s-78-20-84-56c-8-48 6-92 50-122z');
  path('#1d3674', 'M232 178c44 30 58 74 50 122-6 36-28 56-70 56 34-34 48-120 8-178z');
  path('#7f9fdc', 'M150 214c-12 22-16 52-10 82l14 2c-4-30 0-58 10-80z');
  ball('#8c6c4c', 420, 398, 150, 20);
  ball('#e8792a', 372, 330, 68);
  path('#b9521a', 'M428 292c16 42-2 88-44 106 38 2 60-28 58-62-1-16-6-32-14-44z');
  ball('#f6b26a', 350, 302, 16, 11, -0.6);
  ball('#c22f34', 490, 342, 58, 54);
  path('#861e2b', 'M536 312c14 38-6 72-42 82 34 4 54-20 54-48 0-12-4-24-12-34z');
  ball('#e98a86', 470, 320, 13, 9, -0.6);
  path('#4b3726', 'M488 292c0-18 6-28 16-36l6 5c-8 8-12 18-12 31z');
  path('#5f9a45', 'M504 268c12-20 34-24 52-16-8 18-32 26-52 16z');
  ball('#f2d23a', 296, 388, 54, 36, -0.15);
  path('#c9a21f', 'M262 414c28 14 66 8 84-20 2 26-20 36-48 34-16-1-28-6-36-14z');
}, size);

const sunset = (size) => scene(({ g, ball, path, fade }) => {
  g.fillStyle = fade('#5d4a93', '#f3a05a', 0, 270);
  g.fillRect(0, 0, W, H);
  path('#c4628a', 'M0 118c90-26 190-10 270 2s220 0 370-22v34c-140 26-270 34-380 18S90 146 0 156z');
  ball('#fbe08a', 402, 232, 50);
  g.fillStyle = fade('#3f5f9c', '#1f3566', 262, 480);
  g.fillRect(0, 262, W, 218);
  path('#f5b25e', 'M362 270h84l-18 16h34l-40 18h30l-44 20h22l-34 22-12-24h-22l22-18h-36l30-16z');
  path('#3b2f5c', 'M0 262c40-46 96-62 150-40 34 14 60 26 96 40z');
  path('#6a4a2f', 'M178 356h178c-10 32-28 46-54 46h-72c-26 0-42-16-52-46z');
  path('#f3efe4', 'M262 150v190h-84c50-52 78-112 84-190z');
  path('#d8573a', 'M274 178c38 44 62 98 66 162h-66z');
  path('#16284f', 'M0 420c120-22 230 14 340 2s200-26 300-10v68H0z');
}, size);

export const SAMPLES = [
  { id: 'casa', name: 'Casa en el valle', draw: landscape },
  { id: 'fruta', name: 'Bodegón', draw: fruit },
  { id: 'mar', name: 'Barco al atardecer', draw: sunset },
];

/** Bola con luz y sombra, para enseñar el gesto de cada capa. */
export function drawBall() {
  const canvas = el('canvas', { width: 300, height: 200 });
  const g = canvas.getContext('2d');
  g.fillStyle = '#cfdbe2';
  g.fillRect(0, 0, 300, 200);
  g.fillStyle = '#d9b98c';
  g.fillRect(0, 128, 300, 72);
  g.fillStyle = '#a5835c';
  g.beginPath(); g.ellipse(176, 166, 78, 13, 0, 0, 7); g.fill();
  const light = g.createRadialGradient(126, 72, 6, 146, 100, 76);
  for (const [at, color] of [[0, '#ffd2b0'], [0.25, '#ee7a45'], [0.62, '#d2512a'], [1, '#6e2418']]) light.addColorStop(at, color);
  g.fillStyle = light;
  g.beginPath(); g.arc(146, 104, 66, 0, 7); g.fill();
  g.strokeStyle = '#33160f';
  g.lineWidth = 2;
  g.stroke();
  return canvas;
}
