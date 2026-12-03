/* ==========================================================================
   RaccoonBank - exceptional expanse toggle

   Category 8888 (Exceptional expanse) is excluded from the statistics by
   default. Overview, Spending and Recurring each keep their own opt-in flag,
   persisted in localStorage under one key.
   ========================================================================== */

import { state, EXCEPTIONAL_VIEWS } from './state.js';
import { STORAGE_KEYS, readStoredState, storeState } from './utils.js';

function toggleSelector(view) {
    return '#' + view + '-exceptional';
}

/** Reflects the stored preference in the checkbox of every stats page. */
export function syncExceptionalToggles() {
    EXCEPTIONAL_VIEWS.forEach(view => {
        $(toggleSelector(view)).prop('checked', Boolean(state.exceptionalIncluded[view]));
    });
}

export function restoreExceptionalFilters() {
    const stored = readStoredState(STORAGE_KEYS.exceptionalExpanse);
    EXCEPTIONAL_VIEWS.forEach(view => {
        state.exceptionalIncluded[view] = Boolean(stored && stored[view]);
    });
    syncExceptionalToggles();
}

export function saveExceptionalFilters() {
    const saved = {};
    EXCEPTIONAL_VIEWS.forEach(view => {
        saved[view] = Boolean(state.exceptionalIncluded[view]);
    });
    storeState(STORAGE_KEYS.exceptionalExpanse, saved);
}

/** Wires one page's toggle; checked means category 8888 is included. */
export function bindExceptionalToggle(view, selector, onChange) {
    $(selector).on('change', function () {
        state.exceptionalIncluded[view] = this.checked;
        saveExceptionalFilters();
        onChange();
    });
}
