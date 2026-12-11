import { copyFile, readFile, writeFile, readdir } from 'node:fs/promises';
import { resolve, join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const mobileRoot = resolve(here, '..');
const repoRoot = resolve(mobileRoot, '..');
const androidRoot = resolve(mobileRoot, 'android');
const resRoot = resolve(androidRoot, 'app/src/main/res');
const logo = resolve(repoRoot, 'logo.png');

const dirs = await readdir(resRoot, { withFileTypes: true });
for (const dir of dirs) {
  if (!dir.isDirectory() || !/^mipmap-/.test(dir.name)) continue;
  const targetDir = join(resRoot, dir.name);
  for (const name of ['ic_launcher.png', 'ic_launcher_round.png', 'ic_launcher_foreground.png']) {
    try { await copyFile(logo, join(targetDir, name)); } catch (_) {}
  }
}
const manifestPath = resolve(androidRoot, 'app/src/main/AndroidManifest.xml');
let manifest = await readFile(manifestPath, 'utf8');
if (!manifest.includes('android.permission.RECORD_AUDIO')) {
  manifest = manifest.replace('<application', '    <uses-permission android:name="android.permission.RECORD_AUDIO" />\n\n    <application');
  await writeFile(manifestPath, manifest, 'utf8');
}
console.log('Aqari AI launcher icons and microphone permission configured.');
