/* ==========================================================================
   RaccoonBank - Spending grouping and transaction detail panel

   Shared by the histogram and the detail panel: category/group keys, segment
   selection and the list of transactions behind a selected segment.
   ========================================================================== */

import { state, categoryKey, groupCategory, getCategory } from './state.js';
import { esc, formatDate, money, renderDetailEditRow, safeColor } from './utils.js';

/* ----------------------------------------------------------------------
   Spending grouping (category or category group)
   ---------------------------------------------------------------------- */

export function spendingCategoryKey(categoryId) {
    return categoryKey(categoryId, state.spendingGrouped);
}

export function spendingEntryKey(transaction) {
    return spendingCategoryKey(transaction.categoryId);
}

export function spendingDisplayCategory(key) {
    return state.spendingGrouped ? groupCategory(key) : getCategory(key);
}

export function spendingBucketLabel() {
    return state.spendingGrouped ? 'group' : 'category';
}

/* --------------------------------------------------------------------------
   Segment selection
   -------------------------------------------------------------------------- */

export function isSpendingSelected(segment) {
    const selection = state.spendingSelection;
    return Boolean(selection
        && selection.key === segment.key
        && selection.bucketKey === segment.bucket.key);
}

export function applySpendingSelection() {
    d3.selectAll('#spending-histogram .hist-segment')
        .classed('is-selected', segment => isSpendingSelected(segment));
}

export function selectSpendingSegment(key, bucketKey) {
    state.editingTransactionId = null;
    state.spendingSelection = {
        key: Number(key) || 0,
        bucketKey: String(bucketKey)
    };
    applySpendingSelection();
    renderSpendingDetail();
}

/* --------------------------------------------------------------------------
   Detail panel
   -------------------------------------------------------------------------- */

export function renderSpendingDetail() {
    const model = state.spendingData;
    const selection = state.spendingSelection;
    if (!model || !selection) {
        $('#spending-detail').prop('hidden', true);
        return;
    }

    const bucket = model.buckets.find(candidate => candidate.key === selection.bucketKey);
    const items = bucket
        ? bucket.transactions
            .filter(entry => spendingEntryKey(entry.transaction) === selection.key)
            .sort((a, b) => b.date - a.date
                || (Number(b.transaction.id) || 0) - (Number(a.transaction.id) || 0))
        : [];

    if (!items.length) {
        closeSpendingDetail();
        return;
    }

    const category = spendingDisplayCategory(selection.key);
    const total = d3.sum(items, entry => entry.amount);
    const preposition = model.range === 'month' ? 'on' : 'in';
    const summary = items.length + (items.length === 1 ? ' transaction ' : ' transactions ')
        + preposition + ' ' + bucket.fullLabel;

    $('#detail-bucket').text('· ' + bucket.fullLabel);
    $('#detail-title').text(category.name);
    $('#detail-category-dot').css('background-color', safeColor(category.color));
    $('#detail-summary').text(summary + '.');
    $('#detail-total').text(money.format(total));

    $('#detail-body').html(items.map(entry => {
        const transaction = entry.transaction;
        if (Number(transaction.id) === state.editingTransactionId) {
            return renderDetailEditRow(transaction);
        }
        const notes = [];
        if (transaction.description) {
            notes.push(transaction.description);
        }
        const billId = String(transaction.billId || '').trim();
        if (billId) {
            notes.push('Bill ' + billId);
        }
        const note = notes.length
            ? '<div class="tx-sub" title="' + esc(notes.join(' · ')) + '">'
                + esc(notes.join(' · ')) + '</div>'
            : '';
        return '<tr>'
            + '<td class="date-cell">' + esc(formatDate(transaction.bankDate)) + '</td>'
            + '<td><div class="tx-title" title="' + esc(transaction.title) + '">'
                + esc(transaction.title) + '</div>' + note + '</td>'
            + '<td class="date-cell detail-real-date">' + esc(formatDate(transaction.realDate)) + '</td>'
            + '<td class="col-type"><span class="type-tag">'
                + esc(transaction.paymentType || '—') + '</span></td>'
            + '<td class="align-right"><span class="amount negative">'
                + esc(money.format(-entry.amount)) + '</span></td>'
            + '<td class="col-action"><button type="button" class="icon-btn detail-edit-btn"'
                + ' data-id="' + Number(transaction.id) + '"'
                + ' aria-label="Edit transaction ' + esc(transaction.title) + '" title="Edit transaction">'
                + '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20h4L19 9l-4-4L4 16v4zM14 6l4 4"'
                + ' fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"'
                + ' stroke-linecap="round"/></svg></button></td>'
            + '</tr>';
    }).join(''));

    renderDetailPeriodButtons();
    const wasHidden = $('#spending-detail').prop('hidden');
    $('#spending-detail').prop('hidden', false);
    if (wasHidden) {
        const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        $('#spending-detail')[0].scrollIntoView({
            behavior: reduceMotion ? 'auto' : 'smooth',
            block: 'start'
        });
    }
    $('#spending-announcer').text(
        'Showing ' + summary + ' in ' + category.name + ', total ' + money.format(total) + '.');
}

/**
 * The nearest period in the given direction where the selected category has
 * transactions, or null when there is none.
 */
function adjacentDetailBucket(step) {
    const model = state.spendingData;
    const selection = state.spendingSelection;
    if (!model || !selection) {
        return null;
    }
    const index = model.buckets.findIndex(bucket => bucket.key === selection.bucketKey);
    for (let i = index + step; i >= 0 && i < model.buckets.length; i += step) {
        if ((model.buckets[i].counts.get(selection.key) || 0) > 0) {
            return model.buckets[i];
        }
    }
    return null;
}

function renderDetailPeriodButtons() {
    $('#detail-prev').prop('disabled', !adjacentDetailBucket(-1));
    $('#detail-next').prop('disabled', !adjacentDetailBucket(1));
}

export function moveDetailPeriod(step) {
    const target = adjacentDetailBucket(step);
    if (!target) {
        return;
    }
    state.spendingSelection = { key: state.spendingSelection.key, bucketKey: target.key };
    applySpendingSelection();
    renderSpendingDetail();
}

export function closeSpendingDetail() {
    state.spendingSelection = null;
    state.editingTransactionId = null;
    $('#spending-detail').prop('hidden', true);
    $('#detail-body').empty();
    $('#spending-announcer').text('');
    applySpendingSelection();
}
