/* ==========================================================================
   RaccoonBank - shared application state and selectors
   Views read and mutate the single state object. The API actions at the
   bottom are the only place in the frontend that load server data.
   ========================================================================== */

export const CATEGORY_NONE = Object.freeze({
    id: 0,
    name: 'Uncategorized',
    color: '#C7C0B2'
});
/** Reserved category for exceptional expanses (see Category.java on the server). */
export const CATEGORY_EXCEPTIONAL = Object.freeze({
    id: 8888,
    name: 'Exceptional expanse',
    color: '#B9422C'
});
/** Pages that show statistics and therefore filter category 8888. */
export const EXCEPTIONAL_VIEWS = Object.freeze(['home', 'spending', 'reccuring']);
export const FALLBACK_COLOR = '#A8A29E';

export const state = {
    categories: [],
    categoryById: new Map(),
    transactions: [],
    importFileName: '',
    importOriginalCount: 0,
    importWarnings: [],
    saving: false,
    cashflowMonths: 24,
    cashflowResizeTimer: null,
    spendingRange: 'month',
    spendingMonth: null,
    spendingYear: null,
    spendingSelection: null,
    spendingCategories: new Set(),
    spendingGrouped: false,
    spendingEarningsHidden: false,
    chartGrouped: true,
    chartCurrentYear: true,
    transactionSort: { key: 'date', direction: 'desc' },
    transactionSelection: new Set(),
    transactionVisible: [],
    transactionFilterTimer: null,
    filtersRestored: { spending: false, transactions: false },
    /** Per-page preference: true means category 8888 is included in the figures. */
    exceptionalIncluded: { home: false, spending: false, reccuring: false },
    reccuringCosts: [],
    editingReccuring: null,
    plannedSpending: [],
    spendingData: null,
    spendingResizeTimer: null
};

/* --------------------------------------------------------------------------
   Derived selectors
   -------------------------------------------------------------------------- */

export function categoryKey(categoryId, grouped) {
    const id = Number(categoryId) || 0;
    if (!grouped || id === 0) {
        return id;
    }
    return categoryGroupId(id);
}

/** The group a category belongs to, or 0 when it has no group. */
export function categoryGroupId(categoryId) {
    const id = Number(categoryId) || 0;
    if (id === 0) {
        return 0;
    }
    const category = state.categoryById.get(id);
    return category ? (Number(category.groupId) || 0) : 0;
}

export function groupCategory(groupId) {
    const id = Number(groupId) || 0;
    if (id === 0) {
        return CATEGORY_NONE;
    }
    const members = state.categories.filter(category => Number(category.groupId) === id);
    if (!members.length) {
        return { id: id, name: 'Group #' + id, color: FALLBACK_COLOR };
    }
    const root = members.find(category => Number(category.subId) === 0);
    if (root) {
        return root;
    }
    return {
        id: id,
        name: members[0].groupName || members[0].name,
        color: members[0].color
    };
}

export function adminGroups() {
    const groups = new Map();
    state.categories.forEach(category => {
        const groupId = Number(category.groupId) || 0;
        if (groupId === 0) {
            return;
        }
        const group = groups.get(groupId)
            || { id: groupId, name: category.groupName || category.name, root: '' };
        if (Number(category.subId) === 0) {
            group.root = category.name;
        }
        groups.set(groupId, group);
    });
    const list = Array.from(groups.values());
    list.forEach(group => {
        const shared = list.filter(other => other.name === group.name).length > 1;
        group.label = shared && group.root && group.root !== group.name
            ? group.name + ' · ' + group.root
            : group.name;
    });
    return list.sort((a, b) => a.label.localeCompare(b.label, 'en', { sensitivity: 'base' }));
}

export function getCategory(categoryId) {
    const id = Number(categoryId) || 0;
    if (id === 0) {
        return CATEGORY_NONE;
    }
    const category = state.categoryById.get(id);
    if (category) {
        return category;
    }
    return { id: id, name: 'Category #' + id, color: FALLBACK_COLOR };
}

/* --------------------------------------------------------------------------
   Exceptional expanse selectors

   Category 8888 is hidden by default because temporary gains made to pay for
   an exceptional expanse make the normal statistics misleading. Each stats
   page has its own opt-in toggle, stored separately in localStorage.
   -------------------------------------------------------------------------- */

export function isExceptional(transaction) {
    return Number(transaction && transaction.categoryId) === CATEGORY_EXCEPTIONAL.id;
}

/** Ledger rows used by a stats page (all rows when that page opted in). */
export function visibleTransactions(view) {
    const transactions = Array.isArray(state.transactions) ? state.transactions : [];
    if (!view || state.exceptionalIncluded[view]) {
        return transactions;
    }
    return transactions.filter(transaction => !isExceptional(transaction));
}

/** Recurring entries used by a stats page. */
export function visibleReccuringCosts(view) {
    const costs = Array.isArray(state.reccuringCosts) ? state.reccuringCosts : [];
    if (!view || state.exceptionalIncluded[view]) {
        return costs;
    }
    return costs.filter(cost => Number(cost && cost.categoryId) !== CATEGORY_EXCEPTIONAL.id);
}

/* --------------------------------------------------------------------------
   API actions
   -------------------------------------------------------------------------- */

function setCategories(list) {
    state.categories = Array.isArray(list) ? list : [];
    if (!state.categories.some(category => Number(category.id) === CATEGORY_EXCEPTIONAL.id)) {
        state.categories.push(CATEGORY_EXCEPTIONAL);
    }
    state.categoryById = new Map(state.categories.map(category => [Number(category.id), category]));
    state.categoryById.set(CATEGORY_NONE.id, CATEGORY_NONE);
    state.categoryById.set(CATEGORY_EXCEPTIONAL.id, CATEGORY_EXCEPTIONAL);
}

export async function refreshTransactions() {
    state.transactions = await $.getJSON('/api/transactions');
}

export async function loadLedger() {
    const results = await Promise.all([
        $.getJSON('/api/categories'),
        $.getJSON('/api/transactions'),
        $.getJSON('/api/reccuring-costs'),
        $.getJSON('/api/planned-spending')
    ]);
    setCategories(results[0]);
    state.transactions = Array.isArray(results[1]) ? results[1] : [];
    state.reccuringCosts = Array.isArray(results[2]) ? results[2] : [];
    state.plannedSpending = Array.isArray(results[3]) ? results[3] : [];
}

export async function refreshReccuring() {
    const costs = await $.getJSON('/api/reccuring-costs');
    state.reccuringCosts = Array.isArray(costs) ? costs : [];
}

export async function refreshPlannedSpending() {
    const items = await $.getJSON('/api/planned-spending');
    state.plannedSpending = Array.isArray(items) ? items : [];
}

