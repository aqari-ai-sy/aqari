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

// Keep the official logo available to the web UI and Android app.
const logoPath = resolve(repoRoot, 'logo.jpg');
await copyFile(logoPath, resolve(webDir, 'logo.jpg'));
await copyFile(logoPath, resolve(assetsDir, 'icon.jpg'));
console.log('Aqari AI website and correctly typed JPEG logo copied into the mobile bundle.');
