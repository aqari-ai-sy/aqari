import { copyFile, readFile, writeFile, readdir, rm } from 'node:fs/promises';
import { resolve, join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const mobileRoot = resolve(here, '..');
const repoRoot = resolve(mobileRoot, '..');
const androidRoot = resolve(mobileRoot, 'android');
const resRoot = resolve(androidRoot, 'app/src/main/res');
const logo = resolve(repoRoot, 'logo.jpg');

// The repository's old logo.png is actually JPEG data. Use the correctly typed
// JPEG source, replacing generated PNG launcher bitmaps without colliding with
// Android 8+ adaptive-icon XML resources in mipmap-anydpi-v26.
const dirs = await readdir(resRoot, { withFileTypes: true });
for (const dir of dirs) {
  if (!dir.isDirectory() || !/^mipmap-/.test(dir.name) || dir.name === 'mipmap-anydpi-v26') continue;
  const targetDir = join(resRoot, dir.name);
  for (const name of ['ic_launcher', 'ic_launcher_round', 'ic_launcher_foreground']) {
    await rm(join(targetDir, name + '.png'), { force: true });
    await rm(join(targetDir, name + '.webp'), { force: true });
    await copyFile(logo, join(targetDir, name + '.jpg'));
  }
}

const manifestPath = resolve(androidRoot, 'app/src/main/AndroidManifest.xml');
let manifest = await readFile(manifestPath, 'utf8');
if (!manifest.includes('android.permission.RECORD_AUDIO')) {
  manifest = manifest.replace('<application', '    <uses-permission android:name="android.permission.RECORD_AUDIO" />\n\n    <application');
  await writeFile(manifestPath, manifest, 'utf8');
}
console.log('Aqari AI JPEG launcher icons and microphone permission configured.');
