/* ==========================================================================
   RaccoonBank - shared transaction editor

   The one editor for a saved transaction. It lives in the dialog in index.html
   so it can be opened from the transactions table and from the spending detail
   panel; both call openTransactionModal with a transaction id.
   ========================================================================== */

import { state } from './state.js';
import {
    balanceAmounts, categoryOptions, errorDetail, formatDate, rememberModalFocus, restoreModalFocus,
    toNumber, toast, trapModalFocus
} from './utils.js';

/** View-scoped state in one object, so it is visible and resettable. */
const editor = {
    editingId: null,
    transaction: null,
    splitTotal: null,
    afterChange: async () => {}
};

const EDIT_FIELD_NAMES = ['title', 'description', 'billId', 'amount'];

function txEditField(part, name) {
    return $('#tx-' + part + '-' + (name === 'billId' ? 'bill' : name));
}

function resetSplitPart() {
    editor.splitTotal = null;
    $('#tx-split-part').prop('hidden', true);
    EDIT_FIELD_NAMES.forEach(name => {
        txEditField('split', name).val('').removeClass('is-invalid');
    });
    txEditField('edit', 'amount').removeAttr('data-totalamount');
    txEditField('split', 'amount').removeAttr('data-totalamount');
    $('#tx-split-btn').text('Split transaction');
}

export function openTransactionModal(id) {
    rememberModalFocus();
    const transaction = state.transactions.find(item => Number(item.id) === Number(id));
    if (!transaction) {
        restoreModalFocus();
        toast('That transaction could not be found.', 'error');
        return;
    }

    editor.editingId = Number(id);
    editor.transaction = transaction;
    $('#transaction-modal-sub').text(
        String(transaction.title || '') + ' · ' + formatDate(transaction.bankDate));
    EDIT_FIELD_NAMES.forEach(name => {
        const value = transaction[name];
        txEditField('edit', name).val(
            value === null || value === undefined ? '' : (name === 'amount' ? toNumber(value) : value));
    });
    $('#tx-edit-category').html(categoryOptions(transaction.categoryId));
    resetSplitPart();
    $('#transaction-form .text-input').removeClass('is-invalid');
    $('#transaction-modal').prop('hidden', false);
    window.requestAnimationFrame(() => {
        $('#tx-edit-title').trigger('focus').trigger('select');
    });
}

function closeTransactionModal() {
    $('#transaction-modal').prop('hidden', true);
    restoreModalFocus();
    editor.editingId = null;
    editor.transaction = null;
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
    editor.splitTotal = total;
    $amount.add(txEditField('split', 'amount')).attr('data-totalamount', String(total));
    $('#tx-split-part').prop('hidden', false);
    $('#tx-split-btn').text('Remove split');
    $('#transaction-form .text-input').removeClass('is-invalid');
}

/** Keep the two split amounts adding up to the amount captured at split time. */
function syncModalAmounts(input) {
    if (editor.splitTotal === null) {
        return;
    }
    const $primary = txEditField('edit', 'amount');
    const $split = txEditField('split', 'amount');
    const primaryEdited = input === $primary[0];
    const $target = primaryEdited ? $split : $primary;
    const next = balanceAmounts(
        [$primary.val(), $split.val()], editor.splitTotal, primaryEdited ? 1 : 0);
    $target.val(next.toFixed(2)).removeClass('is-invalid');
}

async function saveTransactionModal() {
    if (editor.editingId === null || !editor.transaction) {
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
    if (editor.splitTotal !== null && !invalid) {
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
        categoryId: Number($('#tx-edit-category').val()) || 0,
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
            url: '/api/transactions/' + encodeURIComponent(editor.editingId),
            method: 'PUT',
            contentType: 'application/json',
            dataType: 'json',
            data: JSON.stringify(payload)
        });
        closeTransactionModal();
        toast(split ? 'Transaction split into two.' : 'Transaction updated.', 'success');
        await editor.afterChange();
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $buttons.prop('disabled', false).removeAttr('aria-busy');
    }
}

export function initTransactionEditor(options) {
    editor.afterChange = (options && options.afterChange) || editor.afterChange;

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
        if (editor.splitTotal === null) {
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
        if ($('#transaction-modal').prop('hidden')) {
            return;
        }
        trapModalFocus(event, '#transaction-modal');
        if (event.key === 'Escape') {
            closeTransactionModal();
        }
    });
}
