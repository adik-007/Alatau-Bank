/**
 * Alatau Bank — тонкий клиент на чистом JavaScript.
 * Вся бизнес-логика, валидация, расчёты комиссий, фильтрация и аналитика
 * выполняются на стороне Java REST API.
 */

const TAB_META = {
    overview: {
        title: "Обзор",
        subtitle: "Состояние счетов, быстрый перевод и последние операции"
    },
    accounts: {
        title: "Счета",
        subtitle: "Управление банковскими счетами, лимитами и статусами"
    },
    transfers: {
        title: "Переводы",
        subtitle: "Межсчетные переводы и переводы по номеру телефона"
    },
    transactions: {
        title: "Транзакции",
        subtitle: "История операций и экспорт выписки в CSV"
    },
    analytics: {
        title: "Аналитика",
        subtitle: "Доходы, расходы, норма сбережений и динамика баланса"
    }
};

const CHART_PALETTE = [
    "#0F5C56", "#1B3B6F", "#D97706", "#B91C1C", "#0284C7", "#15803D", "#64748B"
];

const CURRENCY_SYMBOLS = {
    KZT: "₸",
    USD: "$",
    EUR: "€",
    GBP: "£"
};

const state = {
    activeTab: "overview",
    accounts: [],
    quickTransferMode: "internal",
    mainTransferMode: "internal",
    analyticsDays: 30,
    analyticsAccountId: "",
    analyticsChartMode: "cashflow",
    lastAnalyticsData: null,
    doughnutChart: null,
    lineChart: null
};

document.addEventListener("DOMContentLoaded", () => {
    bindNavigation();
    bindFormsAndActions();
    syncTopbarActions(state.activeTab);
    syncAnalyticsPeriodPills();
    loadOverviewAndAccounts();
});

/* ---------------- HTTP-клиент ---------------- */

async function apiRequest(url, options = {}) {
    const config = {
        headers: { "Content-Type": "application/json", ...(options.headers || {}) },
        ...options
    };
    const response = await fetch(url, config);
    const text = await response.text();
    let data = null;
    if (text) {
        try {
            data = JSON.parse(text);
        } catch {
            data = text;
        }
    }

    if (!response.ok) {
        const message = (data && data.message) ? data.message : `Ошибка сервера (${response.status})`;
        throw new Error(message);
    }
    setApiOnline(true);
    return data;
}

function setApiOnline(isOnline) {
    const dot = document.getElementById("apiStatusDot");
    const txt = document.getElementById("apiStatusText");
    if (!dot || !txt) return;
    dot.classList.toggle("offline", !isOnline);
    txt.textContent = isOnline ? "Сервис доступен" : "Нет связи с сервером";
}

async function withButtonLoading(button, fn) {
    if (!button) return fn();
    button.classList.add("is-loading");
    button.disabled = true;
    try {
        return await fn();
    } finally {
        button.classList.remove("is-loading");
        button.disabled = false;
    }
}

/* ---------------- Навигация и события ---------------- */

function bindNavigation() {
    document.querySelectorAll(".nav-item").forEach(btn => {
        btn.addEventListener("click", () => switchTab(btn.dataset.tab));
    });
    document.querySelectorAll("[data-goto]").forEach(btn => {
        btn.addEventListener("click", () => switchTab(btn.dataset.goto));
    });
    document.getElementById("refreshBtn").addEventListener("click", () => {
        const btn = document.getElementById("refreshBtn");
        withButtonLoading(btn, () => refreshCurrentTab());
    });
}

function syncTopbarActions(tabId) {
    const newAccountBtn = document.getElementById("topbarNewAccountBtn");
    if (newAccountBtn) {
        newAccountBtn.classList.toggle("hidden", tabId !== "accounts");
    }
}

function switchTab(tabId) {
    state.activeTab = tabId;
    document.querySelectorAll(".nav-item").forEach(btn => {
        const isActive = btn.dataset.tab === tabId;
        btn.classList.toggle("active", isActive);
        btn.setAttribute("aria-selected", String(isActive));
    });
    document.querySelectorAll(".tab-panel").forEach(panel => {
        panel.classList.toggle("active", panel.id === `tab-${tabId}`);
    });

    const meta = TAB_META[tabId] || TAB_META.overview;
    document.getElementById("pageTitle").textContent = meta.title;
    document.getElementById("pageSubtitle").textContent = meta.subtitle;
    syncTopbarActions(tabId);
    refreshCurrentTab();
}

async function refreshCurrentTab() {
    try {
        switch (state.activeTab) {
            case "overview":
                await loadOverviewAndAccounts();
                break;
            case "accounts":
                await loadAccountsOnly();
                break;
            case "transfers":
                await loadAccountsOnly();
                await requestTransferPreview("main");
                break;
            case "transactions":
                await loadAccountsOnly();
                await loadTransactionsTable();
                break;
            case "analytics":
                await loadAccountsOnly();
                await loadAnalytics();
                break;
        }
    } catch (err) {
        setApiOnline(false);
        showToast(err.message, "error");
    }
}

function bindFormsAndActions() {
    document.getElementById("topbarNewAccountBtn").addEventListener("click", () => openModal("createAccountModal"));

    document.querySelectorAll("[data-close-modal]").forEach(btn => {
        btn.addEventListener("click", () => closeModal(btn.dataset.closeModal));
    });
    document.querySelectorAll(".modal-backdrop").forEach(backdrop => {
        backdrop.addEventListener("click", (e) => {
            if (e.target === backdrop) closeModal(backdrop.id);
        });
    });

    const caType = document.getElementById("caType");
    caType.addEventListener("change", updateCreateAccountConditionalFields);
    updateCreateAccountConditionalFields();

    document.getElementById("createAccountForm").addEventListener("submit", handleCreateAccountSubmit);
    document.getElementById("cashOpForm").addEventListener("submit", handleCashOpSubmit);
    document.getElementById("ccConfirmBtn").addEventListener("click", handleConfirmCloseAccount);

    // Переключатели режима перевода (внутренний / по номеру телефона)
    document.querySelectorAll("[data-qt-mode]").forEach(btn => {
        btn.addEventListener("click", () => setTransferMode("quick", btn.dataset.qtMode));
    });
    document.querySelectorAll("[data-tr-mode]").forEach(btn => {
        btn.addEventListener("click", () => setTransferMode("main", btn.dataset.trMode));
    });

    // Быстрый перевод и основной перевод
    const qtPreviewDebounced = debounce(() => requestTransferPreview("quick"), 180);
    ["qtFrom", "qtTo", "qtPhone", "qtAmount"].forEach(id => {
        document.getElementById(id).addEventListener("input", qtPreviewDebounced);
        document.getElementById(id).addEventListener("change", qtPreviewDebounced);
    });
    document.getElementById("quickTransferForm").addEventListener("submit", (e) => handleTransferSubmit(e, "quick"));

    const trPreviewDebounced = debounce(() => requestTransferPreview("main"), 180);
    ["trFrom", "trTo", "trPhone", "trAmount"].forEach(id => {
        document.getElementById(id).addEventListener("input", trPreviewDebounced);
        document.getElementById(id).addEventListener("change", trPreviewDebounced);
    });
    document.getElementById("mainTransferForm").addEventListener("submit", (e) => handleTransferSubmit(e, "main"));

    document.getElementById("swapTransferAccountsBtn").addEventListener("click", () => {
        const fromEl = document.getElementById("trFrom");
        const toEl = document.getElementById("trTo");
        const tmp = fromEl.value;
        fromEl.value = toEl.value;
        toEl.value = tmp;
        requestTransferPreview("main");
    });

    // Фильтры транзакций
    const txSearchDebounced = debounce(loadTransactionsTable, 240);
    ["txFilterAccount", "txFilterType", "txFilterCategory"].forEach(id => {
        document.getElementById(id).addEventListener("change", loadTransactionsTable);
    });
    document.getElementById("txFilterSearch").addEventListener("input", txSearchDebounced);
    document.getElementById("txResetFiltersBtn").addEventListener("click", () => {
        document.getElementById("txFilterAccount").value = "";
        document.getElementById("txFilterType").value = "";
        document.getElementById("txFilterCategory").value = "";
        document.getElementById("txFilterSearch").value = "";
        loadTransactionsTable();
    });
    document.getElementById("txExportCsvBtn").addEventListener("click", () => {
        const query = buildTransactionQueryParams(false);
        window.location.href = `/api/transactions/export${query ? "?" + query : ""}`;
        showToast("Выгрузка выписки в CSV начата", "success");
    });

    // Аналитика и экспорт аналитики
    document.querySelectorAll(".period-pill").forEach(pill => {
        pill.addEventListener("click", () => {
            state.analyticsDays = Number(pill.dataset.days);
            syncAnalyticsPeriodPills();
            loadAnalytics();
        });
    });
    document.getElementById("analyticsAccountSelect").addEventListener("change", (e) => {
        state.analyticsAccountId = e.target.value;
        loadAnalytics();
    });
    document.getElementById("analyticsExportCsvBtn").addEventListener("click", () => {
        const params = new URLSearchParams();
        params.set("days", String(state.analyticsDays));
        if (state.analyticsAccountId) {
            params.set("accountId", state.analyticsAccountId);
        }
        window.location.href = `/api/analytics/export?${params.toString()}`;
        showToast("Выгрузка аналитического отчёта начата", "success");
    });
    document.querySelectorAll(".mode-btn").forEach(btn => {
        btn.addEventListener("click", () => {
            document.querySelectorAll(".mode-btn").forEach(b => b.classList.remove("active"));
            btn.classList.add("active");
            state.analyticsChartMode = btn.dataset.chartMode;
            if (state.lastAnalyticsData) {
                renderLineChart(state.lastAnalyticsData.balanceHistory, state.lastAnalyticsData.currency);
            }
        });
    });
}

function setTransferMode(source, mode) {
    const isExternal = mode === "external";
    if (source === "quick") {
        state.quickTransferMode = mode;
        document.querySelectorAll("[data-qt-mode]").forEach(btn => {
            const active = btn.dataset.qtMode === mode;
            btn.classList.toggle("active", active);
            btn.setAttribute("aria-selected", String(active));
        });
        document.getElementById("qtToField").classList.toggle("hidden", isExternal);
        document.getElementById("qtPhoneField").classList.toggle("hidden", !isExternal);
        document.getElementById("qtTo").required = !isExternal;
        document.getElementById("qtPhone").required = isExternal;
    } else {
        state.mainTransferMode = mode;
        document.querySelectorAll("[data-tr-mode]").forEach(btn => {
            const active = btn.dataset.trMode === mode;
            btn.classList.toggle("active", active);
            btn.setAttribute("aria-selected", String(active));
        });
        document.getElementById("trToField").classList.toggle("hidden", isExternal);
        document.getElementById("trSwapRow").classList.toggle("hidden", isExternal);
        document.getElementById("trExternalFields").classList.toggle("hidden", !isExternal);
        document.getElementById("trPrevRecipientRow").classList.toggle("hidden", !isExternal);
        document.getElementById("trTo").required = !isExternal;
        document.getElementById("trPhone").required = isExternal;
    }
    requestTransferPreview(source);
}

/* ---------------- Загрузка данных ---------------- */

async function loadOverviewAndAccounts() {
    const [accounts, analytics30, recentRes] = await Promise.all([
        apiRequest("/api/accounts"),
        apiRequest("/api/analytics?days=30"),
        apiRequest("/api/transactions?limit=5")
    ]);
    state.accounts = accounts;
    populateAccountSelects(accounts);
    renderOverviewHero(analytics30);
    renderMiniAccounts(accounts);
    renderTransactionRows("ovRecentTxBody", recentRes.transactions, false);
    renderFullAccounts(accounts);
    requestTransferPreview("quick");
}

async function loadAccountsOnly() {
    const accounts = await apiRequest("/api/accounts");
    state.accounts = accounts;
    populateAccountSelects(accounts);
    renderFullAccounts(accounts);
}

async function loadTransactionsTable() {
    const query = buildTransactionQueryParams(false);
    const data = await apiRequest(`/api/transactions${query ? "?" + query : ""}`);
    document.getElementById("txFilterCount").textContent = `Найдено операций: ${data.totalCount}`;
    renderTransactionRows("txFullBody", data.transactions, true);
}

async function loadAnalytics() {
    const params = new URLSearchParams();
    params.set("days", String(state.analyticsDays));
    if (state.analyticsAccountId) {
        params.set("accountId", state.analyticsAccountId);
    }
    const summary = await apiRequest(`/api/analytics?${params.toString()}`);
    state.lastAnalyticsData = summary;
    renderAnalytics(summary);
}

/* ---------------- Рендеринг Обзора и Счетов ---------------- */

function renderOverviewHero(summary) {
    const c = summary.currency || "KZT";
    document.getElementById("ovTotalBalance").textContent = formatMoney(summary.totalBalance, c);
    document.getElementById("ovAvailableBalance").textContent = formatMoney(summary.totalAvailableFunds, c);
    document.getElementById("ovAccountsCount").textContent =
        `Активных счетов: ${summary.activeAccountsCount} из ${summary.totalAccountsCount}`;
    document.getElementById("ovIncome30").textContent = "+" + formatMoney(summary.totalIncome, c);
    document.getElementById("ovExpense30").textContent = "−" + formatMoney(summary.totalExpenses, c);
    document.getElementById("ovSavingsRate").textContent = `${Number(summary.savingsRate).toFixed(1)}%`;
}

function renderMiniAccounts(accounts) {
    const container = document.getElementById("ovAccountsGrid");
    if (!accounts.length) {
        container.innerHTML = `<div class="card text-muted">Счетов пока нет</div>`;
        return;
    }
    container.innerHTML = accounts.map(acc => `
        <div class="mini-account-card">
            <div class="account-top-row">
                <span class="account-type-tag">${escapeHtml(acc.typeLabel)}</span>
                <span class="pill ${acc.status === "ACTIVE" ? "pill-active" : "pill-frozen"}">
                    ${escapeHtml(acc.statusLabel)}
                </span>
            </div>
            <div class="mini-balance tabular-nums">${formatMoney(acc.balance, acc.currency)}</div>
            <div class="iban-mono">${escapeHtml(formatIbanDisplay(acc.iban))}</div>
        </div>
    `).join("");
}

function renderFullAccounts(accounts) {
    const grid = document.getElementById("accountsFullGrid");
    if (!accounts.length) {
        grid.innerHTML = `<div class="card text-muted">Нет открытых счетов. Нажмите «+ Новый счёт», чтобы открыть первый счёт.</div>`;
        return;
    }

    grid.innerHTML = accounts.map(acc => {
        const isFrozen = acc.status === "FROZEN";
        const freezeAction = isFrozen ? "unfreeze" : "freeze";
        const freezeLabel = isFrozen ? "Разморозить" : "Заморозить";
        return `
        <article class="card account-card ${isFrozen ? "frozen" : ""}">
            <div class="account-top-row">
                <div>
                    <div class="account-type-tag">${escapeHtml(acc.typeLabel)}</div>
                    <div class="account-owner">${escapeHtml(acc.ownerName)}</div>
                </div>
                <span class="pill ${isFrozen ? "pill-frozen" : "pill-active"}">${escapeHtml(acc.statusLabel)}</span>
            </div>

            <div class="account-balance-block">
                <div class="account-balance-main tabular-nums">${formatMoney(acc.balance, acc.currency)}</div>
                <div class="account-available-sub tabular-nums">
                    Доступно с учётом лимитов: <strong>${formatMoney(acc.availableBalance, acc.currency)}</strong>
                </div>
            </div>

            <div class="iban-row">
                <span class="iban-mono">${escapeHtml(formatIbanDisplay(acc.iban))}</span>
                <button class="copy-iban-btn" type="button" data-copy-iban="${escapeHtml(acc.iban)}">Копировать</button>
            </div>

            <div class="conditions-box">${escapeHtml(acc.conditionsSummary)}</div>

            <div class="account-actions">
                <button class="btn btn-income btn-sm" type="button" data-cash-op="deposit" data-account-id="${escapeHtml(acc.id)}" ${isFrozen ? "disabled" : ""}>
                    + Пополнить
                </button>
                <button class="btn btn-ghost btn-sm" type="button" data-cash-op="withdraw" data-account-id="${escapeHtml(acc.id)}" ${isFrozen ? "disabled" : ""}>
                    − Снять
                </button>
                <button class="btn btn-ghost btn-sm" type="button" data-toggle-status="${freezeAction}" data-account-id="${escapeHtml(acc.id)}">
                    ${freezeLabel}
                </button>
                <button class="btn btn-danger btn-sm" type="button" data-close-account="${escapeHtml(acc.id)}">
                    Закрыть
                </button>
            </div>
        </article>
        `;
    }).join("");

    grid.querySelectorAll("[data-copy-iban]").forEach(btn => {
        btn.addEventListener("click", () => {
            navigator.clipboard?.writeText(btn.dataset.copyIban);
            showToast("IBAN скопирован в буфер обмена", "success");
        });
    });

    grid.querySelectorAll("[data-cash-op]").forEach(btn => {
        btn.addEventListener("click", () => openCashOpModal(btn.dataset.accountId, btn.dataset.cashOp));
    });

    grid.querySelectorAll("[data-toggle-status]").forEach(btn => {
        btn.addEventListener("click", () => handleToggleAccountStatus(btn, btn.dataset.accountId, btn.dataset.toggleStatus));
    });

    grid.querySelectorAll("[data-close-account]").forEach(btn => {
        btn.addEventListener("click", () => openConfirmCloseModal(btn.dataset.accountId));
    });
}

function getShortAccountType(acc) {
    switch (acc.type) {
        case "CHECKING": return "Текущий";
        case "SAVINGS": return "Накопит.";
        case "CREDIT": return "Кредитный";
        default: return acc.typeLabel || acc.type;
    }
}

function populateAccountSelects(accounts) {
    const fullOptionText = (acc) =>
        `${acc.typeLabel} · ${formatIbanShort(acc.iban)} (${formatMoney(acc.balance, acc.currency)})`;
    const compactOptionText = (acc) =>
        `${getShortAccountType(acc)} ${formatIbanShort(acc.iban)} (${formatMoney(acc.balance, acc.currency)})`;

    const fillSelect = (selectEl, includeAllLabel, preserveValue = true, formatter = fullOptionText) => {
        const previous = preserveValue ? selectEl.value : "";
        let html = includeAllLabel ? `<option value="">${includeAllLabel}</option>` : "";
        html += accounts.map(acc =>
            `<option value="${escapeHtml(acc.id)}">${escapeHtml(formatter(acc))}</option>`
        ).join("");
        selectEl.innerHTML = html;
        if (previous && [...selectEl.options].some(opt => opt.value === previous)) {
            selectEl.value = previous;
        }
    };

    const qtFrom = document.getElementById("qtFrom");
    const qtTo = document.getElementById("qtTo");
    const trFrom = document.getElementById("trFrom");
    const trTo = document.getElementById("trTo");

    fillSelect(qtFrom, null, true, compactOptionText);
    fillSelect(qtTo, null, true, compactOptionText);
    fillSelect(trFrom, null);
    fillSelect(trTo, null);
    fillSelect(document.getElementById("txFilterAccount"), "Все счета");
    fillSelect(document.getElementById("analyticsAccountSelect"), "Все счета (сводный обзор)");

    if (accounts.length >= 2) {
        if (!qtFrom.value || qtFrom.value === qtTo.value) {
            qtFrom.value = accounts[0].id;
            qtTo.value = accounts[1].id;
        }
        if (!trFrom.value || trFrom.value === trTo.value) {
            trFrom.value = accounts[0].id;
            trTo.value = accounts[1].id;
        }
    }
}

/* ---------------- Операции со счетами и переводы ---------------- */

function updateCreateAccountConditionalFields() {
    const type = document.getElementById("caType").value;
    document.getElementById("caSavingsFields").classList.toggle("hidden", type !== "SAVINGS");
    document.getElementById("caCreditFields").classList.toggle("hidden", type !== "CREDIT");
}

async function handleCreateAccountSubmit(e) {
    e.preventDefault();
    const btn = document.getElementById("caSubmitBtn");
    const type = document.getElementById("caType").value;

    const payload = {
        ownerName: document.getElementById("caOwnerName").value.trim(),
        type,
        currency: document.getElementById("caCurrency").value,
        initialDeposit: Number(document.getElementById("caInitialDeposit").value || 0)
    };
    if (type === "SAVINGS") {
        payload.interestRate = Number(document.getElementById("caInterestRate").value);
        payload.withdrawalLimit = Number(document.getElementById("caWithdrawalLimit").value);
    } else if (type === "CREDIT") {
        payload.creditLimit = Number(document.getElementById("caCreditLimit").value);
    }

    try {
        await withButtonLoading(btn, () => apiRequest("/api/accounts", {
            method: "POST",
            body: JSON.stringify(payload)
        }));
        closeModal("createAccountModal");
        showToast("Новый счёт успешно открыт", "success");
        await refreshCurrentTab();
    } catch (err) {
        showToast(err.message, "error");
    }
}

function openCashOpModal(accountId, mode) {
    const acc = state.accounts.find(a => a.id === accountId);
    if (!acc) return;

    const isDeposit = mode === "deposit";
    document.getElementById("coAccountId").value = accountId;
    document.getElementById("coMode").value = mode;
    document.getElementById("cashOpTitle").textContent =
        isDeposit ? "Пополнение счёта" : "Снятие средств";
    document.getElementById("coAccountSummary").innerHTML = `
        <strong>${escapeHtml(acc.typeLabel)}</strong> · <span class="iban-mono">${escapeHtml(acc.iban)}</span><br>
        Баланс: <strong class="tabular-nums">${formatMoney(acc.balance, acc.currency)}</strong> ·
        Доступно: <strong class="tabular-nums">${formatMoney(acc.availableBalance, acc.currency)}</strong>
    `;

    // Для пополнения выбор категории скрывается; для снятия — остаётся
    document.getElementById("coCategoryField").classList.toggle("hidden", isDeposit);
    document.getElementById("coAmountCategoryRow").classList.toggle("single-col", isDeposit);

    document.getElementById("coAmount").value = "";
    document.getElementById("coDescription").value = "";
    document.getElementById("coCategory").value = "OTHER";
    openModal("cashOpModal");
}

async function handleCashOpSubmit(e) {
    e.preventDefault();
    const accountId = document.getElementById("coAccountId").value;
    const mode = document.getElementById("coMode").value;
    const btn = document.getElementById("coSubmitBtn");

    const payload = {
        amount: Number(document.getElementById("coAmount").value),
        description: document.getElementById("coDescription").value.trim()
    };
    if (mode === "withdraw") {
        payload.category = document.getElementById("coCategory").value;
    }

    try {
        await withButtonLoading(btn, () => apiRequest(`/api/accounts/${encodeURIComponent(accountId)}/${mode}`, {
            method: "POST",
            body: JSON.stringify(payload)
        }));
        closeModal("cashOpModal");
        showToast(mode === "deposit" ? "Счёт пополнен" : "Средства сняты со счёта", "success");
        await refreshCurrentTab();
    } catch (err) {
        showToast(err.message, "error");
    }
}

async function handleToggleAccountStatus(btn, accountId, action) {
    try {
        await withButtonLoading(btn, () => apiRequest(`/api/accounts/${encodeURIComponent(accountId)}/${action}`, {
            method: "POST"
        }));
        showToast(action === "freeze" ? "Счёт заморожен" : "Счёт разморожен", "success");
        await refreshCurrentTab();
    } catch (err) {
        showToast(err.message, "error");
    }
}

function openConfirmCloseModal(accountId) {
    const acc = state.accounts.find(a => a.id === accountId);
    if (!acc) return;
    document.getElementById("ccAccountId").value = accountId;
    document.getElementById("confirmCloseText").textContent =
        `Закрыть ${acc.typeLabel.toLowerCase()} (${acc.iban})? Для закрытия остаток должен быть ${formatMoney(0, acc.currency)}.`;
    openModal("confirmCloseModal");
}

async function handleConfirmCloseAccount() {
    const accountId = document.getElementById("ccAccountId").value;
    const btn = document.getElementById("ccConfirmBtn");
    try {
        await withButtonLoading(btn, () => apiRequest(`/api/accounts/${encodeURIComponent(accountId)}`, {
            method: "DELETE"
        }));
        closeModal("confirmCloseModal");
        showToast("Счёт закрыт", "success");
        await refreshCurrentTab();
    } catch (err) {
        showToast(err.message, "error");
    }
}

async function requestTransferPreview(source) {
    const prefix = source === "quick" ? "qt" : "tr";
    const mode = source === "quick" ? state.quickTransferMode : state.mainTransferMode;
    const isExternal = mode === "external";

    const fromAccountId = document.getElementById(`${prefix}From`).value;
    const toAccountId = isExternal ? null : document.getElementById(`${prefix}To`).value;
    const recipientPhone = isExternal ? document.getElementById(`${prefix}Phone`).value.trim() : null;
    const rawAmount = document.getElementById(`${prefix}Amount`).value.trim();

    const isAmountEmpty = rawAmount === "";
    const isSameAccount = !isExternal && Boolean(fromAccountId && toAccountId && fromAccountId === toAccountId);
    const amount = isAmountEmpty ? 0 : Number(rawAmount);

    if (!fromAccountId) return;

    const endpoint = isExternal ? "/api/transfers/external/preview" : "/api/transfers/preview";
    const body = isExternal
        ? { fromAccountId, recipientPhone, amount }
        : { fromAccountId, toAccountId, amount };

    try {
        const preview = await apiRequest(endpoint, {
            method: "POST",
            body: JSON.stringify(body)
        });
        const ctx = { isAmountEmpty, isSameAccount, isExternal, recipientPhone };
        if (source === "quick") {
            renderQuickPreview(preview, ctx);
        } else {
            renderMainPreview(preview, ctx);
        }
    } catch (err) {
        showToast(err.message, "error");
    }
}

function renderQuickPreview(preview, { isAmountEmpty = false, isSameAccount = false } = {}) {
    const box = document.getElementById("qtPreviewBox");
    const valEl = document.getElementById("qtPreviewValue");
    const c = preview.currency || "KZT";

    if (isSameAccount) {
        box.classList.add("invalid");
        valEl.textContent = "Счета списания и зачисления должны отличаться";
        return;
    }
    if (isAmountEmpty) {
        box.classList.remove("invalid");
        valEl.textContent = `${Number(preview.feeRatePercent).toFixed(2)}% (${formatMoney(preview.minFee, c)}–${formatMoney(preview.maxFee, c)}) · введите сумму`;
        return;
    }
    if (preview.valid) {
        box.classList.remove("invalid");
        valEl.textContent = `${formatMoney(preview.fee, c)} · Итого ${formatMoney(preview.totalDebit, c)}`;
    } else {
        box.classList.add("invalid");
        valEl.textContent = preview.message;
    }
}

function renderMainPreview(preview, { isAmountEmpty = false, isSameAccount = false, isExternal = false, recipientPhone = "" } = {}) {
    const c = preview.currency || "KZT";
    document.getElementById("trPrevAccountType").textContent = preview.fromAccountTypeLabel || "—";
    document.getElementById("trPrevRate").textContent =
        `${Number(preview.feeRatePercent || 0).toFixed(2)}% (${formatMoney(preview.minFee, c)} – ${formatMoney(preview.maxFee, c)})`;
    document.getElementById("trPrevAfter").textContent = formatMoney(preview.availableAfter, c);

    if (isExternal) {
        document.getElementById("trPrevRecipient").textContent = recipientPhone || "—";
    }

    const amountEl = document.getElementById("trPrevAmount");
    const feeEl = document.getElementById("trPrevFee");
    const totalEl = document.getElementById("trPrevTotal");
    const badge = document.getElementById("trPreviewBadge");
    const statusBox = document.getElementById("trPreviewStatusBox");

    if (isSameAccount) {
        amountEl.textContent = isAmountEmpty ? "—" : formatMoney(preview.amount, c);
        feeEl.textContent = isAmountEmpty ? "—" : formatMoney(preview.fee, c);
        totalEl.textContent = isAmountEmpty ? "—" : formatMoney(preview.totalDebit, c);
        feeEl.classList.toggle("text-expense", !isAmountEmpty && Number(preview.fee) > 0);
        badge.className = "pill pill-withdrawal";
        badge.textContent = "Требует внимания";
        statusBox.className = "preview-status-box error";
        statusBox.textContent = "Счёт списания и счёт зачисления должны отличаться";
        return;
    }

    if (isAmountEmpty) {
        amountEl.textContent = "—";
        feeEl.textContent = "—";
        totalEl.textContent = "—";
        feeEl.classList.remove("text-expense");
        badge.className = "pill pill-neutral";
        badge.textContent = "Ожидание";
        statusBox.className = "preview-status-box";
        statusBox.textContent = isExternal
            ? "Укажите номер телефона и сумму перевода для расчёта комиссии."
            : "Введите сумму перевода для расчёта комиссии и проверки условий.";
        return;
    }

    amountEl.textContent = formatMoney(preview.amount, c);
    feeEl.textContent = formatMoney(preview.fee, c);
    totalEl.textContent = formatMoney(preview.totalDebit, c);
    feeEl.classList.toggle("text-expense", Number(preview.fee) > 0);
    statusBox.textContent = preview.message;

    if (preview.valid) {
        badge.className = "pill pill-active";
        badge.textContent = "Готово к отправке";
        statusBox.className = "preview-status-box ok";
    } else {
        badge.className = "pill pill-withdrawal";
        badge.textContent = "Требует внимания";
        statusBox.className = "preview-status-box error";
    }
}

async function handleTransferSubmit(e, source) {
    e.preventDefault();
    const prefix = source === "quick" ? "qt" : "tr";
    const mode = source === "quick" ? state.quickTransferMode : state.mainTransferMode;
    const isExternal = mode === "external";
    const btn = document.getElementById(`${prefix}SubmitBtn`);

    const endpoint = isExternal ? "/api/transfers/external" : "/api/transfers";
    const payload = {
        fromAccountId: document.getElementById(`${prefix}From`).value,
        amount: Number(document.getElementById(`${prefix}Amount`).value),
        description: document.getElementById(`${prefix}Description`).value.trim()
    };

    if (isExternal) {
        payload.recipientPhone = document.getElementById(`${prefix}Phone`).value.trim();
        if (source === "main") {
            payload.recipientName = document.getElementById("trRecipientName").value.trim();
        }
    } else {
        payload.toAccountId = document.getElementById(`${prefix}To`).value;
    }

    try {
        const result = await withButtonLoading(btn, () => apiRequest(endpoint, {
            method: "POST",
            body: JSON.stringify(payload)
        }));
        document.getElementById(`${prefix}Amount`).value = "";
        document.getElementById(`${prefix}Description`).value = "";
        if (isExternal) {
            document.getElementById(`${prefix}Phone`).value = "";
            if (source === "main") {
                document.getElementById("trRecipientName").value = "";
            }
        }
        showToast(
            `Перевод ${formatMoney(result.transaction.amount, result.transaction.currency)} выполнен (комиссия ${formatMoney(result.transaction.fee, result.transaction.currency)})`,
            "success"
        );
        await refreshCurrentTab();
    } catch (err) {
        showToast(err.message, "error");
    }
}

/* ---------------- Таблица транзакций ---------------- */

function buildTransactionQueryParams(includeLimit) {
    const params = new URLSearchParams();
    const accountId = document.getElementById("txFilterAccount").value;
    const type = document.getElementById("txFilterType").value;
    const category = document.getElementById("txFilterCategory").value;
    const search = document.getElementById("txFilterSearch").value.trim();

    if (accountId) params.set("accountId", accountId);
    if (type) params.set("type", type);
    if (category) params.set("category", category);
    if (search) params.set("search", search);
    if (includeLimit) params.set("limit", "5");
    return params.toString();
}

function renderTransactionRows(tbodyId, transactions, showFeeColumn) {
    const tbody = document.getElementById(tbodyId);
    const colSpan = showFeeColumn ? 7 : 6;
    if (!transactions || !transactions.length) {
        tbody.innerHTML = `<tr><td colspan="${colSpan}" class="empty-row">Операций по выбранным критериям не найдено</td></tr>`;
        return;
    }

    tbody.innerHTML = transactions.map(tx => {
        let pillClass = "pill-transfer";
        let amountClass = "";
        let sign = "";
        if (tx.type === "DEPOSIT") {
            pillClass = "pill-deposit";
            amountClass = "text-income";
            sign = "+";
        } else if (tx.type === "WITHDRAWAL") {
            pillClass = "pill-withdrawal";
            amountClass = "text-expense";
            sign = "−";
        } else if (tx.type === "EXTERNAL_TRANSFER") {
            pillClass = "pill-external";
            amountClass = "text-expense";
            sign = "−";
        }

        const routeText = formatTxRoute(tx);
        const feeCell = showFeeColumn
            ? `<td class="text-right tabular-nums text-muted">${Number(tx.fee) > 0 ? formatMoney(tx.fee, tx.currency) : "—"}</td>`
            : "";

        return `
        <tr>
            <td class="tabular-nums">${escapeHtml(formatDateTime(tx.timestamp))}</td>
            <td><span class="pill ${pillClass}">${escapeHtml(tx.typeLabel)}</span></td>
            <td>${escapeHtml(tx.categoryLabel)}</td>
            <td>${escapeHtml(tx.description)}</td>
            <td class="tx-route">${escapeHtml(routeText)}</td>
            ${feeCell}
            <td class="text-right tabular-nums ${amountClass}"><strong>${sign}${formatMoney(tx.amount, tx.currency)}</strong></td>
        </tr>
        `;
    }).join("");
}

function formatTxRoute(tx) {
    const fromPart = tx.fromAccountTypeLabel ? `${tx.fromAccountTypeLabel} (${formatIbanShort(tx.fromAccountIban)})` : null;
    if (tx.type === "EXTERNAL_TRANSFER") {
        const phone = tx.recipientPhone || "Внешний получатель";
        const recipient = tx.recipientName ? `${tx.recipientName} · ${phone}` : phone;
        return fromPart ? `${fromPart} → ${recipient}` : recipient;
    }
    const toPart = tx.toAccountTypeLabel ? `${tx.toAccountTypeLabel} (${formatIbanShort(tx.toAccountIban)})` : null;
    if (fromPart && toPart) return `${fromPart} → ${toPart}`;
    return fromPart || toPart || "—";
}

/* ---------------- Аналитика и Chart.js ---------------- */

function syncAnalyticsPeriodPills() {
    document.querySelectorAll(".period-pill").forEach(pill => {
        const isActive = Number(pill.dataset.days) === state.analyticsDays;
        pill.classList.toggle("active", isActive);
        pill.setAttribute("aria-pressed", String(isActive));
    });
}

function renderAnalytics(summary) {
    const c = summary.currency || "KZT";
    document.getElementById("anTotalBalance").textContent = formatMoney(summary.totalBalance, c);
    document.getElementById("anAvailableSub").textContent = `Доступно: ${formatMoney(summary.totalAvailableFunds, c)}`;
    document.getElementById("anIncome").textContent = "+" + formatMoney(summary.totalIncome, c);
    document.getElementById("anTxCountSub").textContent = `Операций за период: ${summary.transactionsCount}`;
    document.getElementById("anExpenses").textContent = "−" + formatMoney(summary.totalExpenses, c);
    document.getElementById("anFeesSub").textContent = `Включая комиссии: ${formatMoney(summary.totalFees, c)}`;
    document.getElementById("anSavingsRate").textContent = `${Number(summary.savingsRate).toFixed(1)}%`;
    const flowSign = Number(summary.netCashFlow) >= 0 ? "+" : "";
    document.getElementById("anNetFlowSub").textContent = `Чистый поток: ${flowSign}${formatMoney(summary.netCashFlow, c)}`;

    renderCategoryLegend(summary.categoryBreakdown, c);
    renderDoughnutChart(summary.categoryBreakdown, c);
    renderLineChart(summary.balanceHistory, c);
}

function renderCategoryLegend(items, currency) {
    const container = document.getElementById("categoryLegendList");
    if (!items || !items.length) {
        container.innerHTML = `<div class="text-muted">За выбранный период расходов не зафиксировано</div>`;
        return;
    }
    container.innerHTML = items.map((item, idx) => `
        <div class="legend-item">
            <div class="legend-left">
                <span class="legend-dot" style="background:${CHART_PALETTE[idx % CHART_PALETTE.length]}"></span>
                <span>${escapeHtml(item.label)}</span>
            </div>
            <div class="legend-right tabular-nums">
                <strong>${formatMoney(item.amount, currency)}</strong>
                <span>${Number(item.percentage).toFixed(1)}%</span>
            </div>
        </div>
    `).join("");
}

function renderDoughnutChart(items, currency) {
    if (typeof Chart === "undefined") return;
    const canvas = document.getElementById("categoryDoughnutChart");
    if (state.doughnutChart) {
        state.doughnutChart.destroy();
    }

    const hasData = items && items.length > 0;
    const labels = hasData ? items.map(i => i.label) : ["Нет расходов"];
    const values = hasData ? items.map(i => Number(i.amount)) : [1];
    const colors = hasData
        ? items.map((_, idx) => CHART_PALETTE[idx % CHART_PALETTE.length])
        : ["#E2E6EC"];

    state.doughnutChart = new Chart(canvas, {
        type: "doughnut",
        data: {
            labels,
            datasets: [{
                data: values,
                backgroundColor: colors,
                borderColor: "#FFFFFF",
                borderWidth: 3,
                hoverOffset: 4
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            cutout: "68%",
            plugins: {
                legend: { display: false },
                tooltip: {
                    enabled: hasData,
                    backgroundColor: "#14181F",
                    titleColor: "#FFFFFF",
                    bodyColor: "#F4F5F7",
                    callbacks: {
                        label: (ctx) => `${ctx.label}: ${formatMoney(ctx.raw, currency)}`
                    }
                }
            }
        }
    });
}

function renderLineChart(history, currency) {
    if (typeof Chart === "undefined") return;
    const canvas = document.getElementById("cashflowLineChart");
    if (state.lineChart) {
        state.lineChart.destroy();
    }

    const sym = getCurrencySymbol(currency);
    const labels = history.map(pt => pt.label);
    const datasets = state.analyticsChartMode === "balance"
        ? [{
            label: "Баланс на конец дня",
            data: history.map(pt => Number(pt.balance)),
            borderColor: "#1B3B6F",
            backgroundColor: "rgba(27, 59, 111, 0.09)",
            fill: true,
            tension: 0.28,
            pointRadius: 2
        }]
        : [
            {
                label: "Доходы",
                data: history.map(pt => Number(pt.income)),
                borderColor: "#15803D",
                backgroundColor: "rgba(21, 128, 61, 0.08)",
                fill: true,
                tension: 0.28,
                pointRadius: 2
            },
            {
                label: "Расходы",
                data: history.map(pt => Number(pt.expense)),
                borderColor: "#B91C1C",
                backgroundColor: "rgba(185, 28, 28, 0.07)",
                fill: true,
                tension: 0.28,
                pointRadius: 2
            }
        ];

    state.lineChart = new Chart(canvas, {
        type: "line",
        data: { labels, datasets },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            interaction: { mode: "index", intersect: false },
            plugins: {
                legend: {
                    labels: { color: "#5B6472", boxWidth: 12, font: { size: 12 } }
                },
                tooltip: {
                    backgroundColor: "#14181F",
                    titleColor: "#FFFFFF",
                    bodyColor: "#F4F5F7",
                    callbacks: {
                        label: (ctx) => `${ctx.dataset.label}: ${formatMoney(ctx.raw, currency)}`
                    }
                }
            },
            scales: {
                x: {
                    grid: { color: "#F1F3F6" },
                    ticks: { color: "#5B6472", maxTicksLimit: 10, font: { size: 11 } }
                },
                y: {
                    grid: { color: "#EAECF0" },
                    ticks: {
                        color: "#5B6472",
                        font: { size: 11 },
                        callback: (value) => `${new Intl.NumberFormat("ru-RU").format(value)}\u00A0${sym}`
                    }
                }
            }
        }
    });
}

/* ---------------- Модалки, тосты и форматирование ---------------- */

function openModal(id) {
    const el = document.getElementById(id);
    if (!el) return;
    el.classList.add("open");
    el.setAttribute("aria-hidden", "false");
}

function closeModal(id) {
    const el = document.getElementById(id);
    if (!el) return;
    el.classList.remove("open");
    el.setAttribute("aria-hidden", "true");
}

function showToast(message, type = "info") {
    const container = document.getElementById("toastContainer");
    const toast = document.createElement("div");
    toast.className = `toast ${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => {
        toast.remove();
    }, 4200);
}

function getCurrencySymbol(currency = "KZT") {
    const code = (currency || "KZT").toUpperCase();
    return CURRENCY_SYMBOLS[code] || code;
}

function formatMoney(value, currency = "KZT") {
    const num = Number(value ?? 0);
    const safeNum = Number.isFinite(num) ? num : 0;
    const formatted = new Intl.NumberFormat("ru-RU", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    }).format(safeNum);
    return `${formatted}\u00A0${getCurrencySymbol(currency)}`;
}

function formatIbanDisplay(iban) {
    if (!iban) return "—";
    return iban.replace(/(.{4})/g, "$1 ").trim();
}

function formatIbanShort(iban) {
    if (!iban) return "—";
    return iban.length > 8 ? `••${iban.slice(-4)}` : iban;
}

function formatDateTime(isoString) {
    if (!isoString) return "—";
    const date = new Date(isoString);
    if (Number.isNaN(date.getTime())) return isoString;
    return date.toLocaleString("ru-RU", {
        day: "2-digit",
        month: "2-digit",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit"
    });
}

function escapeHtml(str) {
    if (str === null || str === undefined) return "";
    return String(str)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function debounce(fn, waitMs) {
    let timer = null;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), waitMs);
    };
}
