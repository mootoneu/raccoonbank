import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../main/resources/static/js');
const modules = fs.readdirSync(root).filter(name => name.endsWith('.js'));

function exportsOf(source) {
    const names = new Set();
    for (const m of source.matchAll(/export\s+(?:async\s+)?(?:function|const|let|class)\s+(\w+)/g)) {
        names.add(m[1]);
    }
    for (const m of source.matchAll(/export\s*\{([^}]+)\}/g)) {
        for (const name of m[1].split(',')) names.add(name.trim());
    }
    return names;
}

test('every named import resolves to an export in the target module', () => {
    const problems = [];
    for (const name of modules) {
        const source = fs.readFileSync(path.join(root, name), 'utf8');
        for (const match of source.matchAll(/import\s*\{([^}]+)\}\s*from\s*'([^']+)'/g)) {
            const target = path.join(root, match[2]);
            if (!fs.existsSync(target)) {
                problems.push(`${name} imports missing module ${match[2]}`);
                continue;
            }
            const available = exportsOf(fs.readFileSync(target, 'utf8'));
            for (const imported of match[1].split(',').map(x => x.trim()).filter(Boolean)) {
                if (!available.has(imported)) {
                    problems.push(`${name} imports ${imported} which ${match[2]} does not export`);
                }
            }
        }
    }
    assert.deepEqual(problems, []);
});
