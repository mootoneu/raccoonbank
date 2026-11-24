import test from 'node:test';
import assert from 'node:assert/strict';

import { evaluateArithmeticExpression } from '../../main/resources/static/js/expression.js';

test('evaluates the four operators with precedence', () => {
    assert.equal(evaluateArithmeticExpression('1 + 2 * 3'), 7);
    assert.equal(evaluateArithmeticExpression('(1 + 2) * 3'), 9);
    assert.equal(evaluateArithmeticExpression('10 / 4 - 0.5'), 2);
});

test('handles unary signs and whitespace', () => {
    assert.equal(evaluateArithmeticExpression('  -3 + +4 '), 1);
    assert.equal(evaluateArithmeticExpression('.5 * 4'), 2);
});

test('rejects malformed or unsafe input', () => {
    assert.throws(() => evaluateArithmeticExpression(''), /Enter an expression/);
    assert.throws(() => evaluateArithmeticExpression('1 / 0'), /Division by zero/);
    assert.throws(() => evaluateArithmeticExpression('(1 + 2'), /Missing closing parenthesis/);
    assert.throws(() => evaluateArithmeticExpression('alert(1)'), /Expected a number/);
    assert.throws(() => evaluateArithmeticExpression('1 2'), /Invalid character/);
});
