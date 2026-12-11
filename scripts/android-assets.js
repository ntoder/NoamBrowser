// Copies shared code from the desktop app into the Android app before it's built:
//   assets/youtube.js — the same YouTube ad shield the desktop uses (src/frame-preload.js → youtubeShield)
'use strict';
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '..', 'src', 'frame-preload.js'), 'utf8');
const start = src.indexOf('function youtubeShield() {');
const end = src.indexOf('\n}\n', start);
if (start < 0 || end < 0) throw new Error('youtubeShield not found');
const fn = src.slice(start, end + 2);
const out = path.join(__dirname, '..', 'android', 'app', 'src', 'main', 'assets', 'youtube.js');
fs.writeFileSync(out, '(' + fn + ')();\n');
console.log('youtube.js', fs.statSync(out).size, 'bytes');

// assets/zmanim.js — the same zmanim and Hebrew-date code the desktop new-tab page uses
const zOut = path.join(__dirname, '..', 'android', 'app', 'src', 'main', 'assets', 'zmanim.js');
fs.copyFileSync(path.join(__dirname, '..', 'src', 'assets', 'zmanim.js'), zOut);
console.log('zmanim.js', fs.statSync(zOut).size, 'bytes');
