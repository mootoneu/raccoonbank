/* ==========================================================================
   RaccoonBank - shared transaction editor

   The one editor for a saved transaction. It lives in the dialog in index.html
   so it can be opened from the transactions table and from the spending detail
   panel; both call openTransactionModal with a transaction id.
   ========================================================================== */

import { state } from './state.js';
import { errorDetail, formatDate, toNumber, toast } from './utils.js';

let editingModalId = null;
let editingModalTransaction = null;
let splitTotal = null;
let afterChange = async () => {};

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

export function openTransactionModal(id) {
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

export function initTransactionEditor(options) {
    afterChange = (options && options.afterChange) || afterChange;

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
