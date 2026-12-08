import {Theme, Color, BackgroundColor} from '@adobe/leonardo-contrast-colors';
// GOV.UK-like neutral: greys from #0b0c0c..#f3f2f1; semantic green/red only for money; GOV.UK focus yellow.
const neutral = new BackgroundColor({ name: 'neutral', colorKeys: ['#0b0c0c', '#505a5f', '#b1b4b6', '#f3f2f1'], colorSpace: 'CAM02', smooth: true,
  ratios: { surfaceAlt: 1.06, surfacePressed: 1.15, divider: 1.35, border: 3.1, textMuted: 7, text: 17, ink: 19 } });
const green = new Color({ name: 'green', colorKeys: ['#00703c', '#cce2d8'], colorSpace: 'CAM02',
  ratios: { greenTint: 1.12, green: 5.6 } });
const red = new Color({ name: 'red', colorKeys: ['#d4351c', '#f6d7d2'], colorSpace: 'CAM02',
  ratios: { redTint: 1.12, red: 5.6 } });
const yellow = new Color({ name: 'yellow', colorKeys: ['#ffdd00'], colorSpace: 'CAM02', ratios: { focus: 1.4 } });
const out = {};
for (const [mode, lightness] of [['light', 100], ['dark', 5]]) {
  const t = new Theme({ colors: [neutral, green, red, yellow], backgroundColor: neutral, lightness, output: 'HEX' });
  out[mode] = t.contrastColorPairs;
}
console.log(JSON.stringify(out, null, 1));
