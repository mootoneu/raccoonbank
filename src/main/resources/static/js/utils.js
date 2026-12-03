/* ==========================================================================
   RaccoonBank - shared utilities
   Formatting, colors, escaping, storage, categories and small DOM helpers used
   by the core and by every view module.
   ========================================================================== */

import { state, CATEGORY_NONE, FALLBACK_COLOR, getCategory, visibleTransactions } from './state.js';
import { CHART } from './chart-colors.js';

export const EARNED_COLOR = CHART.earned;
export const OVERSPEND_COLOR = CHART.overspend;
const INK = CHART.ink;
const WHITE_RGB = Object.freeze({ r: 255, g: 255, b: 255 });
const INK_RGB = Object.freeze({ r: 21, g: 38, b: 33 });
const MIN_CONTRAST = 4.5;
const categoryPaletteCache = new Map();
export const MAX_FILE_SIZE = 10 * 1024 * 1024;
/** Matches com.raccoonbank.domain.Category.DEFAULT_COLOR. */
export const DEFAULT_CATEGORY_COLOR = '#78909C';
export const STORAGE_KEYS = Object.freeze({
    spendingFilters: 'raccoonbank.spending.filters',
    transactionFilters: 'raccoonbank.transactions.filters',
    plannedSpendingDraft: 'raccoonbank.planned-spending.draft',
    exceptionalExpanse: 'raccoonbank.exceptional-expanse'
});

/** The app is a single-user tool: one locale and one currency throughout. */
export const LOCALE = 'en-GB';
export const CURRENCY = 'EUR';

/** Use this instead of calling toLocaleDateString with a literal locale. */
export function formatLocaleDate(date, options) {
    return date.toLocaleDateString(LOCALE, options);
}

export const money = new Intl.NumberFormat(LOCALE, {
    style: 'currency',
    currency: CURRENCY,
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
});

const longDate = new Intl.DateTimeFormat(LOCALE, {
    day: 'numeric',
    month: 'long',
    year: 'numeric'
});

/* --------------------------------------------------------------------------
   Formatting and dates
   -------------------------------------------------------------------------- */

export function toNumber(value) {
    const number = Number(value);
    return Number.isFinite(number) ? number : 0;
}

export function monthKey(date) {
    return date.getFullYear() + '-' + String(date.getMonth() + 1).padStart(2, '0');
}

export function parseIsoDate(value) {
    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(value || ''));
    if (!match) {
        return null;
    }
    const year = Number(match[1]);
    const month = Number(match[2]);
    const day = Number(match[3]);
    const date = new Date(year, month - 1, day);
    if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
        return null;
    }
    return date;
}

export function isoDay(date) {
    return date.getFullYear() + '-'
        + String(date.getMonth() + 1).padStart(2, '0') + '-'
        + String(date.getDate()).padStart(2, '0');
}

export function formatLongDate(date) {
    return longDate.format(date);
}

export function compactMoney(value) {
    if (!Number.isFinite(value) || value === 0) {
        return '€0';
    }
    return '€' + d3.format('.2~s')(value);
}

export function signedMoney(value) {
    return (value > 0 ? '+' : '') + money.format(value);
}

export function formatDate(isoDate) {
    if (!isoDate) {
        return '—';
    }
    const parts = String(isoDate).split('-');
    if (parts.length !== 3) {
        return String(isoDate);
    }
    return parts[2] + '/' + parts[1] + '/' + parts[0];
}

/* --------------------------------------------------------------------------
   Colors
   -------------------------------------------------------------------------- */

export function safeColor(color) {
    const value = String(color || '').trim();
    return /^#(?:[0-9a-f]{3}|[0-9a-f]{6})$/i.test(value) ? value : FALLBACK_COLOR;
}

/**
 * Category chips and dropdown lines use the category colour as their
 * background. The colour is used exactly when white or the app ink is
 * readable on it. For the few mid-tone colours where neither reaches
 * 4.5:1, the background is nudged towards black or white until the text
 * passes, keeping the hue recognisable.
 */
export function categoryPalette(color) {
    const base = hexToRgb(safeColor(color));
    if (!base) {
        return { background: FALLBACK_COLOR, foreground: INK };
    }
    const key = toHex(base);
    const cached = categoryPaletteCache.get(key);
    if (cached) {
        return cached;
    }

    const whiteRatio = contrastRatio(base, WHITE_RGB);
    const inkRatio = contrastRatio(base, INK_RGB);
    let palette;
    if (whiteRatio >= MIN_CONTRAST || inkRatio >= MIN_CONTRAST) {
        palette = {
            background: key,
            foreground: whiteRatio >= inkRatio ? '#FFFFFF' : INK
        };
    } else {
        const darker = nudgeToward(base, { r: 0, g: 0, b: 0 }, WHITE_RGB);
        const lighter = nudgeToward(base, WHITE_RGB, INK_RGB);
        if (darker && (!lighter || darker.steps <= lighter.steps)) {
            palette = { background: toHex(darker.color), foreground: '#FFFFFF' };
        } else if (lighter) {
            palette = { background: toHex(lighter.color), foreground: INK };
        } else {
            palette = {
                background: key,
                foreground: whiteRatio >= inkRatio ? '#FFFFFF' : INK
            };
        }
    }
    categoryPaletteCache.set(key, palette);
    return palette;
}

function nudgeToward(base, target, text) {
    for (let step = 1; step <= 50; step++) {
        const amount = step / 50;
        const color = {
            r: Math.round(base.r + (target.r - base.r) * amount),
            g: Math.round(base.g + (target.g - base.g) * amount),
            b: Math.round(base.b + (target.b - base.b) * amount)
        };
        if (contrastRatio(color, text) >= MIN_CONTRAST) {
            return { color: color, steps: step };
        }
    }
    return null;
}

function contrastRatio(first, second) {
    const a = relativeLuminance(first);
    const b = relativeLuminance(second);
    const lighter = Math.max(a, b);
    const darker = Math.min(a, b);
    return (lighter + 0.05) / (darker + 0.05);
}

function relativeLuminance(rgb) {
    return 0.2126 * linearChannel(rgb.r)
        + 0.7152 * linearChannel(rgb.g)
        + 0.0722 * linearChannel(rgb.b);
}

function toHex(rgb) {
    const part = value => Math.max(0, Math.min(255, Math.round(value)))
        .toString(16)
        .padStart(2, '0');
    return '#' + part(rgb.r) + part(rgb.g) + part(rgb.b);
}

function hexToRgb(color) {
    const value = String(color || '').trim();
    const match = /^#?([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(value);
    if (!match) {
        return null;
    }
    let hex = match[1];
    if (hex.length === 3) {
        hex = hex.split('').map(character => character + character).join('');
    }
    return {
        r: parseInt(hex.slice(0, 2), 16),
        g: parseInt(hex.slice(2, 4), 16),
        b: parseInt(hex.slice(4, 6), 16)
    };
}

function linearChannel(channel) {
    const value = channel / 255;
    return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
}

export function truncate(value, maxLength) {
    const text = String(value || '');
    return text.length > maxLength ? text.slice(0, maxLength - 1) + '…' : text;
}

export function esc(value) {
    return String(value === null || value === undefined ? '' : value)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

/* --------------------------------------------------------------------------
   Category UI helpers
   -------------------------------------------------------------------------- */

export function categoryChip(category) {
    const palette = categoryPalette(category.color);
    return '<span class="chip" style="background-color:' + palette.background
        + ';color:' + palette.foreground + ';" title="' + esc(category.name) + '">'
        + esc(category.name) + '</span>';
}

export function categoryOptions(selectedId) {
    const selected = Number(selectedId) || 0;
    const categories = [CATEGORY_NONE];
    state.categories.forEach(category => {
        if (!categories.some(known => Number(known.id) === Number(category.id))) {
            categories.push(category);
        }
    });
    if (!categories.some(category => Number(category.id) === selected)) {
        categories.push(getCategory(selected));
    }
    categories.sort((a, b) => Number(a.id) - Number(b.id));
    return categories.map(category => {
        const id = Number(category.id);
        const palette = categoryPalette(category.color);
        return '<option value="' + id + '"' + (id === selected ? ' selected' : '')
            + ' style="background-color:' + palette.background + ';color:' + palette.foreground + ';">'
            + esc(category.name) + '</option>';
    }).join('');
}

export function fillSelect($select, options) {
    const current = $select.val();
    $select.empty();
    options.forEach(option => {
        $('<option>', { value: option.value, text: option.label }).appendTo($select);
    });
    if (current !== null && current !== undefined) {
        keepSelection($select, current);
    }
}

export function keepSelection($select, value) {
    if (value === undefined || value === null) {
        return;
    }
    const found = $select.find('option').filter(function () {
        return this.value === String(value);
    });
    if (found.length) {
        $select.val(String(value));
    }
}

/* --------------------------------------------------------------------------
   Shared whitespace rule
   -------------------------------------------------------------------------- */

/** "1 transaction" / "3 transactions" without repeating the ternary in every view. */
export function plural(count, singular, pluralForm) {
    const word = Number(count) === 1 ? singular : (pluralForm || singular + 's');
    return count + ' ' + word;
}

/**
 * The value that keeps two (or more) amounts adding up to a fixed total:
 * everything except the edited position is summed and subtracted from total.
 */
export function balanceAmounts(amounts, total, editedIndex) {
    const numbers = amounts.map(value => {
        const raw = String(value === null || value === undefined ? '' : value).trim();
        if (raw === '') {
            return 0;
        }
        const number = Number(raw);
        return Number.isFinite(number) ? number : 0;
    });
    const others = numbers.reduce((sum, value) => sum + value, 0) - numbers[editedIndex];
    return Math.round((total - others) * 100) / 100;
}

/** Screen-safe x for an absolutely positioned tooltip. */
export function tooltipX(event, halfWidth) {
    const half = halfWidth === undefined ? 90 : halfWidth;
    return Math.min(Math.max(event.clientX, half), window.innerWidth - half);
}

/** Trims the ends and collapses inner whitespace runs to one space. */
export function collapseSpaces(value) {
    return String(value === null || value === undefined ? '' : value)
        .trim()
        .replace(/\s+/g, ' ');
}

/* --------------------------------------------------------------------------
   Recurring costs
   -------------------------------------------------------------------------- */

export function normalizeReccuringTitle(value) {
    return collapseSpaces(value);
}

/** A recurring entry is a cost when its expected amount is negative. */
export function isReccuringCost(cost) {
    return toNumber(cost.amount) < 0;
}

/** A recurring entry is a gain when its expected amount is positive. */
export function isReccuringGain(cost) {
    return toNumber(cost.amount) > 0;
}

/** @param view optional stats page whose exceptional-expanse preference applies. */
export function reccuringSpent(title, view) {
    const currentMonth = monthKey(new Date());
    const key = normalizeReccuringTitle(title).toLowerCase();
    return visibleTransactions(view).reduce((total, transaction) => {
        if (!transaction.bankDate || !String(transaction.bankDate).startsWith(currentMonth)) {
            return total;
        }
        if (normalizeReccuringTitle(transaction.title).toLowerCase() !== key) {
            return total;
        }
        return total + toNumber(transaction.amount);
    }, 0);
}

/* --------------------------------------------------------------------------
   Import helpers
   -------------------------------------------------------------------------- */

export function normalizeRuleText(value) {
    return collapseSpaces(value);
}

/**
 * A saved row is a duplicate when the amount (in cents), the bank date and
 * the title all match. Amounts are compared as integers so that floating
 * point noise cannot hide a duplicate. Titles are trimmed and internal
 * whitespace is collapsed because the OFX parser normalizes names that way,
 * while older ledger files may still contain repeated spaces.
 */
export function importRowKey(amount, bankDate, title) {
    if (amount === null || amount === undefined || amount === '') {
        return null;
    }
    const cents = Math.round(Number(amount) * 100);
    const day = String(bankDate || '').trim();
    const label = collapseSpaces(title);
    if (!Number.isFinite(cents) || !day || !label) {
        return null;
    }
    return cents + '|' + day + '|' + label;
}

/* --------------------------------------------------------------------------
   Modal focus
   -------------------------------------------------------------------------- */

const modalFocus = { last: null };

/** Remember the control that opened a dialog so closing can return to it. */
export function rememberModalFocus() {
    modalFocus.last = document.activeElement;
}

/** Return focus to the opener, if it is still in the document. */
export function restoreModalFocus() {
    if (modalFocus.last && document.contains(modalFocus.last)) {
        modalFocus.last.focus();
    }
    modalFocus.last = null;
}

/**
 * Keep Tab and Shift+Tab inside an open dialog. Call from a document keydown
 * handler while the dialog is visible.
 */
export function trapModalFocus(event, modalSelector) {
    if (event.key !== 'Tab') {
        return;
    }
    const root = document.querySelector(modalSelector);
    if (!root || root.hidden) {
        return;
    }
    const focusable = Array.from(root.querySelectorAll(
        'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), '
        + 'textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'))
        .filter(element => !element.closest('[hidden]') && element.offsetParent !== null);
    if (!focusable.length) {
        event.preventDefault();
        return;
    }
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    const active = document.activeElement;
    if (event.shiftKey && (active === first || !root.contains(active))) {
        event.preventDefault();
        last.focus();
    } else if (!event.shiftKey && (active === last || !root.contains(active))) {
        event.preventDefault();
        first.focus();
    }
}

/* --------------------------------------------------------------------------
   Storage
   -------------------------------------------------------------------------- */

export function readStoredState(key) {
    try {
        const raw = window.localStorage.getItem(key);
        if (!raw) {
            return null;
        }
        const value = JSON.parse(raw);
        return value && typeof value === 'object' ? value : null;
    } catch (error) {
        return null;
    }
}

export function storeState(key, value) {
    try {
        window.localStorage.setItem(key, JSON.stringify(value));
    } catch (error) {
        // Filtering still works when storage is unavailable (private mode, quota).
    }
}

/* --------------------------------------------------------------------------
   Feedback and shared DOM helpers
   -------------------------------------------------------------------------- */

export function toast(message, type) {
    const $toast = $('#toast');
    window.clearTimeout($toast.data('timer'));
    $toast
        .removeClass('success error')
        .addClass(type || '')
        .text(message);
    // Restart the transition when a toast is already visible.
    $toast.removeClass('show');
    window.requestAnimationFrame(() => $toast.addClass('show'));
    const timer = window.setTimeout(() => $toast.removeClass('show'), 4600);
    $toast.data('timer', timer);
}

export function errorDetail(xhr) {
    if (xhr && xhr.responseJSON) {
        const body = xhr.responseJSON;
        return body.detail || body.message || body.title || 'Something went wrong.';
    }
    if (xhr && xhr.status === 0) {
        return 'The server could not be reached. Is RaccoonBank still running?';
    }
    if (typeof xhr === 'string') {
        return xhr;
    }
    return (xhr && xhr.statusText) || 'Something went wrong.';
}
