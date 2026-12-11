import { mkdir, readFile, writeFile, copyFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const mobileRoot = resolve(here, '..');
const repoRoot = resolve(mobileRoot, '..');
const webDir = resolve(mobileRoot, 'www');
const assetsDir = resolve(mobileRoot, 'assets');

await mkdir(webDir, { recursive: true });
await mkdir(assetsDir, { recursive: true });

let html = await readFile(resolve(repoRoot, 'index.html'), 'utf8');
if (!html.includes('native-bridge.js')) {
  const script = '\n<script src="./native-bridge.js"></script>\n';
  if (!html.includes('</body>')) throw new Error('Website index.html has no closing body tag');
  html = html.replace('</body>', script + '</body>');
}
await writeFile(resolve(webDir, 'index.html'), html, 'utf8');

// Keep the mobile app icon sourced from the repository's existing logo.
for (const name of ['logo.png']) {
  try {
    await copyFile(resolve(repoRoot, name), resolve(assetsDir, 'icon.png'));
  } catch {
    // Icon generation is optional for local web builds; the Android build still works.
  }
}
console.log('Aqari AI website copied unchanged into the mobile web bundle.');
