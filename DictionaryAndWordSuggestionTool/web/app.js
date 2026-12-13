(() => {
  "use strict";

  const state = {
    stage: "cover", // "cover" | "studio"
    activeView: "lookup",
    currentEntry: null,
    activePosFilter: "ALL",
    browseLetter: "ALL",
    browsePage: 1,
    browseTotalPages: 1,
    suggestAbort: null,
    suggestTimer: null,
    suggestItems: [],
    suggestIndex: -1,
    pendingRemoveWord: null,
  };

  // DOM References
  const el = {
    frontCoverView: document.getElementById("front-cover-view"),
    studioView: document.getElementById("studio-view"),
    coverStatWords: document.getElementById("cover-stat-words"),
    coverStatMeanings: document.getElementById("cover-stat-meanings"),
    coverHistoryCount: document.getElementById("cover-history-count"),
    btnBackCover: document.getElementById("btn-back-cover"),

    statWords: document.getElementById("stat-words"),
    statMeanings: document.getElementById("stat-meanings"),
    statTotalSearches: document.getElementById("stat-total-searches"),
    statUserAdded: document.getElementById("stat-user-added"),

    btnRandom: document.getElementById("btn-random"),
    btnOpenAdd: document.getElementById("btn-open-add"),

    searchForm: document.getElementById("search-form"),
    searchInput: document.getElementById("search-input"),
    btnClearSearch: document.getElementById("btn-clear-search"),
    trieDropdown: document.getElementById("trie-dropdown"),
    trieList: document.getElementById("trie-list"),
    trieStatusLabel: document.getElementById("trie-status-label"),

    tabLookup: document.getElementById("tab-lookup"),
    tabBrowse: document.getElementById("tab-browse"),
    notebookSheet: document.getElementById("notebook-sheet"),
    viewLookup: document.getElementById("view-lookup"),
    viewBrowse: document.getElementById("view-browse"),

    lookupWelcome: document.getElementById("lookup-welcome"),
    definitionStage: document.getElementById("definition-stage"),

    azTabsStrip: document.getElementById("az-tabs-strip"),
    browseMetaPill: document.getElementById("browse-meta-pill"),
    browseCardsGrid: document.getElementById("browse-cards-grid"),
    btnPrevPage: document.getElementById("btn-prev-page"),
    btnNextPage: document.getElementById("btn-next-page"),
    pageIndicatorText: document.getElementById("page-indicator-text"),
    pageJumpForm: document.getElementById("page-jump-form"),
    pageJumpInput: document.getElementById("page-jump-input"),

    historyReceiptSlip: document.getElementById("history-receipt-slip"),
    historyList: document.getElementById("history-list"),
    btnClearHistory: document.getElementById("btn-clear-history"),

    addModalBackdrop: document.getElementById("add-modal-backdrop"),
    btnCloseAdd: document.getElementById("btn-close-add"),
    btnCancelAdd: document.getElementById("btn-cancel-add"),
    addWordForm: document.getElementById("add-word-form"),
    inputWord: document.getElementById("input-word"),
    inputPos: document.getElementById("input-pos"),
    posQuickPills: document.getElementById("pos-quick-pills"),
    inputMeaning: document.getElementById("input-meaning"),
    inputSynonyms: document.getElementById("input-synonyms"),
    inputAntonyms: document.getElementById("input-antonyms"),
    inputExample: document.getElementById("input-example"),
    addFormError: document.getElementById("add-form-error"),
    btnSubmitAdd: document.getElementById("btn-submit-add"),

    removeModalBackdrop: document.getElementById("remove-modal-backdrop"),
    removeTargetWord: document.getElementById("remove-target-word"),
    btnCloseRemove: document.getElementById("btn-close-remove"),
    btnCancelRemove: document.getElementById("btn-cancel-remove"),
    btnConfirmRemove: document.getElementById("btn-confirm-remove"),
    removeFormError: document.getElementById("remove-form-error"),

    toastContainer: document.getElementById("toast-container"),
  };

  // =========================================================
  // UTILITIES & SAFETY
  // =========================================================
  function escapeHtml(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function formatNumber(num) {
    return Number(num || 0).toLocaleString("en-US");
  }

  function posClass(pos) {
    const lower = String(pos || "").trim().toLowerCase();
    if (lower === "noun") return "noun";
    if (lower === "verb") return "verb";
    if (lower === "adjective" || lower === "adj") return "adjective";
    if (lower === "adverb" || lower === "adv") return "adverb";
    return "other";
  }

  function posIconSvg(pos) {
    const kind = posClass(pos);
    switch (kind) {
      case "noun":
        return '<svg class="pos-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 4.5A2.5 2.5 0 0 1 6.5 2H16v15H6.5A2.5 2.5 0 0 0 4 19.5V4.5z"/><path d="M4 17V4.5"/></svg>';
      case "verb":
        return '<svg class="pos-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M11 2L4 11h6l-1 7 7-9h-6l1-7z"/></svg>';
      case "adjective":
        return '<svg class="pos-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M10 2l2.3 4.8 5.2.7-3.8 3.6.9 5.2L10 13.8 5.4 16.3l.9-5.2L2.5 7.5l5.2-.7L10 2z"/></svg>';
      case "adverb":
        return '<svg class="pos-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 10h11M11 5l5 5-5 5M3 6h5M3 14h5"/></svg>';
      default:
        return '<svg class="pos-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 3h10v15l-5-3.5L5 18V3z"/></svg>';
    }
  }

  function triggerSheetFlip() {
    el.notebookSheet.classList.remove("sheet-flip");
    void el.notebookSheet.offsetWidth;
    el.notebookSheet.classList.add("sheet-flip");
  }

  function triggerDeckShuffle() {
    el.definitionStage.classList.remove("shuffle-anim");
    void el.definitionStage.offsetWidth;
    el.definitionStage.classList.add("shuffle-anim");
  }

  function showToast(message, variant = "default") {
    const toast = document.createElement("div");
    toast.className = "paper-toast" + (variant === "success" ? " toast-success" : variant === "danger" ? " toast-danger" : "");
    toast.textContent = message;
    el.toastContainer.appendChild(toast);
    setTimeout(() => {
      toast.remove();
    }, 3400);
  }

  async function apiJson(url, options = {}) {
    const res = await fetch(url, options);
    const data = await res.json().catch(() => ({}));
    return { ok: res.ok, status: res.status, data };
  }

  // =========================================================
  // STAGE TRANSITIONS (FRONT COVER <-> STUDIO WORKSPACE)
  // =========================================================
  function enterStudio(mode = "lookup", { focusSearch = false, highlightHistory = false } = {}) {
    state.stage = "studio";
    el.frontCoverView.classList.add("hidden");
    el.studioView.classList.remove("hidden");
    switchView(mode, { animate: true });
    window.scrollTo({ top: 0, behavior: "smooth" });

    if (focusSearch) {
      setTimeout(() => el.searchInput.focus(), 80);
    }
    if (highlightHistory) {
      el.historyReceiptSlip.classList.remove("slip-highlight");
      void el.historyReceiptSlip.offsetWidth;
      el.historyReceiptSlip.classList.add("slip-highlight");
    }
  }

  function returnToCover() {
    state.stage = "cover";
    hideTrieDropdown();
    el.studioView.classList.add("hidden");
    el.frontCoverView.classList.remove("hidden");
    window.scrollTo({ top: 0, behavior: "smooth" });
    loadStats();
    loadHistory();
  }

  // =========================================================
  // STATS & SEARCH HISTORY
  // =========================================================
  function applyStats(stats) {
    if (!stats) return;
    if (typeof stats.wordCount === "number") {
      const formatted = formatNumber(stats.wordCount);
      el.statWords.textContent = formatted;
      el.coverStatWords.textContent = formatted;
    }
    if (typeof stats.senseCount === "number") {
      const formatted = formatNumber(stats.senseCount);
      el.statMeanings.textContent = formatted;
      el.coverStatMeanings.textContent = formatted;
    }
    if (typeof stats.totalSearches === "number") {
      el.statTotalSearches.textContent = `${formatNumber(stats.totalSearches)} total`;
    }
    if (typeof stats.userAddedCount === "number") {
      el.statUserAdded.textContent = `${formatNumber(stats.userAddedCount)} added`;
    }
  }

  async function loadStats() {
    const { ok, data } = await apiJson("/api/stats");
    if (ok) applyStats(data);
  }

  async function loadHistory() {
    const { ok, data } = await apiJson("/api/history");
    if (!ok) return;
    const history = data.history || [];
    if (typeof data.totalSearches === "number") {
      el.statTotalSearches.textContent = `${formatNumber(data.totalSearches)} total`;
    }
    el.coverHistoryCount.textContent = `${history.length} saved`;
    renderHistory(history);
  }

  function renderHistory(items) {
    if (!items.length) {
      el.historyList.innerHTML = '<li class="history-empty">No recent searches yet.</li>';
      return;
    }
    el.historyList.innerHTML = items
      .map((word, index) => {
        const safe = escapeHtml(word);
        return `
          <li>
            <button type="button" class="history-item-btn" data-history-word="${safe}">
              <span>${safe}</span>
              <span class="history-idx">#${index + 1}</span>
            </button>
          </li>
        `;
      })
      .join("");
  }

  async function clearSearchHistory() {
    const { ok, data } = await apiJson("/api/history", { method: "DELETE" });
    if (!ok) {
      showToast(data.error || "Could not clear search history.", "danger");
      return;
    }
    const items = data.history || [];
    renderHistory(items);
    el.coverHistoryCount.textContent = `${items.length} saved`;
    if (typeof data.totalSearches === "number") {
      el.statTotalSearches.textContent = `${formatNumber(data.totalSearches)} total`;
    }
    showToast("Search history slip cleared.", "success");
  }

  // =========================================================
  // VIEW SWITCHING INSIDE STUDIO (LOOKUP <-> A-Z BINDER)
  // =========================================================
  function switchView(viewName, { animate = true } = {}) {
    state.activeView = viewName;
    const isLookup = viewName === "lookup";
    el.tabLookup.classList.toggle("active", isLookup);
    el.tabBrowse.classList.toggle("active", !isLookup);
    el.viewLookup.classList.toggle("hidden", !isLookup);
    el.viewBrowse.classList.toggle("hidden", isLookup);

    if (animate) triggerSheetFlip();

    if (!isLookup && el.browseCardsGrid.children.length === 0) {
      loadBrowse(state.browseLetter, state.browsePage);
    }
  }

  // =========================================================
  // LIVE TRIE PREFIX AUTOCOMPLETE
  // =========================================================
  function hideTrieDropdown() {
    el.trieDropdown.classList.add("hidden");
    el.searchInput.setAttribute("aria-expanded", "false");
    state.suggestIndex = -1;
  }

  function renderTrieSuggestions(prefix, suggestions) {
    state.suggestItems = suggestions;
    state.suggestIndex = -1;

    if (!prefix.trim()) {
      hideTrieDropdown();
      return;
    }

    if (!suggestions.length) {
      el.trieStatusLabel.textContent = "No Trie prefix matches";
      el.trieList.innerHTML = '<li class="trie-empty">No dictionary words start with "' + escapeHtml(prefix) + '".</li>';
      el.trieDropdown.classList.remove("hidden");
      el.searchInput.setAttribute("aria-expanded", "true");
      return;
    }

    el.trieStatusLabel.textContent = `${suggestions.length} live Trie match${suggestions.length === 1 ? "" : "es"}`;
    const normalizedPrefix = prefix.trim().replace(/_/g, " ").toLowerCase();

    el.trieList.innerHTML = suggestions
      .map((word, idx) => {
        const lower = word.toLowerCase();
        let labelHtml = escapeHtml(word);
        if (lower.startsWith(normalizedPrefix)) {
          const head = escapeHtml(word.slice(0, normalizedPrefix.length));
          const tail = escapeHtml(word.slice(normalizedPrefix.length));
          labelHtml = `<span class="trie-prefix-match">${head}</span>${tail}`;
        }
        return `
          <li class="trie-item" role="option" data-suggest-word="${escapeHtml(word)}" data-idx="${idx}">
            <span>${labelHtml}</span>
            <span class="trie-item-arrow">OPEN &rarr;</span>
          </li>
        `;
      })
      .join("");

    el.trieDropdown.classList.remove("hidden");
    el.searchInput.setAttribute("aria-expanded", "true");
  }

  function updateTrieHighlight() {
    const items = el.trieList.querySelectorAll(".trie-item");
    items.forEach((node, idx) => {
      const active = idx === state.suggestIndex;
      node.classList.toggle("highlighted", active);
      if (active) {
        node.scrollIntoView({ block: "nearest" });
      }
    });
  }

  function scheduleSuggest(prefix) {
    if (state.suggestTimer) clearTimeout(state.suggestTimer);
    if (state.suggestAbort) state.suggestAbort.abort();

    const trimmed = prefix.trim();
    el.btnClearSearch.classList.toggle("hidden", prefix.length === 0);

    if (!trimmed) {
      state.suggestItems = [];
      hideTrieDropdown();
      return;
    }

    state.suggestTimer = setTimeout(async () => {
      const controller = new AbortController();
      state.suggestAbort = controller;
      try {
        const res = await fetch(`/api/suggest?prefix=${encodeURIComponent(trimmed)}`, {
          signal: controller.signal,
        });
        const data = await res.json();
        if (el.searchInput.value.trim() === trimmed) {
          renderTrieSuggestions(trimmed, data.suggestions || []);
        }
      } catch (err) {
        if (err.name !== "AbortError") {
          hideTrieDropdown();
        }
      }
    }, 65);
  }

  // =========================================================
  // WORD SEARCH & DEFINITION COLLAGE RENDERING
  // =========================================================
  async function lookupWord(word, { track = true, updateInput = true } = {}) {
    const cleaned = String(word || "").trim();
    if (!cleaned) {
      showToast("Type a word to search first.", "danger");
      el.searchInput.focus();
      return;
    }

    hideTrieDropdown();
    if (updateInput) {
      el.searchInput.value = cleaned;
      el.btnClearSearch.classList.toggle("hidden", cleaned.length === 0);
    }

    if (state.stage !== "studio") {
      enterStudio("lookup");
    } else {
      switchView("lookup", { animate: true });
    }

    const trackParam = track ? "" : "&track=false";
    const { ok, status, data } = await apiJson(
      `/api/search?word=${encodeURIComponent(cleaned)}${trackParam}`
    );

    if (ok && data.found) {
      state.currentEntry = data;
      state.activePosFilter = "ALL";
      renderDefinitionCard(data);
      if (track) {
        loadHistory();
        loadStats();
      }
    } else if (status === 404) {
      state.currentEntry = null;
      renderNotFoundCard(cleaned, data.suggestions || []);
    } else {
      showToast(data.error || "Lookup failed.", "danger");
    }
  }

  async function fetchRandomWord() {
    hideTrieDropdown();
    if (state.stage !== "studio") {
      enterStudio("lookup");
    } else {
      switchView("lookup", { animate: true });
    }

    const { ok, data } = await apiJson("/api/random");
    if (!ok) {
      showToast(data.error || "Could not load random word.", "danger");
      return;
    }

    state.currentEntry = data;
    state.activePosFilter = "ALL";
    el.searchInput.value = data.word || "";
    el.btnClearSearch.classList.remove("hidden");
    renderDefinitionCard(data);
    triggerDeckShuffle();
  }

  function renderDefinitionCard(entry) {
    el.lookupWelcome.classList.add("hidden");
    el.definitionStage.classList.remove("hidden");

    const senses = entry.senses || [];
    const posCounts = new Map();
    senses.forEach((sense) => {
      const pos = (sense.partOfSpeech || "Other").trim() || "Other";
      posCounts.set(pos, (posCounts.get(pos) || 0) + 1);
    });

    const posBadgesHtml = Array.from(posCounts.keys())
      .map((pos) => {
        const cls = posClass(pos);
        return `<span class="pos-tape-tag pos-${cls}">${posIconSvg(pos)}<span>${escapeHtml(pos)}</span></span>`;
      })
      .join("");

    let filterBarHtml = "";
    if (posCounts.size > 1) {
      const allBtn = `<button type="button" class="pos-filter-btn ${state.activePosFilter === "ALL" ? "active" : ""}" data-pos-filter="ALL">All (${senses.length})</button>`;
      const posBtns = Array.from(posCounts.entries())
        .map(([pos, count]) => {
          const active = state.activePosFilter === pos ? "active" : "";
          return `<button type="button" class="pos-filter-btn ${active}" data-pos-filter="${escapeHtml(pos)}">${escapeHtml(pos)} (${count})</button>`;
        })
        .join("");
      filterBarHtml = `
        <div class="pos-filter-bar" role="group" aria-label="Filter meanings by part of speech">
          <span class="pos-filter-label">Filter senses:</span>
          ${allBtn}
          ${posBtns}
        </div>
      `;
    }

    const filteredSenses = senses
      .map((sense, idx) => ({ sense, originalNum: idx + 1 }))
      .filter(({ sense }) => {
        if (state.activePosFilter === "ALL") return true;
        const pos = (sense.partOfSpeech || "Other").trim() || "Other";
        return pos === state.activePosFilter;
      });

    const sensesHtml = filteredSenses
      .map(({ sense, originalNum }, visIdx) => {
        const pos = (sense.partOfSpeech || "").trim();
        const posTag = pos
          ? `<span class="pos-tape-tag pos-${posClass(pos)}">${posIconSvg(pos)}<span>${escapeHtml(pos)}</span></span>`
          : "";

        const meaning = (sense.meaning || "").trim() || "Definition unavailable.";
        const synonyms = sense.synonyms || [];
        const antonyms = sense.antonyms || [];
        const examples = sense.examples || [];

        const synHtml = synonyms.length
          ? `<div class="relation-row">
               <span class="relation-label">Synonyms:</span>
               ${synonyms
                 .map((s) => `<button type="button" class="tag-btn tag-synonym" data-jump-word="${escapeHtml(s)}">${escapeHtml(s)}</button>`)
                 .join("")}
             </div>`
          : "";

        const antHtml = antonyms.length
          ? `<div class="relation-row">
               <span class="relation-label">Antonyms:</span>
               ${antonyms
                 .map((a) => `<button type="button" class="tag-btn tag-antonym" data-jump-word="${escapeHtml(a)}">${escapeHtml(a)}</button>`)
                 .join("")}
             </div>`
          : "";

        const exHtml = examples.length
          ? `<div class="examples-sticky-note">
               <span class="sticky-pin-dot" aria-hidden="true"></span>
               <span class="sticky-note-title">Usage Example${examples.length > 1 ? "s" : ""}:</span>
               <ul class="examples-list">
                 ${examples.map((ex) => `<li>&ldquo;${escapeHtml(ex)}&rdquo;</li>`).join("")}
               </ul>
             </div>`
          : "";

        const delayMs = Math.min(visIdx * 24, 240);
        return `
          <article class="sense-entry" style="animation-delay: ${delayMs}ms;">
            <span class="sense-number-stamp">${String(originalNum).padStart(2, "0")}</span>
            <div class="sense-header-line">
              ${posTag}
            </div>
            <p class="sense-meaning-text">${escapeHtml(meaning)}</p>
            <div class="sense-relations-grid">
              ${synHtml}
              ${antHtml}
              ${exHtml}
            </div>
          </article>
        `;
      })
      .join("");

    const meaningLabel = `${senses.length} meaning${senses.length === 1 ? "" : "s"}`;

    el.definitionStage.innerHTML = `
      <div class="word-banner-card">
        <div class="tape-strip tape-mustard word-banner-tape-l" aria-hidden="true"></div>
        <div class="tape-strip tape-terracotta word-banner-tape-r" aria-hidden="true"></div>
        <div class="word-banner-top">
          <div class="word-title-group">
            <h2 class="word-cutout-title">${escapeHtml(entry.word)}</h2>
            <div class="word-pos-tape-row">
              ${posBadgesHtml}
              <span class="sense-total-chip">${escapeHtml(meaningLabel)}</span>
            </div>
          </div>
          <div class="word-banner-actions">
            <button type="button" class="btn-tactile btn-crimson btn-sm" id="btn-remove-current" data-remove-word="${escapeHtml(entry.word)}">
              <svg class="btn-doodle-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"/>
              </svg>
              <span>Remove Word</span>
            </button>
          </div>
        </div>
      </div>

      ${filterBarHtml}

      <div class="lined-senses-sheet">
        ${sensesHtml || '<p class="sense-meaning-text">No meanings recorded for this entry.</p>'}
      </div>
    `;
  }

  function renderNotFoundCard(word, suggestions) {
    el.lookupWelcome.classList.add("hidden");
    el.definitionStage.classList.remove("hidden");

    const suggestionBlock = suggestions.length
      ? `<div class="quick-stickers-block" style="margin-top: 14px;">
           <span class="hand-label">Closest Trie matches:</span>
           <div class="sticker-row">
             ${suggestions
               .map((s) => `<button type="button" class="word-sticker sticker-mustard" data-jump-word="${escapeHtml(s)}">${escapeHtml(s)}</button>`)
               .join("")}
           </div>
         </div>`
      : "";

    el.definitionStage.innerHTML = `
      <div class="not-found-card">
        <span class="not-found-stamp">NOT IN DICTIONARY</span>
        <h2 class="not-found-title">Couldn&rsquo;t find &ldquo;${escapeHtml(word)}&rdquo;</h2>
        <p style="margin: 0; color: var(--ink-muted);">
          Checked the live Java HashMap across all loaded WordNet and custom entries.
        </p>
        ${suggestionBlock}
        <div class="not-found-actions">
          <button type="button" class="btn-tactile btn-green" id="btn-add-missing" data-prefill-word="${escapeHtml(word)}">
            + Craft &ldquo;${escapeHtml(word)}&rdquo; as a New Word
          </button>
          <button type="button" class="btn-tactile btn-terracotta" id="btn-notfound-random">
            Try a Random Word
          </button>
        </div>
      </div>
    `;
  }

  // =========================================================
  // A-Z BINDER ALPHABETICAL BROWSER
  // =========================================================
  function buildAzTabs() {
    const letters = ["ALL", ..."ABCDEFGHIJKLMNOPQRSTUVWXYZ".split("")];
    el.azTabsStrip.innerHTML = letters
      .map((ltr) => {
        const active = ltr === state.browseLetter ? "active" : "";
        return `<button type="button" class="az-tab ${active}" role="tab" aria-selected="${ltr === state.browseLetter}" data-letter="${ltr}">${ltr}</button>`;
      })
      .join("");
  }

  async function loadBrowse(letter = "ALL", page = 1) {
    state.browseLetter = letter;
    state.browsePage = page;

    el.azTabsStrip.querySelectorAll(".az-tab").forEach((btn) => {
      const isActive = btn.dataset.letter === letter;
      btn.classList.toggle("active", isActive);
      btn.setAttribute("aria-selected", String(isActive));
    });

    el.browseMetaPill.textContent = "Loading TreeMap...";

    const { ok, data } = await apiJson(
      `/api/browse?letter=${encodeURIComponent(letter)}&page=${encodeURIComponent(page)}`
    );

    if (!ok) {
      el.browseMetaPill.textContent = "Error loading index";
      showToast(data.error || "Failed to load A-Z index.", "danger");
      return;
    }

    state.browsePage = data.page;
    state.browseTotalPages = Math.max(1, data.totalPages || 1);

    const totalWords = data.totalWords || 0;
    const items = data.items || [];
    const startNum = totalWords === 0 ? 0 : (data.page - 1) * data.pageSize + 1;
    const endNum = totalWords === 0 ? 0 : startNum + items.length - 1;
    const scopeLabel = data.letter === "ALL" ? "All A–Z" : `Letter ${data.letter}`;

    el.browseMetaPill.textContent =
      totalWords === 0
        ? `${scopeLabel} • 0 words`
        : `${scopeLabel} • ${formatNumber(startNum)}–${formatNumber(endNum)} of ${formatNumber(totalWords)}`;

    el.pageIndicatorText.textContent =
      data.totalPages === 0
        ? "Page 0 of 0"
        : `Page ${formatNumber(data.page)} of ${formatNumber(data.totalPages)}`;

    el.pageJumpInput.max = String(Math.max(1, data.totalPages));
    el.pageJumpInput.value = "";

    el.btnPrevPage.disabled = data.page <= 1 || data.totalPages === 0;
    el.btnNextPage.disabled = data.page >= data.totalPages || data.totalPages === 0;

    if (!items.length) {
      el.browseCardsGrid.innerHTML = `<div class="not-found-card" style="grid-column: 1 / -1;"><p style="margin:0;">No entries starting with ${escapeHtml(data.letter)}.</p></div>`;
      return;
    }

    el.browseCardsGrid.innerHTML = items
      .map((item, idx) => {
        const dots = (item.partsOfSpeech || [])
          .slice(0, 4)
          .map((pos) => `<span class="pos-dot dot-${posClass(pos)}" title="${escapeHtml(pos)}"></span>`)
          .join("");
        const count = item.senseCount || 0;
        const delayMs = Math.min(idx * 10, 220);
        return `
          <button type="button" class="browse-word-card" style="animation-delay: ${delayMs}ms;" data-browse-word="${escapeHtml(item.word)}">
            <span class="browse-card-word">${escapeHtml(item.word)}</span>
            <div class="browse-card-meta">
              <span class="browse-card-senses">${count} sense${count === 1 ? "" : "s"}</span>
              <span class="browse-pos-dots">${dots}</span>
            </div>
          </button>
        `;
      })
      .join("");
  }

  // =========================================================
  // ADD WORD & REMOVE WORD WORKSHOPS
  // =========================================================
  function openAddModal(prefillWord = "") {
    el.addWordForm.reset();
    el.addFormError.classList.add("hidden");
    el.addFormError.textContent = "";
    el.posQuickPills.querySelectorAll(".pos-pill").forEach((b) => b.classList.remove("selected"));
    if (prefillWord) {
      el.inputWord.value = prefillWord;
    }
    el.addModalBackdrop.classList.remove("hidden");
    setTimeout(() => {
      if (prefillWord) {
        el.inputMeaning.focus();
      } else {
        el.inputWord.focus();
      }
    }, 30);
  }

  function closeAddModal() {
    el.addModalBackdrop.classList.add("hidden");
  }

  async function submitAddWord(event) {
    event.preventDefault();
    el.addFormError.classList.add("hidden");

    const word = el.inputWord.value.trim();
    const partOfSpeech = el.inputPos.value.trim();
    const meaning = el.inputMeaning.value.trim();
    const synonyms = el.inputSynonyms.value.trim();
    const antonyms = el.inputAntonyms.value.trim();
    const example = el.inputExample.value.trim();

    if (!word) {
      el.addFormError.textContent = "Please enter a word.";
      el.addFormError.classList.remove("hidden");
      el.inputWord.focus();
      return;
    }
    if (!meaning) {
      el.addFormError.textContent = "A meaning is required.";
      el.addFormError.classList.remove("hidden");
      el.inputMeaning.focus();
      return;
    }

    el.btnSubmitAdd.disabled = true;
    const { ok, data } = await apiJson("/api/words", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        word,
        partOfSpeech,
        meaning,
        synonyms,
        antonyms,
        example,
      }),
    });
    el.btnSubmitAdd.disabled = false;

    if (!ok) {
      el.addFormError.textContent = data.error || "Could not add word.";
      el.addFormError.classList.remove("hidden");
      return;
    }

    closeAddModal();
    if (data.stats) applyStats(data.stats);
    showToast(`Added "${data.entry.word}" to live dictionary & user_words.csv!`, "success");

    state.currentEntry = data.entry;
    state.activePosFilter = "ALL";
    el.searchInput.value = data.entry.word;
    el.btnClearSearch.classList.remove("hidden");

    if (state.stage !== "studio") {
      enterStudio("lookup");
    } else {
      switchView("lookup", { animate: true });
    }
    renderDefinitionCard(data.entry);

    if (el.browseCardsGrid.children.length > 0) {
      loadBrowse(state.browseLetter, state.browsePage);
    }
  }

  function openRemoveModal(word) {
    state.pendingRemoveWord = word;
    el.removeTargetWord.textContent = word;
    el.removeFormError.classList.add("hidden");
    el.removeFormError.textContent = "";
    el.removeModalBackdrop.classList.remove("hidden");
    el.btnCancelRemove.focus();
  }

  function closeRemoveModal() {
    el.removeModalBackdrop.classList.add("hidden");
    state.pendingRemoveWord = null;
  }

  async function confirmRemoveWord() {
    if (!state.pendingRemoveWord) return;
    const word = state.pendingRemoveWord;
    el.btnConfirmRemove.disabled = true;

    const { ok, data } = await apiJson(`/api/words?word=${encodeURIComponent(word)}`, {
      method: "DELETE",
    });
    el.btnConfirmRemove.disabled = false;

    if (!ok) {
      el.removeFormError.textContent = data.error || "Could not remove word.";
      el.removeFormError.classList.remove("hidden");
      return;
    }

    closeRemoveModal();
    if (data.stats) applyStats(data.stats);
    showToast(`Removed "${word}" (recorded in data/user_words.csv).`, "danger");

    state.currentEntry = null;
    el.definitionStage.classList.add("hidden");
    el.definitionStage.innerHTML = "";
    el.lookupWelcome.classList.remove("hidden");
    if (el.searchInput.value.trim().toLowerCase() === word.trim().toLowerCase()) {
      el.searchInput.value = "";
      el.btnClearSearch.classList.add("hidden");
    }

    if (el.browseCardsGrid.children.length > 0) {
      loadBrowse(state.browseLetter, state.browsePage);
    }
  }

  // =========================================================
  // EVENT LISTENERS
  // =========================================================
  function bindEvents() {
    // Front Cover Choice Cards
    el.frontCoverView.addEventListener("click", (e) => {
      const card = e.target.closest("[data-action]");
      if (!card) return;
      const action = card.dataset.action;

      if (action === "search") {
        enterStudio("lookup", { focusSearch: true });
      } else if (action === "browse") {
        enterStudio("browse");
      } else if (action === "add") {
        openAddModal();
      } else if (action === "random") {
        fetchRandomWord();
      } else if (action === "history") {
        enterStudio("lookup", { highlightHistory: true });
      }
    });

    // Back to Front Cover button
    el.btnBackCover.addEventListener("click", returnToCover);

    // Search Form & Live Trie Suggestions
    el.searchInput.addEventListener("input", (e) => {
      scheduleSuggest(e.target.value);
    });

    el.searchInput.addEventListener("keydown", (e) => {
      const dropdownOpen = !el.trieDropdown.classList.contains("hidden");
      if (!dropdownOpen || !state.suggestItems.length) {
        if (e.key === "Escape") hideTrieDropdown();
        return;
      }

      if (e.key === "ArrowDown") {
        e.preventDefault();
        state.suggestIndex = (state.suggestIndex + 1) % state.suggestItems.length;
        updateTrieHighlight();
      } else if (e.key === "ArrowUp") {
        e.preventDefault();
        state.suggestIndex =
          state.suggestIndex <= 0 ? state.suggestItems.length - 1 : state.suggestIndex - 1;
        updateTrieHighlight();
      } else if (e.key === "Enter" && state.suggestIndex >= 0) {
        e.preventDefault();
        lookupWord(state.suggestItems[state.suggestIndex]);
      } else if (e.key === "Escape") {
        hideTrieDropdown();
      }
    });

    el.searchForm.addEventListener("submit", (e) => {
      e.preventDefault();
      lookupWord(el.searchInput.value);
    });

    el.btnClearSearch.addEventListener("click", () => {
      el.searchInput.value = "";
      el.btnClearSearch.classList.add("hidden");
      state.suggestItems = [];
      hideTrieDropdown();
      el.searchInput.focus();
    });

    el.trieList.addEventListener("click", (e) => {
      const item = e.target.closest("[data-suggest-word]");
      if (item) {
        lookupWord(item.dataset.suggestWord);
      }
    });

    document.addEventListener("click", (e) => {
      if (!e.target.closest(".search-card-wrapper")) {
        hideTrieDropdown();
      }
    });

    // Studio Header Actions
    el.btnRandom.addEventListener("click", fetchRandomWord);
    el.btnOpenAdd.addEventListener("click", () => openAddModal());

    // Workspace Binder Tabs
    el.tabLookup.addEventListener("click", () => switchView("lookup"));
    el.tabBrowse.addEventListener("click", () => switchView("browse"));

    // Welcome Sticker Chips
    el.lookupWelcome.addEventListener("click", (e) => {
      const sticker = e.target.closest("[data-word]");
      if (sticker) {
        lookupWord(sticker.dataset.word);
      }
    });

    // Delegated clicks inside Definition Stage
    el.definitionStage.addEventListener("click", (e) => {
      const jumpBtn = e.target.closest("[data-jump-word]");
      if (jumpBtn) {
        lookupWord(jumpBtn.dataset.jumpWord);
        return;
      }

      const filterBtn = e.target.closest("[data-pos-filter]");
      if (filterBtn && state.currentEntry) {
        state.activePosFilter = filterBtn.dataset.posFilter;
        renderDefinitionCard(state.currentEntry);
        return;
      }

      const removeBtn = e.target.closest("[data-remove-word]");
      if (removeBtn) {
        openRemoveModal(removeBtn.dataset.removeWord);
        return;
      }

      const addMissingBtn = e.target.closest("[data-prefill-word]");
      if (addMissingBtn) {
        openAddModal(addMissingBtn.dataset.prefillWord);
        return;
      }

      if (e.target.closest("#btn-notfound-random")) {
        fetchRandomWord();
      }
    });

    // A-Z Browse Tabs & Cards
    el.azTabsStrip.addEventListener("click", (e) => {
      const tab = e.target.closest("[data-letter]");
      if (tab) {
        loadBrowse(tab.dataset.letter, 1);
      }
    });

    el.browseCardsGrid.addEventListener("click", (e) => {
      const card = e.target.closest("[data-browse-word]");
      if (card) {
        lookupWord(card.dataset.browseWord);
      }
    });

    el.btnPrevPage.addEventListener("click", () => {
      if (state.browsePage > 1) {
        loadBrowse(state.browseLetter, state.browsePage - 1);
      }
    });

    el.btnNextPage.addEventListener("click", () => {
      if (state.browsePage < state.browseTotalPages) {
        loadBrowse(state.browseLetter, state.browsePage + 1);
      }
    });

    el.pageJumpForm.addEventListener("submit", (e) => {
      e.preventDefault();
      const target = parseInt(el.pageJumpInput.value, 10);
      if (!Number.isNaN(target) && target >= 1) {
        const clamped = Math.min(target, state.browseTotalPages);
        loadBrowse(state.browseLetter, clamped);
      }
    });

    // History Receipt Slip
    el.historyList.addEventListener("click", (e) => {
      const btn = e.target.closest("[data-history-word]");
      if (btn) {
        lookupWord(btn.dataset.historyWord, { track: false });
      }
    });

    el.btnClearHistory.addEventListener("click", clearSearchHistory);

    // Add Word Modal
    el.btnCloseAdd.addEventListener("click", closeAddModal);
    el.btnCancelAdd.addEventListener("click", closeAddModal);
    el.addModalBackdrop.addEventListener("click", (e) => {
      if (e.target === el.addModalBackdrop) closeAddModal();
    });
    el.addWordForm.addEventListener("submit", submitAddWord);

    el.posQuickPills.addEventListener("click", (e) => {
      const pill = e.target.closest("[data-pos]");
      if (!pill) return;
      el.posQuickPills.querySelectorAll(".pos-pill").forEach((b) => b.classList.remove("selected"));
      pill.classList.add("selected");
      el.inputPos.value = pill.dataset.pos;
    });

    // Remove Word Modal
    el.btnCloseRemove.addEventListener("click", closeRemoveModal);
    el.btnCancelRemove.addEventListener("click", closeRemoveModal);
    el.removeModalBackdrop.addEventListener("click", (e) => {
      if (e.target === el.removeModalBackdrop) closeRemoveModal();
    });
    el.btnConfirmRemove.addEventListener("click", confirmRemoveWord);

    // Global Keyboard Shortcuts
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") {
        if (!el.addModalBackdrop.classList.contains("hidden")) closeAddModal();
        if (!el.removeModalBackdrop.classList.contains("hidden")) closeRemoveModal();
        hideTrieDropdown();
        return;
      }
      if (e.key === "/" && state.stage === "studio" && !e.metaKey && !e.ctrlKey && !e.altKey) {
        const tag = document.activeElement?.tagName;
        if (tag !== "INPUT" && tag !== "TEXTAREA") {
          e.preventDefault();
          el.searchInput.focus();
        }
      }
    });
  }

  // =========================================================
  // BOOTSTRAP
  // =========================================================
  async function init() {
    buildAzTabs();
    bindEvents();
    await Promise.all([loadStats(), loadHistory()]);
  }

  init();
})();
