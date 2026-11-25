/* ==========================================================================
   RaccoonBank - shared table cells

   The date/title/type/amount cells that look the same in the dashboard, the
   transactions table and the spending detail panel.
   ========================================================================== */

import { esc, formatDate, money, toNumber } from './utils.js';

export function dateCell(date) {
    return '<td class="date-cell">' + esc(formatDate(date)) + '</td>';
}

export function titleCell(transaction, sub) {
    return '<td><div class="tx-title" title="' + esc(transaction.title) + '">'
        + esc(transaction.title) + '</div>' + (sub || '') + '</td>';
}

export function typeCell(paymentType) {
    return '<td class="col-type"><span class="type-tag">'
        + esc(paymentType || '—') + '</span></td>';
}

export function amountCell(amount) {
    const value = toNumber(amount);
    return '<td class="align-right"><span class="amount '
        + (value < 0 ? 'negative' : 'positive') + '">' + esc(money.format(value)) + '</span></td>';
}
