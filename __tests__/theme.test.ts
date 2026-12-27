import {DARK, LIGHT, Palette} from '../src/theme';

type RGB = [number, number, number];
function parse(c: string): {rgb: RGB; a: number} {
  if (c.startsWith('#')) {
    const n = parseInt(c.slice(1), 16);
    return {rgb: [(n >> 16) & 255, (n >> 8) & 255, n & 255], a: 1};
  }
  const m = /rgba?\(([^)]+)\)/.exec(c)!;
  const p = m[1].split(',').map(Number);
  return {rgb: [p[0], p[1], p[2]], a: p[3] ?? 1};
}
const over = (top: string, under: RGB): RGB => {
  const {rgb, a} = parse(top);
  return [0, 1, 2].map(i => Math.round(rgb[i] * a + under[i] * (1 - a))) as RGB;
};
const lum = (c: RGB) => {
  const f = (v: number) => {
    const s = v / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  };
  return 0.2126 * f(c[0]) + 0.7152 * f(c[1]) + 0.0722 * f(c[2]);
};
const ratio = (a: RGB, b: RGB) => {
  const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p);
  return (x + 0.05) / (y + 0.05);
};

describe.each([['light', LIGHT], ['dark', DARK]] as [string, Palette][])('%s palette is readable', (_n, t) => {
  const page = parse(t.bg).rgb;
  const card = over(t.card, page);
  test('main text, secondary text and the accent reach WCAG AA (4.5:1) on the page and on a card', () => {
    for (const under of [page, card]) {
      expect(ratio(parse(t.text).rgb, under)).toBeGreaterThanOrEqual(4.5);
      expect(ratio(parse(t.sub).rgb, under)).toBeGreaterThanOrEqual(4.5);
      expect(ratio(parse(t.primary).rgb, under)).toBeGreaterThanOrEqual(4.5);
    }
  });
  test('text on the filled accent button is readable', () => {
    expect(ratio(parse(t.onPrimary).rgb, parse(t.primary).rgb)).toBeGreaterThanOrEqual(4.5);
  });
  test('rows that slide over swipe actions are opaque', () => {
    expect(parse(t.solid).a).toBe(1);
  });
});
