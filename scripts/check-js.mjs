import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';

const root = path.resolve(import.meta.dirname, '..');
const source = path.join(root, 'src/main/resources/static/js');
const files = fs.readdirSync(source).filter(name => name.endsWith('.js'));
const temporary = fs.mkdtempSync(path.join(os.tmpdir(), 'raccoonbank-js-check-'));
let failed = 0;

try {
    for (const name of files) {
        const target = path.join(temporary, name.replace(/\.js$/, '.mjs'));
        fs.copyFileSync(path.join(source, name), target);
        try {
            execFileSync(process.execPath, ['--check', target], { stdio: 'pipe' });
        } catch (error) {
            failed++;
            console.error(`${name}: ${error.stderr?.toString().trim() || error.message}`);
        }
    }
} finally {
    fs.rmSync(temporary, { recursive: true, force: true });
}

if (failed) {
    console.error(`${failed} frontend module(s) failed the syntax check.`);
    process.exitCode = 1;
} else {
    console.log(`${files.length} frontend modules passed the syntax check.`);
}
