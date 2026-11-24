/* ==========================================================================
   RaccoonBank - Transactions view
   Filtering, sorting, selection, bulk editing and inline transaction edits.
   ========================================================================== */

import {
    state, adminGroups, CATEGORY_NONE, categoryGroupId, getCategory, refreshReccuring
} from './state.js';
import {
    STORAGE_KEYS, categoryChip, errorDetail, esc, fillSelect, formatDate, money,
    normalizeReccuringTitle, readStoredState, renderDetailEditRow,
    saveTransactionEdit, storeState, toNumber, toast
} from './utils.js';
import { renderReccuring } from './view-reccuring.js';

const TRANSACTION_PAGE_SIZE = 100;
let transactionPage = 1;

const TRANSACTION_SORTERS = {
    date: transaction => String(transaction.bankDate || ''),
    name: transaction => String(transaction.title || ''),
    description: transaction => String(transaction.description || ''),
    ref: transaction => String(transaction.billId || ''),
    category: transaction => getCategory(transaction.categoryId).name,
    amount: transaction => toNumber(transaction.amount)
};

/* --------------------------------------------------------------------------
   Filtering and sorting
   -------------------------------------------------------------------------- */

function scheduleTransactionsRender() {
    transactionPage = 1;
    window.clearTimeout(state.transactionFilterTimer);
    state.transactionFilterTimer = window.setTimeout(renderTransactions, 120);
}

function readTransactionFilters() {
    const numberOf = selector => {
        const raw = String($(selector).val() || '').trim();
        const value = Number(raw);
        return raw === '' || !Number.isFinite(value) ? null : value;
    };
    const textOf = selector => String($(selector).val() || '').trim().toLowerCase();
    const dateOf = selector => {
        const value = String($(selector).val() || '').trim();
        return /^\d{4}-\d{2}-\d{2}$/.test(value) ? value : null;
    };
    const category = String($('#tx-filter-category').val() || '');
    const group = String($('#tx-filter-group').val() || '');
    return {
        category: category === '' ? null : Number(category),
        group: group === '' ? null : Number(group),
        min: numberOf('#tx-filter-min'),
        max: numberOf('#tx-filter-max'),
        name: textOf('#tx-filter-name'),
        description: textOf('#tx-filter-description'),
        start: dateOf('#tx-filter-start'),
        end: dateOf('#tx-filter-end')
    };
}

/** Amount limits apply to the absolute value, so spending and income are both covered. */
function filterTransactions(list, filters) {
    return list.filter(transaction => {
        if (filters.category !== null && (Number(transaction.categoryId) || 0) !== filters.category) {
            return false;
        }
        if (filters.group !== null && categoryGroupId(transaction.categoryId) !== filters.group) {
            return false;
        }
        const amount = Math.abs(toNumber(transaction.amount));
        if (filters.min !== null && amount < filters.min) {
            return false;
        }
        if (filters.max !== null && amount > filters.max) {
            return false;
        }
        const bankDate = String(transaction.bankDate || '');
        if (filters.start !== null && bankDate < filters.start) {
            return false;
        }
        if (filters.end !== null && bankDate > filters.end) {
            return false;
        }
        if (filters.name && !String(transaction.title || '').toLowerCase().includes(filters.name)) {
            return false;
        }
        return !filters.description
            || String(transaction.description || '').toLowerCase().includes(filters.description);
    });
}

function sortTransactions(list) {
    const sort = state.transactionSort;
    const valueOf = TRANSACTION_SORTERS[sort.key];
    const sign = sort.direction === 'asc' ? 1 : -1;
    return list.slice().sort((a, b) => {
        const left = valueOf(a);
        const right = valueOf(b);
        let compared;
        if (typeof left === 'string') {
            compared = left.localeCompare(right, 'en', { sensitivity: 'base' });
        } else {
            compared = left < right ? -1 : (left > right ? 1 : 0);
        }
        return (compared || Number(a.id) - Number(b.id)) * sign;
    });
}

function sortTransactionsBy(key) {
    transactionPage = 1;
    const sort = state.transactionSort;
    if (sort.key === key) {
        sort.direction = sort.direction === 'asc' ? 'desc' : 'asc';
    } else {
        state.transactionSort = {
            key: key,
            direction: key === 'date' || key === 'amount' ? 'desc' : 'asc'
        };
    }
    renderTransactions();
}

function renderSortIndicators() {
    const sort = state.transactionSort;
    $('#tx-table th[data-sort]').each(function () {
        const active = this.getAttribute('data-sort') === sort.key;
        const ascending = sort.direction === 'asc';
        $(this).attr('aria-sort', active ? (ascending ? 'ascending' : 'descending') : 'none');
        $(this).find('.tx-sort-mark').text(active ? (ascending ? '▲' : '▼') : '');
    });
}

function resetTransactionFilters() {
    transactionPage = 1;
    $('#transactions-view .tx-filter').val('');
    renderTransactions();
}

function ensureTransactionOptions() {
    const categories = state.categories
        .filter(category => Number(category.id) !== CATEGORY_NONE.id)
        .slice()
        .sort((a, b) => Number(a.id) - Number(b.id))
        .map(category => ({ value: String(category.id), label: category.name }));
    const uncategorized = { value: '0', label: 'Uncategorized' };

    fillSelect($('#tx-filter-category'),
        [{ value: '', label: 'All categories' }, uncategorized].concat(categories));
    fillSelect($('#tx-filter-group'),
        [{ value: '', label: 'All groups' }, uncategorized].concat(adminGroups().map(group => ({
            value: String(group.id),
            label: group.label
        }))));
    fillSelect($('#tx-bulk-category'),
        [{ value: '', label: 'Choose a category…' }, uncategorized].concat(categories));
}

/* --------------------------------------------------------------------------
   Rendering
   -------------------------------------------------------------------------- */

function renderTransactions() {
    ensureTransactionOptions();
    const visible = sortTransactions(filterTransactions(state.transactions, readTransactionFilters()));
    const pageCount = Math.max(1, Math.ceil(visible.length / TRANSACTION_PAGE_SIZE));
    transactionPage = Math.min(Math.max(1, transactionPage), pageCount);
    const start = (transactionPage - 1) * TRANSACTION_PAGE_SIZE;
    const pageRows = visible.slice(start, start + TRANSACTION_PAGE_SIZE);

    state.transactionVisible = pageRows.map(transaction => Number(transaction.id));
    $('#tx-body').html(pageRows.map(renderTransactionRow).join(''));
    $('#tx-count').text(visible.length + ' of ' + state.transactions.length
        + (state.transactions.length === 1 ? ' transaction' : ' transactions'));
    $('#tx-empty').prop('hidden', visible.length > 0);

    $('#tx-pagination').prop('hidden', pageCount === 1);
    $('#tx-page-status').text(
        'Showing ' + (start + 1) + '–' + Math.min(start + TRANSACTION_PAGE_SIZE, visible.length)
        + ' of ' + visible.length + ' · page ' + transactionPage + ' of ' + pageCount);
    $('#tx-page-prev').prop('disabled', transactionPage === 1);
    $('#tx-page-next').prop('disabled', transactionPage === pageCount);

    renderSortIndicators();
    updateTransactionSelectionUi();
    saveTransactionFilters();
}

function renderTransactionRow(transaction) {
    const id = Number(transaction.id);
    if (id === state.editingTransactionId) {
        return renderDetailEditRow(transaction, 9);
    }
    const selected = state.transactionSelection.has(id);
    const amount = toNumber(transaction.amount);
    const description = String(transaction.description || '');
    return '<tr class="tx-row' + (selected ? ' is-selected' : '') + '" data-id="' + id + '">'
        + '<td class="col-select"><input type="checkbox" class="tx-select" data-id="' + id + '"'
            + (selected ? ' checked' : '') + ' aria-label="Select ' + esc(transaction.title) + '"></td>'
        + '<td class="date-cell">' + esc(formatDate(transaction.bankDate)) + '</td>'
        + '<td><div class="tx-title" title="' + esc(transaction.title) + '">' + esc(transaction.title) + '</div></td>'
        + '<td><div class="tx-sub" title="' + esc(description) + '">' + esc(description) + '</div></td>'
        + '<td class="tx-ref">' + esc(transaction.billId || '') + '</td>'
        + '<td>' + categoryChip(getCategory(transaction.categoryId)) + '</td>'
        + '<td class="align-right"><span class="amount ' + (amount < 0 ? 'negative' : 'positive') + '">'
            + esc(money.format(amount)) + '</span></td>'
        + '<td class="col-edit">'
            + '<button type="button" class="btn btn-ghost btn-sm tx-modal-edit-btn" data-id="' + id + '"'
            + ' aria-label="Edit ' + esc(transaction.title) + '">Edit</button></td>'
        + '<td class="col-action"><div class="tx-actions">'
            + '<button type="button" class="icon-btn tx-reccuring-btn" data-id="' + id + '"'
            + ' aria-label="Set recurring cost for ' + esc(transaction.title) + '" title="Set recurring">'
            + '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M17 1l4 4-4 4M3 11V9a4 4 0 014-4h14'
            + 'M7 23l-4-4 4-4M21 13v2a4 4 0 01-4 4H3" fill="none" stroke="currentColor"'
            + ' stroke-width="1.7" stroke-linejoin="round" stroke-linecap="round"/></svg></button>'
            + '<button type="button" class="icon-btn tx-edit-btn" data-id="' + id + '"'
            + ' aria-label="Edit transaction ' + esc(transaction.title) + '" title="Edit transaction">'
            + '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20h4L19 9l-4-4L4 16v4zM14 6l4 4"'
            + ' fill="none" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round"'
            + ' stroke-linecap="round"/></svg></button>'
            + '</div></td>'
        + '</tr>';
}

async function openReccuringFromTransaction(id, button) {
    const transaction = state.transactions.find(item => Number(item.id) === Number(id));
    if (!transaction) {
        toast('That transaction could not be found.', 'error');
        return;
    }
    const parts = String(transaction.bankDate || '').split('-');
    const day = Number(parts[2]);
    if (!Number.isInteger(day) || day < 1 || day > 31) {
        toast('That transaction has no valid bank date to copy the day from.', 'error');
        return;
    }
    const payload = {
        day: day,
        title: normalizeReccuringTitle(transaction.title),
        amount: toNumber(transaction.amount),
        categoryId: Number(transaction.categoryId) || 0
    };
    const $button = $(button || []);
    $button.prop('disabled', true).attr('aria-busy', 'true');
    try {
        const created = await $.ajax({
            url: '/api/reccuring-costs',
            method: 'POST',
            contentType: 'application/json',
            dataType: 'json',
            data: JSON.stringify(payload)
        });
        const title = created && created.title ? created.title : payload.title;
        toast('Recurring cost “' + title + '” added.', 'success');
        await refreshReccuring();
        renderReccuring();
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $button.prop('disabled', false).removeAttr('aria-busy');
    }
}

/* --------------------------------------------------------------------------
   Modal editor
   -------------------------------------------------------------------------- */

let editingModalId = null;
let editingModalTransaction = null;
let splitTotal = null;

const EDIT_FIELD_NAMES = ['title', 'description', 'billId', 'amount'];

function txEditField(part, name) {
    return $('#tx-' + part + '-' + (name === 'billId' ? 'bill' : name));
}

function resetSplitPart() {
    splitTotal = null;
    $('#tx-split-part').prop('hidden', true);
    EDIT_FIELD_NAMES.forEach(name => {
        txEditField('split', name).val('').removeClass('is-invalid');
    });
    txEditField('edit', 'amount').removeAttr('data-totalamount');
    txEditField('split', 'amount').removeAttr('data-totalamount');
    $('#tx-split-btn').text('Split transaction');
}

function openTransactionModal(id) {
    const transaction = state.transactions.find(item => Number(item.id) === Number(id));
    if (!transaction) {
        toast('That transaction could not be found.', 'error');
        return;
    }

    editingModalId = Number(id);
    editingModalTransaction = transaction;
    $('#transaction-modal-sub').text(
        String(transaction.title || '') + ' · ' + formatDate(transaction.bankDate));
    EDIT_FIELD_NAMES.forEach(name => {
        const value = transaction[name];
        txEditField('edit', name).val(
            value === null || value === undefined ? '' : (name === 'amount' ? toNumber(value) : value));
    });
    resetSplitPart();
    $('#transaction-form .text-input').removeClass('is-invalid');
    $('#transaction-modal').prop('hidden', false);
    window.requestAnimationFrame(() => {
        $('#tx-edit-title').trigger('focus').trigger('select');
    });
}

function closeTransactionModal() {
    $('#transaction-modal').prop('hidden', true);
    editingModalId = null;
    editingModalTransaction = null;
    resetSplitPart();
}

function addSplitPart() {
    const $amount = txEditField('edit', 'amount');
    const raw = String($amount.val() || '').trim();
    const total = Number(raw);
    if (raw === '' || !Number.isFinite(total)) {
        $amount.addClass('is-invalid').trigger('focus');
        toast('Enter a valid amount before splitting this transaction.', 'error');
        return;
    }

    ['title', 'description', 'billId'].forEach(name => {
        txEditField('split', name).val(txEditField('edit', name).val());
    });
    txEditField('split', 'amount').val('0');
    splitTotal = total;
    $amount.add(txEditField('split', 'amount')).attr('data-totalamount', String(total));
    $('#tx-split-part').prop('hidden', false);
    $('#tx-split-btn').text('Remove split');
    $('#transaction-form .text-input').removeClass('is-invalid');
}

/** Keep the two split amounts adding up to the amount captured at split time. */
function syncModalAmounts(input) {
    if (splitTotal === null) {
        return;
    }
    const $primary = txEditField('edit', 'amount');
    const $split = txEditField('split', 'amount');
    const $target = input === $primary[0] ? $split : $primary;
    const amountOf = $field => {
        const raw = String($field.val() || '').trim();
        if (raw === '') {
            return 0;
        }
        const value = Number(raw);
        return Number.isFinite(value) ? value : 0;
    };
    const next = Math.round(
        (amountOf($target) + splitTotal - amountOf($primary) - amountOf($split)) * 100) / 100;
    $target.val(next.toFixed(2)).removeClass('is-invalid');
}

async function saveTransactionModal() {
    if (editingModalId === null || !editingModalTransaction) {
        return;
    }

    const title = String(txEditField('edit', 'title').val() || '').trim();
    const amountRaw = String(txEditField('edit', 'amount').val() || '').trim();
    const amount = Number(amountRaw);
    let invalid = null;
    if (!title) {
        invalid = txEditField('edit', 'title');
    } else if (amountRaw === '' || !Number.isFinite(amount)) {
        invalid = txEditField('edit', 'amount');
    }

    let split = null;
    if (splitTotal !== null && !invalid) {
        const splitTitle = String(txEditField('split', 'title').val() || '').trim();
        const splitAmountRaw = String(txEditField('split', 'amount').val() || '').trim();
        const splitAmount = Number(splitAmountRaw);
        if (!splitTitle) {
            invalid = txEditField('split', 'title');
        } else if (splitAmountRaw === '' || !Number.isFinite(splitAmount)) {
            invalid = txEditField('split', 'amount');
        } else {
            split = {
                title: splitTitle,
                description: String(txEditField('split', 'description').val() || '').trim(),
                billId: String(txEditField('split', 'bill').val() || '').trim(),
                amount: splitAmount
            };
        }
    }
    if (invalid) {
        invalid.addClass('is-invalid').trigger('focus');
        toast('Title and amount are required.', 'error');
        return;
    }

    const payload = {
        categoryId: Number(editingModalTransaction.categoryId) || 0,
        title: title,
        description: String(txEditField('edit', 'description').val() || '').trim(),
        billId: String(txEditField('edit', 'bill').val() || '').trim(),
        amount: amount
    };
    if (split) {
        payload.split = split;
    }

    const $buttons = $('#tx-edit-save, #tx-split-btn, #tx-edit-remove-split')
        .prop('disabled', true).attr('aria-busy', 'true');
    try {
        await $.ajax({
            url: '/api/transactions/' + encodeURIComponent(editingModalId),
            method: 'PUT',
            contentType: 'application/json',
            dataType: 'json',
            data: JSON.stringify(payload)
        });
        closeTransactionModal();
        toast(split ? 'Transaction split into two.' : 'Transaction updated.', 'success');
        await afterChange();
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $buttons.prop('disabled', false).removeAttr('aria-busy');
    }
}

/* --------------------------------------------------------------------------
   Selection and bulk editing
   -------------------------------------------------------------------------- */

function toggleTransactionSelection(id, selected) {
    if (selected) {
        state.transactionSelection.add(id);
    } else {
        state.transactionSelection.delete(id);
    }
    updateTransactionSelectionUi();
}

function setVisibleSelection(selected) {
    state.transactionVisible.forEach(id => {
        if (selected) {
            state.transactionSelection.add(id);
        } else {
            state.transactionSelection.delete(id);
        }
    });
    updateTransactionSelectionUi();
}

function reverseVisibleSelection() {
    state.transactionVisible.forEach(id => {
        if (state.transactionSelection.has(id)) {
            state.transactionSelection.delete(id);
        } else {
            state.transactionSelection.add(id);
        }
    });
    updateTransactionSelectionUi();
}

function updateTransactionSelectionUi() {
    const selection = state.transactionSelection;
    const visible = state.transactionVisible;
    const visibleSet = new Set(visible);
    const visibleSelected = visible.filter(id => selection.has(id)).length;
    let hidden = 0;
    selection.forEach(id => {
        if (!visibleSet.has(id)) {
            hidden += 1;
        }
    });

    $('#tx-selected-count').text(selection.size + ' selected'
        + (hidden ? ' (' + hidden + ' on other pages or hidden by filters)' : ''));
    $('#tx-select-all-header')
        .prop('checked', visible.length > 0 && visibleSelected === visible.length)
        .prop('indeterminate', visibleSelected > 0 && visibleSelected < visible.length);
    $('#tx-select-visible, #tx-reverse-selection').prop('disabled', visible.length === 0);
    $('#tx-clear-selection').prop('disabled', selection.size === 0);
    $('#tx-bulk-apply').prop('disabled', selection.size === 0 || $('#tx-bulk-category').val() === '');
    $('#tx-body .tx-row').each(function () {
        const selected = selection.has(Number(this.getAttribute('data-id')));
        $(this).toggleClass('is-selected', selected);
        $(this).find('.tx-select').prop('checked', selected);
    });
}

async function applyBulkCategory() {
    const ids = Array.from(state.transactionSelection);
    const choice = String($('#tx-bulk-category').val() || '');
    if (!ids.length || choice === '') {
        return;
    }
    const categoryId = Number(choice);
    const label = getCategory(categoryId).name;
    const count = ids.length + (ids.length === 1 ? ' transaction' : ' transactions');
    if (!window.confirm('Set the category of ' + count + ' to “' + label + '”?')) {
        return;
    }

    const $button = $('#tx-bulk-apply');
    $button.prop('disabled', true).attr('aria-busy', 'true');
    try {
        const result = await $.ajax({
            url: '/api/transactions/category',
            method: 'PUT',
            contentType: 'application/json',
            dataType: 'json',
            data: JSON.stringify({ ids: ids, categoryId: categoryId })
        });
        state.transactionSelection.clear();
        toast(result.updated + (result.updated === 1 ? ' transaction' : ' transactions')
            + ' set to “' + label + '”.', 'success');
        await afterChange();
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $button.removeAttr('aria-busy');
        updateTransactionSelectionUi();
    }
}

/* --------------------------------------------------------------------------
   Saved filter state
   -------------------------------------------------------------------------- */

function saveTransactionFilters() {
    if (!state.filtersRestored.transactions) {
        return;
    }
    storeState(STORAGE_KEYS.transactionFilters, {
        category: String($('#tx-filter-category').val() || ''),
        group: String($('#tx-filter-group').val() || ''),
        min: String($('#tx-filter-min').val() || ''),
        max: String($('#tx-filter-max').val() || ''),
        name: String($('#tx-filter-name').val() || ''),
        description: String($('#tx-filter-description').val() || ''),
        start: String($('#tx-filter-start').val() || ''),
        end: String($('#tx-filter-end').val() || '')
    });
}

function restoreTransactionFilters() {
    state.filtersRestored.transactions = true;
    const stored = readStoredState(STORAGE_KEYS.transactionFilters);
    if (!stored) {
        return;
    }
    ensureTransactionOptions();
    const restoreSelect = (selector, value) => {
        const $select = $(selector);
        if (typeof value === 'string' && value !== ''
                && $select.find('option').filter(function () {
                    return this.value === value;
                }).length) {
            $select.val(value);
        }
    };
    restoreSelect('#tx-filter-category', stored.category);
    restoreSelect('#tx-filter-group', stored.group);
    ['min', 'max', 'name', 'description', 'start', 'end'].forEach(key => {
        if (typeof stored[key] === 'string') {
            $('#tx-filter-' + key).val(stored[key]);
        }
    });
}

/* --------------------------------------------------------------------------
   Events
   -------------------------------------------------------------------------- */

let afterChange = async () => {};

export function initTransactionsView(options) {
    afterChange = (options && options.afterChange) || afterChange;

    $('#transactions-view .tx-filter').on('input change', scheduleTransactionsRender);
    $('#tx-filter-reset').on('click', resetTransactionFilters);
    $('#tx-page-prev').on('click', function () {
        transactionPage = Math.max(1, transactionPage - 1);
        renderTransactions();
        $('#transactions-view .tx-table-wrap').scrollTop(0);
    });
    $('#tx-page-next').on('click', function () {
        transactionPage += 1;
        renderTransactions();
        $('#transactions-view .tx-table-wrap').scrollTop(0);
    });
    $('#transactions-view').on('click', '.tx-sort', function () {
        sortTransactionsBy(this.closest('th').getAttribute('data-sort'));
    });
    $('#tx-select-all-header').on('change', function () {
        setVisibleSelection(this.checked);
    });
    $('#tx-select-visible').on('click', function () {
        setVisibleSelection(true);
    });
    $('#tx-reverse-selection').on('click', reverseVisibleSelection);
    $('#tx-clear-selection').on('click', function () {
        state.transactionSelection.clear();
        updateTransactionSelectionUi();
    });
    $('#tx-bulk-category').on('change', updateTransactionSelectionUi);
    $('#tx-bulk-apply').on('click', applyBulkCategory);
    $('#tx-body')
        .on('change', '.tx-select', function () {
            toggleTransactionSelection(Number(this.getAttribute('data-id')), this.checked);
        })
        .on('click', '.tx-edit-btn', function () {
            state.editingTransactionId = Number(this.getAttribute('data-id'));
            renderTransactions();
        })
        .on('click', '.tx-modal-edit-btn', function () {
            openTransactionModal(Number(this.getAttribute('data-id')));
        })
        .on('click', '.tx-reccuring-btn', function () {
            openReccuringFromTransaction(Number(this.getAttribute('data-id')), this);
        })
        .on('click', '.detail-edit-cancel', function () {
            state.editingTransactionId = null;
            renderTransactions();
        })
        .on('submit', '.detail-edit-form', function (event) {
            event.preventDefault();
            saveTransactionEdit(this, afterChange);
        });

    $('#transaction-form')
        .on('input', '.text-input', function () {
            this.classList.remove('is-invalid');
            if (this.id === 'tx-edit-amount' || this.id === 'tx-split-amount') {
                syncModalAmounts(this);
            }
        })
        .on('submit', function (event) {
            event.preventDefault();
            saveTransactionModal();
        });
    $('#tx-split-btn').on('click', function () {
        if (splitTotal === null) {
            addSplitPart();
        } else {
            resetSplitPart();
        }
    });
    $('#tx-edit-remove-split').on('click', resetSplitPart);
    $('#transaction-modal-close, #tx-edit-cancel').on('click', closeTransactionModal);
    $('#transaction-modal').on('click', function (event) {
        if (event.target === this) {
            closeTransactionModal();
        }
    });
    $(document).on('keydown', function (event) {
        if (event.key === 'Escape' && !$('#transaction-modal').prop('hidden')) {
            closeTransactionModal();
        }
    });
}

export { renderTransactions, restoreTransactionFilters };
