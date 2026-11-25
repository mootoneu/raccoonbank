import test from 'node:test';
import assert from 'node:assert/strict';
import { balanceAmounts, plural } from '../../main/resources/static/js/utils.js';

test('plural handles zero, one and many', () => {
    assert.equal(plural(0, 'transaction'), '0 transactions');
    assert.equal(plural(1, 'transaction'), '1 transaction');
    assert.equal(plural(3, 'transaction'), '3 transactions');
    assert.equal(plural(2, 'category', 'categories'), '2 categories');
});

test('balanceAmounts keeps the edited part consistent with the total', () => {
    assert.equal(balanceAmounts(['-5.00', '-7.50'], -12.50, 1), -7.5);
    assert.equal(balanceAmounts(['-5.00', '-7.50'], -12.50, 0), -5);
    assert.equal(balanceAmounts(['', '2.50'], 10, 0), 7.5);
    assert.equal(balanceAmounts(['1.005', '2'], 3.005, 1), 2);
});
