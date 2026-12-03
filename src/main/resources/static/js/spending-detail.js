/* ==========================================================================
   RaccoonBank - Spending grouping and transaction detail panel

   Shared by the histogram and the detail panel: category/group keys, segment
   selection and the list of transactions behind a selected segment.
   ========================================================================== */

import { state, categoryKey, groupCategory, getCategory } from './state.js';
import { plural, esc, formatDate, money, safeColor, EARNED_COLOR } from './utils.js';
import { dateCell, titleCell, typeCell } from './transaction-cells.js';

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
        && selection.kind !== 'earnings'
        && selection.key === segment.key
        && selection.bucketKey === segment.bucket.key);
}

export function applySpendingSelection() {
    d3.selectAll('#spending-histogram .hist-segment')
        .classed('is-selected', segment => isSpendingSelected(segment));
}

export function selectSpendingSegment(key, bucketKey) {
    state.spendingSelection = {
        kind: 'spending',
        key: Number(key) || 0,
        bucketKey: String(bucketKey)
    };
    applySpendingSelection();
    renderSpendingDetail();
}

export function selectSpendingEarnings() {
    state.spendingSelection = { kind: 'earnings' };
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

    if (selection.kind === 'earnings') {
        renderEarningsDetail(model);
        return;
    }

    const bucket = model.buckets.find(candidate => candidate.key === selection.bucketKey);
    const items = bucket
        ? bucket.transactions
            .filter(entry => spendingEntryKey(entry.transaction) === selection.key)
            .sort(byNewestFirst)
        : [];

    if (!items.length) {
        closeSpendingDetail();
        return;
    }

    const category = spendingDisplayCategory(selection.key);
    const total = d3.sum(items, entry => entry.amount);
    const preposition = model.range === 'month' ? 'on' : 'in';
    const summary = plural(items.length, 'transaction ', 'transactions ')
        + preposition + ' ' + bucket.fullLabel;

    $('#detail-eyebrow-label').text('Category detail');
    $('#detail-bucket').text('· ' + bucket.fullLabel);
    $('#detail-title').text(category.name);
    $('#detail-category-dot').css('background-color', safeColor(category.color));
    $('#detail-summary').text(summary + '.');
    $('#detail-total').text(money.format(total)).removeClass('is-positive');
    $('#detail-body').html(items.map(entry =>
        detailRow(entry, 'negative', money.format(-entry.amount))).join(''));

    revealDetailPanel();
    $('#spending-announcer').text(
        'Showing ' + summary + ' in ' + category.name + ', total ' + money.format(total) + '.');
}

/**
 * All earnings in the selected period, shown in the same panel as spending.
 */
function renderEarningsDetail(model) {
    const items = (model.earnings || []).slice().sort(byNewestFirst);
    if (!items.length) {
        closeSpendingDetail();
        return;
    }

    const periodLabel = model.range === 'all' ? model.rangeTag : model.periodLabel;
    const total = d3.sum(items, entry => entry.amount);
    const summary = plural(items.length, 'earning ', 'earnings ')
        + 'in ' + periodLabel;

    $('#detail-eyebrow-label').text('Earnings detail');
    $('#detail-bucket').text('· ' + periodLabel);
    $('#detail-title').text('Total earned');
    $('#detail-category-dot').css('background-color', EARNED_COLOR);
    $('#detail-summary').text(summary + '.');
    $('#detail-total').text(money.format(total)).addClass('is-positive');
    $('#detail-body').html(items.map(entry =>
        detailRow(entry, 'positive', money.format(entry.amount))).join(''));

    revealDetailPanel();
    $('#spending-announcer').text(
        'Showing ' + summary + ', total ' + money.format(total) + '.');
}

function byNewestFirst(a, b) {
    return b.date - a.date
        || (Number(b.transaction.id) || 0) - (Number(a.transaction.id) || 0);
}

function detailRow(entry, amountClass, amountText) {
    const transaction = entry.transaction;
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
        + dateCell(transaction.bankDate)
        + titleCell(transaction, note)
        + '<td class="date-cell detail-real-date">' + esc(formatDate(transaction.realDate)) + '</td>'
        + typeCell(transaction.paymentType)
        + '<td class="align-right"><span class="amount ' + amountClass + '">'
            + esc(amountText) + '</span></td>'
        + '<td class="col-action"><button type="button" class="icon-btn detail-edit-btn"'
            + ' data-id="' + Number(transaction.id) + '"'
            + ' aria-label="Edit transaction ' + esc(transaction.title) + '" title="Edit transaction">'
            + '<svg class="icon" aria-hidden="true"><use href="#i-pencil"/></svg></button></td>'
        + '</tr>';
}

function revealDetailPanel() {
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
    const earnings = state.spendingSelection
        && state.spendingSelection.kind === 'earnings';
    $('#detail-prev').prop('disabled', earnings || !adjacentDetailBucket(-1));
    $('#detail-next').prop('disabled', earnings || !adjacentDetailBucket(1));
}

export function moveDetailPeriod(step) {
    const target = adjacentDetailBucket(step);
    if (!target) {
        return;
    }
    state.spendingSelection = {
        ...state.spendingSelection,
        bucketKey: target.key
    };
    applySpendingSelection();
    renderSpendingDetail();
}

export function closeSpendingDetail() {
    state.spendingSelection = null;
    $('#spending-detail').prop('hidden', true);
    $('#detail-body').empty();
    $('#spending-announcer').text('');
    applySpendingSelection();
}
