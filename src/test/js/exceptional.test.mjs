import test from 'node:test';
import assert from 'node:assert/strict';
import {
    state,
    isExceptional,
    visibleTransactions,
    visibleReccuringCosts,
    EXCEPTIONAL_VIEWS
} from '../../main/resources/static/js/state.js';

const transactions = [
    { id: 1, categoryId: 100, amount: -20 },
    { id: 2, categoryId: 8888, amount: 50 },
    { id: 3, categoryId: '8888', amount: -50 },
    { id: 4, categoryId: 0, amount: 5 }
];
const costs = [
    { id: 1, categoryId: 100 },
    { id: 2, categoryId: 8888 }
];

function reset() {
    state.transactions = transactions;
    state.reccuringCosts = costs;
    state.exceptionalIncluded = { home: false, spending: false, reccuring: false };
}

test('the stats pages are exactly the ones with an exceptional toggle', () => {
    assert.deepEqual(Array.from(EXCEPTIONAL_VIEWS), ['home', 'spending', 'reccuring']);
});

test('isExceptional accepts numeric and string category ids', () => {
    assert.equal(isExceptional(transactions[0]), false);
    assert.equal(isExceptional(transactions[1]), true);
    assert.equal(isExceptional(transactions[2]), true);
    assert.equal(isExceptional(null), false);
});

test('exceptional transactions are hidden by default, per page', () => {
    reset();
    assert.deepEqual(visibleTransactions('home').map(t => t.id), [1, 4]);
    assert.deepEqual(visibleTransactions('spending').map(t => t.id), [1, 4]);
    assert.deepEqual(visibleTransactions('reccuring').map(t => t.id), [1, 4]);

    state.exceptionalIncluded.home = true;
    assert.deepEqual(visibleTransactions('home').map(t => t.id), [1, 2, 3, 4]);
    assert.deepEqual(visibleTransactions('spending').map(t => t.id), [1, 4]);
});

test('an unspecified view keeps the whole ledger', () => {
    reset();
    assert.equal(visibleTransactions(undefined), state.transactions);
    assert.equal(visibleReccuringCosts(undefined), state.reccuringCosts);
});

test('exceptional recurring costs are filtered on stats pages only', () => {
    reset();
    assert.deepEqual(visibleReccuringCosts('reccuring').map(c => c.id), [1]);
    state.exceptionalIncluded.reccuring = true;
    assert.deepEqual(visibleReccuringCosts('reccuring').map(c => c.id), [1, 2]);
    assert.deepEqual(visibleReccuringCosts('spending').map(c => c.id), [1]);
});
