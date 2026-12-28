/** Paisaje de prueba, calculado: cielo azul, prado verde, casa naranja y sombra oscura. 160 x 120. */
export function samplePhoto() {
  const width = 160;
  const height = 120;
  const data = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) {
    let c = y < 62 ? [110 + y, 165 + (y >> 1), 215] : [70 + ((x * 7 + y * 3) % 20), 125, 60];
    if (x > 100 && x < 135 && y > 45 && y < 85) c = [226, 112, 40];
    if (x > 30 && x < 52 && y > 85 && y < 112) c = [32, 46, 38];
    data.set([...c, 255], (y * width + x) * 4);
  }
  return { width, height, data };
}
