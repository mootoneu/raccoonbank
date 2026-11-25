/* ==========================================================================
   RaccoonBank - Planned spending section

   Owns the planned cards, their totals, the editor modal, the remembered draft
   and the arithmetic amount field. Called from app.js; the spending view knows
   nothing about planned internals.
   ========================================================================== */

import { state, getCategory, refreshPlannedSpending } from './state.js';
import { plural, STORAGE_KEYS, categoryPalette, collapseSpaces, errorDetail, esc, formatDate, money, monthKey,
    parseIsoDate, readStoredState, storeState, toast, toNumber } from './utils.js';
import { evaluateArithmeticExpression } from './expression.js';

/** View-scoped state in one object. */
const plannedView = { editingId: null, onChange: () => {} };

function plannedIsPastDue(dueDate) {
    const due = parseIsoDate(dueDate);
    if (!due) {
        return false;
    }
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return due < today;
}

function renderPlannedTotals(items) {
    const month = monthKey(new Date());
    let monthTotal = 0;
    let overall = 0;
    items.forEach(item => {
        const amount = toNumber(item.amount);
        overall += amount;
        if (item.dueDate && String(item.dueDate).startsWith(month)) {
            monthTotal += amount;
        }
    });
    $('#planned-total-month').text(money.format(monthTotal));
    $('#planned-total-overall').text(money.format(overall));
}

/** The backend returns the list already ordered by due date (undated last). */
export function renderPlannedSpending() {
    const items = state.plannedSpending;
    const $cards = $('#planned-spending-cards').empty();
    renderPlannedTotals(items);
    items.forEach(item => {
        const palette = categoryPalette(getCategory(item.categoryId || 0).color);
        const amount = money.format(toNumber(item.amount));
        $('<button>', {
            type: 'button',
            class: 'planned-card'
                + (plannedIsPastDue(item.dueDate) ? ' is-overdue' : '')
                + (item.isSpent ? ' is-spent' : ''),
            'data-id': item.id,
            'aria-label': 'Edit ' + item.title + ', ' + amount
        }).css({
            backgroundColor: palette.background,
            color: palette.foreground
        }).html(
            '<span class="planned-card-top">'
            + '<span class="planned-card-title">' + esc(item.title) + '</span>'
            + '<span class="planned-card-amount">' + esc(amount) + '</span>'
            + '</span>'
            + '<span class="planned-card-due">'
            + (item.dueDate ? esc(formatDate(item.dueDate)) : 'No due date')
            + '</span>'
        ).appendTo($cards);
    });
    $('#planned-spending-cards').prop('hidden', items.length === 0);
    $('#planned-spending-empty').prop('hidden', items.length > 0);
    $('#planned-section-sub').text(items.length
        ? plural(items.length, 'item', 'items') + ' · ordered by due date'
        : 'Upcoming one-off spending');
}

function plannedDraft() {
    return readStoredState(STORAGE_KEYS.plannedSpendingDraft) || {};
}

function rememberPlannedDraft(values) {
    storeState(STORAGE_KEYS.plannedSpendingDraft, {
        dueDate: values.dueDate || '',
        title: values.title || '',
        amount: values.amount === null || values.amount === undefined
            ? '' : values.amount,
        categoryId: values.categoryId || '',
        isSpent: values.isSpent === true
    });
}

function clearPlannedAmountError() {
    $('#planned-amount').removeClass('is-invalid');
    $('#planned-amount-error').text('').prop('hidden', true);
}

function evaluatePlannedAmount() {
    const $input = $('#planned-amount');
    try {
        const value = evaluateArithmeticExpression($input.val());
        $input.val(String(value));
        clearPlannedAmountError();
        $input.trigger('change');
    } catch (error) {
        $input.addClass('is-invalid').trigger('focus');
        $('#planned-amount-error').text(error.message || 'Invalid expression.').prop('hidden', false);
    }
}

function plannedFormValues() {
    const dueDate = String($('#planned-due-date').val() || '').trim();
    const title = collapseSpaces($('#planned-title').val());
    const amountText = String($('#planned-amount').val() || '').trim();
    const categoryId = String($('#planned-category').val() || '').trim();
    return {
        dueDate: dueDate || null,
        title: title,
        amount: amountText === '' ? null : Number(amountText),
        categoryId: categoryId ? Number(categoryId) : null,
        isSpent: $('#planned-is-spent').prop('checked') === true
    };
}

function renderPlannedCategoryOptions(selectedId) {
    const $select = $('#planned-category').empty();
    $('<option>', { value: '', text: 'No category' }).appendTo($select);
    state.categories.slice()
        .sort((a, b) => Number(a.id) - Number(b.id))
        .forEach(category => {
            const palette = categoryPalette(category.color);
            $('<option>', { value: category.id, text: category.name })
                .css({ backgroundColor: palette.background, color: palette.foreground })
                .appendTo($select);
        });
    $select.val(selectedId ? String(selectedId) : '');
}

function togglePlannedSection() {
    const $section = $('#planned-spending-section');
    const folded = $section.toggleClass('is-folded').hasClass('is-folded');
    $('#planned-toggle-btn')
        .attr('aria-expanded', String(!folded))
        .attr('aria-label', folded ? 'Expand planned spending' : 'Fold planned spending')
        .attr('title', folded ? 'Expand planned spending' : 'Fold planned spending');
}

function isPlannedModalOpen() {
    return !$('#planned-modal').prop('hidden');
}

function openPlannedModal(id) {
    const item = state.plannedSpending.find(entry => Number(entry.id) === Number(id));
    if (!item) {
        return;
    }
    plannedView.editingId = Number(id);
    $('#planned-modal-title').text('Edit planned spending');
    $('#planned-modal-sub').text('Change the details or remove this item.');
    $('#planned-due-date').val(item.dueDate || '');
    $('#planned-title').val(item.title || '');
    $('#planned-amount').val(toNumber(item.amount));
    $('#planned-is-spent').prop('checked', item.isSpent === true);
    renderPlannedCategoryOptions(item.categoryId);
    $('#planned-delete-btn').prop('hidden', false);
    $('#planned-save-btn').text('Save changes');
    $('#planned-form .text-input').removeClass('is-invalid');
    clearPlannedAmountError();
    $('#planned-modal').prop('hidden', false);
    window.requestAnimationFrame(() => {
        $('#planned-title').trigger('focus').trigger('select');
    });
}

export function closePlannedModal() {
    $('#planned-modal').prop('hidden', true);
    plannedView.editingId = null;
}

async function reload() {
    await refreshPlannedSpending();
    renderPlannedSpending();
    plannedView.onChange();
}

async function addPlannedSpending() {
    if (isPlannedModalOpen()) {
        return;
    }
    const draft = plannedDraft();
    const amount = Number(draft.amount);
    const payload = {
        dueDate: draft.dueDate || null,
        title: draft.title || 'New planned spending',
        amount: draft.amount !== '' && draft.amount !== null && draft.amount !== undefined
            && Number.isFinite(amount) ? amount : 0,
        categoryId: draft.categoryId ? Number(draft.categoryId) : null,
        isSpent: draft.isSpent === true
    };
    $('#planned-add-btn').prop('disabled', true);
    try {
        const created = await $.ajax({
            url: '/api/planned-spending',
            method: 'POST',
            contentType: 'application/json',
            dataType: 'json',
            data: JSON.stringify(payload)
        });
        toast('Planned spending added.', 'success');
        rememberPlannedDraft(payload);
        await reload();
        openPlannedModal(created.id);
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $('#planned-add-btn').prop('disabled', false);
    }
}

async function savePlannedSpending(event) {
    event.preventDefault();
    if (plannedView.editingId === null) {
        return;
    }
    const values = plannedFormValues();
    if (!values.title) {
        $('#planned-title').addClass('is-invalid').trigger('focus');
        toast('Give the planned spending a title.', 'error');
        return;
    }
    if (values.amount === null || !Number.isFinite(values.amount)) {
        $('#planned-amount').addClass('is-invalid').trigger('focus');
        toast('Enter an expected amount.', 'error');
        return;
    }

    $('#planned-save-btn').prop('disabled', true).attr('aria-busy', 'true');
    try {
        await $.ajax({
            url: '/api/planned-spending/' + encodeURIComponent(plannedView.editingId),
            method: 'PUT',
            contentType: 'application/json',
            dataType: 'json',
            data: JSON.stringify(values)
        });
        rememberPlannedDraft(values);
        toast('Planned spending updated.', 'success');
        closePlannedModal();
        await reload();
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $('#planned-save-btn').prop('disabled', false).removeAttr('aria-busy');
    }
}

async function deletePlannedSpending() {
    if (plannedView.editingId === null) {
        return;
    }
    const item = state.plannedSpending.find(entry => Number(entry.id) === plannedView.editingId);
    const label = item ? item.title : 'this item';
    if (!window.confirm('Delete the planned spending “' + label + '”?')) {
        return;
    }
    $('#planned-delete-btn').prop('disabled', true);
    try {
        await $.ajax({
            url: '/api/planned-spending/' + encodeURIComponent(plannedView.editingId),
            method: 'DELETE'
        });
        toast('Planned spending deleted.', 'success');
        closePlannedModal();
        await reload();
    } catch (xhr) {
        toast(errorDetail(xhr), 'error');
    } finally {
        $('#planned-delete-btn').prop('disabled', false);
    }
}

export function initPlannedView(options) {
    plannedView.onChange = (options && options.onPlannedChange) || plannedView.onChange;

    $('#planned-toggle-btn').on('click', togglePlannedSection);
    $('#planned-add-btn').on('click', addPlannedSpending);
    $('#planned-spending-cards').on('click', '.planned-card', function () {
        openPlannedModal(this.getAttribute('data-id'));
    });
    $('#planned-modal-close, #planned-cancel-btn').on('click', closePlannedModal);
    $('#planned-modal').on('click', function (event) {
        if (event.target === this) {
            closePlannedModal();
        }
    });
    $('#planned-delete-btn').on('click', deletePlannedSpending);
    $('#planned-form').on('submit', savePlannedSpending);
    $('#planned-form').on('input change', 'input, select', function () {
        this.classList.remove('is-invalid');
        if (this.id === 'planned-amount') {
            $('#planned-amount-error').text('').prop('hidden', true);
        }
        rememberPlannedDraft(plannedFormValues());
    });
    $('#planned-amount').on('keydown', function (event) {
        if (event.key === 'Enter' || event.key === 'Return') {
            event.preventDefault();
            evaluatePlannedAmount();
        }
    });

    $(document).on('keydown', function (event) {
        if (event.key === 'Escape' && isPlannedModalOpen()) {
            closePlannedModal();
        }
    });
}
