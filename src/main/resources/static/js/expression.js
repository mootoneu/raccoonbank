/* ==========================================================================
   RaccoonBank - arithmetic expression parser

   Evaluates a small expression grammar (+, -, *, /, parentheses) without eval,
   so only numbers and the supported operators can ever be evaluated.
   ========================================================================== */

/**
 * @param {*} input expression text
 * @returns {number} the evaluated, finite result rounded to 12 significant digits
 * @throws {Error} on empty, malformed or non-finite input
 */
export function evaluateArithmeticExpression(input) {
    const text = String(input == null ? '' : input).trim();
    if (!text) {
        throw new Error('Enter an expression.');
    }
    let pos = 0;

    function skipWhitespace() {
        while (pos < text.length && /\s/.test(text[pos])) {
            pos++;
        }
    }

    function parseNumber() {
        skipWhitespace();
        const match = text.slice(pos).match(/^(?:\d+(?:\.\d*)?|\.\d+)/);
        if (!match) {
            throw new Error('Expected a number.');
        }
        pos += match[0].length;
        return Number(match[0]);
    }

    function parsePrimary() {
        skipWhitespace();
        const char = text[pos];
        if (char === '+') {
            pos++;
            return parsePrimary();
        }
        if (char === '-') {
            pos++;
            return -parsePrimary();
        }
        if (char === '(') {
            pos++;
            const value = parseSum();
            skipWhitespace();
            if (text[pos] !== ')') {
                throw new Error('Missing closing parenthesis.');
            }
            pos++;
            return value;
        }
        return parseNumber();
    }

    function parseProduct() {
        let value = parsePrimary();
        for (;;) {
            skipWhitespace();
            const op = text[pos];
            if (op !== '*' && op !== '/') {
                break;
            }
            pos++;
            const right = parsePrimary();
            if (op === '*') {
                value *= right;
            } else {
                if (right === 0) {
                    throw new Error('Division by zero.');
                }
                value /= right;
            }
        }
        return value;
    }

    function parseSum() {
        let value = parseProduct();
        for (;;) {
            skipWhitespace();
            const op = text[pos];
            if (op !== '+' && op !== '-') {
                break;
            }
            pos++;
            const right = parseProduct();
            value = op === '+' ? value + right : value - right;
        }
        return value;
    }

    const result = parseSum();
    skipWhitespace();
    if (pos !== text.length) {
        throw new Error('Invalid character in expression.');
    }
    if (!Number.isFinite(result)) {
        throw new Error('Result is not a finite number.');
    }
    return Number(result.toPrecision(12));
}
