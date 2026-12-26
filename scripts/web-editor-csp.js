// Updates the script and style hashes of the web editor's Content-Security-Policy: node scripts/web-editor-csp.js
'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const file = path.join(__dirname, '..', 'docs', 'web-editor', 'index.html');
const page = fs.readFileSync(file, 'utf8').replace(/\r\n/g, '\n');
const hash = tag => {
  const body = page.slice(page.indexOf(`<${tag}>`) + tag.length + 2, page.indexOf(`</${tag}>`));
  return `'sha256-${crypto.createHash('sha256').update(body, 'utf8').digest('base64')}'`;
};
fs.writeFileSync(file, page.replace(/script-src 'sha256-[^']*'/, `script-src ${hash('script')}`)
  .replace(/style-src 'sha256-[^']*'/, `style-src ${hash('style')}`));
