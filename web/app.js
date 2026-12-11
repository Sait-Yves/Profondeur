const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => Array.from(document.querySelectorAll(selector));

const viewWelcome = $("#view-welcome");
const viewRun = $("#view-run");
const viewEndgame = $("#view-endgame");
const startForm = $("#start-form");
const toast = $("#toast");
const wakeupOverlay = $("#wakeup-overlay");

let gameState = null;
let selectedCard = null;
let selectedTarget = 0;
let activeDeckTab = "deck";
let toastTimer = null;
let requestInFlight = false;
let showingNewGameModal = false;

const DIFFICULTY_LABELS = {
  1: "Éclaireur",
  2: "Explorateur",
  3: "Survivant"
};

const RARITY_LABELS = {
  common: "Commune",
  uncommon: "Non-Commune",
  rare: "Rare",
  curse: "Malédiction"
};

const KIND_META = {
  attack: { label: "Attaque", icon: "swords", colorClass: "text-tertiary" },
  aoe: { label: "Zone", icon: "flare", colorClass: "text-primary" },
  defense: { label: "Défense", icon: "shield", colorClass: "text-secondary" },
  skill: { label: "Pouvoir", icon: "auto_fix_high", colorClass: "text-emerald" },
  curse: { label: "Malédiction", icon: "skull", colorClass: "text-curse" }
};

const EVENT_THEME = {
  encounter: {
    pillClass: "pill-primary",
    icon: "storefront",
    colorClass: "text-primary",
    art: "/assets/event_goblin_merchant.jpg"
  },
  trap: {
    pillClass: "pill-error",
    icon: "warning",
    colorClass: "text-tertiary",
    art: "/assets/dungeon_arena_bg.jpg"
  },
  blessing: {
    pillClass: "pill-emerald",
    icon: "auto_awesome",
    colorClass: "text-emerald",
    art: "/assets/campfire_scene.jpg"
  },
  curse: {
    pillClass: "pill-curse",
    icon: "skull",
    colorClass: "text-curse",
    art: "/assets/dungeon_arena_bg.jpg"
  }
};

function configurePortfolioLinks() {
  const params = new URLSearchParams(window.location.search);
  const customUrl = params.get("portfolio");
  if (customUrl && /^https?:\/\//i.test(customUrl)) {
    const topLink = $("#portfolio-link-top");
    const endLink = $("#portfolio-link-endgame");
    if (topLink) topLink.href = customUrl;
    if (endLink) endLink.href = customUrl;
  }
}

async function request(path, payload) {
  const options = payload === undefined
    ? { credentials: "same-origin", headers: { Accept: "application/json" } }
    : {
        method: "POST",
        credentials: "same-origin",
        headers: { "Content-Type": "application/json", Accept: "application/json" },
        body: JSON.stringify(payload)
      };
  const response = await fetch(path, options);
  const raw = await response.text();
  let body = {};
  if (raw) {
    try {
      body = JSON.parse(raw);
    } catch {
      throw new Error("Le serveur démarre ou a renvoyé une réponse inattendue. Réessayez dans un instant.");
    }
  }
  if (!response.ok) throw new Error(body.error || "La requête n’a pas abouti.");
  return body;
}

function showError(message) {
  toast.textContent = message;
  toast.classList.add("visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.remove("visible"), 4000);
}

function setText(selector, value) {
  const el = $(selector);
  if (el) el.textContent = value;
}

function createIcon(name, extraClass = "") {
  const span = document.createElement("span");
  span.className = `material-symbols-outlined${extraClass ? " " + extraClass : ""}`;
  span.setAttribute("aria-hidden", "true");
  span.textContent = name;
  return span;
}

function parseCardInfo(card) {
  let raw = (card.name || "Carte").trim();
  const upgraded = Boolean(card.upgraded) || raw.startsWith("[+] ");
  if (raw.startsWith("[+] ")) raw = raw.slice(4).trim();
  raw = raw.replace(/^La carte\s+/i, "").replace(/\s+qui a un coût de\s+\d+\s*$/i, "").trim();

  let title = raw;
  let description = "";
  const openIdx = raw.indexOf("(");
  const closeIdx = raw.lastIndexOf(")");
  if (openIdx > 0 && closeIdx > openIdx) {
    title = raw.slice(0, openIdx).trim();
    description = raw.slice(openIdx + 1, closeIdx).trim();
  }
  if (title.length > 0) {
    title = title.charAt(0).toUpperCase() + title.slice(1);
  }
  if (upgraded && !title.endsWith("+")) {
    title += "+";
  }
  if (!description) {
    description = card.playable ? "Carte de combat." : "Injouable. Encombre votre main.";
  } else {
    description = description.charAt(0).toUpperCase() + description.slice(1);
    if (!/[.!?]$/.test(description)) description += ".";
  }

  const kindKey = card.cardKind || (card.playable ? "attack" : "curse");
  const meta = KIND_META[kindKey] || KIND_META.attack;
  const rarity = card.rarity || (card.playable ? "common" : "curse");
  return { title, description, upgraded, kindKey, meta, rarity };
}

function selectDifficulty(level) {
  const value = String(level);
  $("#difficulty").value = value;
  $$(".diff-card").forEach((card) => {
    const active = card.dataset.difficulty === value;
    card.classList.toggle("is-selected", active);
    card.setAttribute("aria-pressed", active ? "true" : "false");
  });
}

function render(state) {
  gameState = state;
  selectedCard = null;
  if (!state.enemies || selectedTarget >= state.enemies.length) {
    selectedTarget = 0;
  }

  const isTitle = state.phase === "title";
  const isEndgame = state.phase === "victory" || state.phase === "gameOver";
  const showWelcome = isTitle || showingNewGameModal;

  viewWelcome.classList.toggle("hidden", !showWelcome);
  viewEndgame.classList.toggle("hidden", showWelcome || !isEndgame);
  viewRun.classList.toggle("hidden", showWelcome || isEndgame);
  $("#cancel-start").classList.toggle("hidden", isTitle || !showingNewGameModal);

  if (showWelcome) {
    return;
  }

  if (isEndgame) {
    renderEndgame(state);
    return;
  }

  renderTopHud(state);
  renderHeroSidebar(state);
  renderJournal(state.journal || []);

  $("#scene-combat").classList.toggle("hidden", state.phase !== "combat");
  $("#scene-event").classList.toggle("hidden", state.phase !== "event");
  $("#scene-rest").classList.toggle("hidden", state.phase !== "rest");
  $("#scene-reward").classList.toggle("hidden", state.phase !== "reward");

  if (state.phase === "combat") {
    renderCombat(state);
  } else if (state.phase === "event") {
    renderEvent(state);
  } else if (state.phase === "rest") {
    renderRest(state);
  } else if (state.phase === "reward") {
    renderReward(state);
  }

  if (!$("#modal-deck").classList.contains("hidden")) {
    renderDeckModal();
  }
}

function renderTopHud(state) {
  const diffName = DIFFICULTY_LABELS[state.difficulty] || "Explorateur";
  setText("#hud-subtitle", `${diffName} · Expédition en cours`);
  setText("#room-counter", `SALLE ${state.room} / ${state.roomCount}`);

  const iconsEl = $("#room-strip-icons");
  const rooms = Array.isArray(state.rooms) ? state.rooms : [];
  const roomIcons = {
    combat: { icon: "swords", label: "Combat" },
    event: { icon: "help", label: "Événement" },
    rest: { icon: "local_fire_department", label: "Feu de camp" },
    boss: { icon: "skull", label: "Boss final" }
  };

  // Keep strip compact if many rooms by showing a smart window + boss
  let displayRooms = rooms;
  if (rooms.length > 12) {
    const currentIdx = Math.max(0, (state.room || 1) - 1);
    const start = Math.max(0, Math.min(currentIdx - 4, rooms.length - 10));
    const slice = rooms.slice(start, start + 9);
    const last = rooms[rooms.length - 1];
    displayRooms = slice.some((r) => r.index === last.index) ? slice : [...slice, last];
  }

  iconsEl.replaceChildren(...displayRooms.map((room) => {
    const info = roomIcons[room.type] || roomIcons.combat;
    const node = document.createElement("span");
    node.className = "room-node"
      + (room.status === "done" ? " is-done" : "")
      + (room.status === "current" ? " is-current" : "")
      + (room.type === "boss" && room.status !== "current" ? " is-boss" : "");
    node.title = `Salle ${room.index} : ${info.label}`;
    node.append(createIcon(info.icon, room.status === "current" ? "icon-xs" : "icon-sm"));
    return node;
  }));
}

function renderHeroSidebar(state) {
  const hero = state.hero;
  if (!hero) return;
  const diffName = DIFFICULTY_LABELS[state.difficulty] || "Explorateur";
  setText("#hero-name-display", hero.name);
  setText("#hero-difficulty-display", diffName);
  setText("#health-value", `${hero.hp} / ${hero.maxHp}`);
  $("#health-bar").style.width = `${hero.maxHp ? Math.max(0, Math.min(100, (hero.hp / hero.maxHp) * 100)) : 0}%`;

  const maxE = hero.maxEnergy || 3;
  setText("#energy-value", `${hero.energy} / ${maxE}`);
  setText("#coin-value", hero.coins);
  setText("#strength-value", hero.strength > 0 ? `+${hero.strength}` : `${hero.strength}`);
  setText("#block-value", hero.block);
  $("#stat-coins-box").classList.toggle("is-highlighted", state.phase === "rest");

  setText("#deck-size", hero.deckSize);
  setText("#discard-size", hero.discardSize);
  setText("#exile-size", hero.exileSize ?? 0);

  const effects = [];
  if (hero.weak > 0) effects.push({ text: `Faiblesse ${hero.weak}`, cls: "pill-error" });
  if (hero.vulnerable > 0) effects.push({ text: `Vulnérable ${hero.vulnerable}`, cls: "pill-error" });
  (hero.activeEffects || []).forEach((label) => {
    let cls = "pill-neutral";
    if (/gratuite|Énergie max|Force|Bouclier/i.test(label)) cls = "pill-emerald-soft";
    else if (/Poison|Confusion/i.test(label)) cls = "pill-curse";
    else if (/0 Blocage|-1 Énergie/i.test(label)) cls = "pill-error";
    effects.push({ text: label, cls });
  });

  const statusWrap = $("#status-effects");
  if (effects.length === 0) {
    const empty = document.createElement("span");
    empty.className = "status-empty";
    empty.textContent = "Aucune altération active.";
    statusWrap.replaceChildren(empty);
  } else {
    statusWrap.replaceChildren(...effects.map((eff) => {
      const pill = document.createElement("span");
      pill.className = `pill ${eff.cls}`;
      pill.textContent = eff.text;
      return pill;
    }));
  }

  const relics = Array.isArray(hero.relics) ? hero.relics : [];
  setText("#relics-heading", `RELIQUES (${relics.length})`);
  const relicsList = $("#relics");
  if (relics.length === 0) {
    const li = document.createElement("li");
    li.className = "status-empty";
    li.textContent = "Aucune relique pour le moment.";
    relicsList.replaceChildren(li);
  } else {
    relicsList.replaceChildren(...relics.map((relic) => {
      const li = document.createElement("li");
      li.className = "relic-item";
      const iconInfo = relicIconMeta(relic);
      li.append(createIcon(iconInfo.icon, `icon-sm ${iconInfo.color}`), document.createTextNode(relic));
      return li;
    }));
  }
}

function relicIconMeta(name) {
  if (/Lanterne/i.test(name)) return { icon: "lightbulb", color: "text-primary" };
  if (/Anneau|Berserker/i.test(name)) return { icon: "local_fire_department", color: "text-tertiary" };
  if (/Dé/i.test(name)) return { icon: "casino", color: "text-secondary" };
  if (/Pierre|Arme/i.test(name)) return { icon: "swords", color: "text-emerald" };
  if (/Ambroisie/i.test(name)) return { icon: "spa", color: "text-emerald" };
  if (/Bourse/i.test(name)) return { icon: "monetization_on", color: "text-primary" };
  if (/Grimoire/i.test(name)) return { icon: "menu_book", color: "text-curse" };
  return { icon: "diamond", color: "text-primary" };
}

/* ==================== COMBAT & BOSS ==================== */
function renderCombat(state) {
  const isBoss = Boolean(state.isBoss);
  const arenaPanel = $("#arena-panel");
  arenaPanel.classList.toggle("is-boss", isBoss);
  setText("#combat-turn-pill", `${isBoss ? "BOSS FINAL" : "COMBAT"} — Tour ${state.turn}`);
  setText("#combat-message", state.message ? `« ${state.message} »` : "");
  setText("#hand-heading", `Votre main — Tour ${state.turn}`);

  renderEnemies(state.enemies || [], isBoss);
  renderHand(state.hand || []);
}

function enemyVisualMeta(enemy) {
  const upper = (enemy.name || "").toUpperCase();
  if (enemy.isBoss || upper.includes("HEXAGHOST")) {
    return { type: "boss" };
  }
  if (upper.includes("CULTISTE")) {
    return { type: "img", src: "/assets/enemy_cultiste.jpg", cls: "" };
  }
  if (upper.includes("MACHOUILLEUR")) {
    return { type: "img", src: "/assets/enemy_machouilleur.jpg", cls: "" };
  }
  if (upper.includes("PIQUANT")) {
    return { type: "img", src: "/assets/enemy_slime_acide.jpg", cls: "is-spiky" };
  }
  return { type: "img", src: "/assets/enemy_slime_acide.jpg", cls: "" };
}

function createHexaghostArt() {
  const svgNS = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(svgNS, "svg");
  svg.setAttribute("viewBox", "0 0 320 180");
  svg.setAttribute("class", "enemy-boss-svg");
  svg.setAttribute("aria-hidden", "true");
  svg.innerHTML = `
    <defs>
      <radialGradient id="hgGlow" cx="50%" cy="50%" r="55%">
        <stop offset="0%" stop-color="#6ED5EB" stop-opacity="0.45"/>
        <stop offset="50%" stop-color="#93000A" stop-opacity="0.35"/>
        <stop offset="100%" stop-color="#0B0E15" stop-opacity="1"/>
      </radialGradient>
    </defs>
    <rect width="320" height="180" fill="url(#hgGlow)"/>
    <circle cx="160" cy="90" r="46" fill="none" stroke="#6ED5EB" stroke-width="3" stroke-dasharray="8 6" opacity="0.7"/>
    <circle cx="160" cy="90" r="24" fill="#10131A" stroke="#FF8267" stroke-width="3"/>
    <circle cx="151" cy="87" r="4.5" fill="#6ED5EB"/>
    <circle cx="169" cy="87" r="4.5" fill="#6ED5EB"/>
    <path d="M150 100 Q160 108 170 100" fill="none" stroke="#FFB4A4" stroke-width="2.5" stroke-linecap="round"/>
    <circle cx="160" cy="28" r="10" fill="#FF8267"/>
    <circle cx="214" cy="59" r="10" fill="#6ED5EB"/>
    <circle cx="214" cy="121" r="10" fill="#FF8267"/>
    <circle cx="160" cy="152" r="10" fill="#6ED5EB"/>
    <circle cx="106" cy="121" r="10" fill="#FF8267"/>
    <circle cx="106" cy="59" r="10" fill="#6ED5EB"/>
  `;
  return svg;
}

function renderEnemies(enemies, isBoss) {
  setText("#enemy-count", enemies.length ? `${enemies.length} ${enemies.length > 1 ? "ennemis" : "ennemi"}` : "");
  const grid = $("#enemies");
  grid.classList.toggle("is-boss-grid", isBoss && enemies.length === 1);

  grid.replaceChildren(...enemies.map((enemy, index) => {
    const isTarget = selectedTarget === index;
    const card = document.createElement("button");
    card.type = "button";
    card.className = "enemy-card"
      + (isTarget ? " is-target" : "")
      + (enemy.isBoss ? " is-boss-card" : "");
    card.setAttribute("aria-label", `${enemy.name.trim()}, ${enemy.hp} points de vie sur ${enemy.maxHp}`);

    const top = document.createElement("div");
    top.className = "enemy-top";
    const tagPill = document.createElement("span");
    const tagCls = enemy.tag === "Rituel" ? "pill-curse" : enemy.isBoss ? "pill-error" : "pill-neutral";
    tagPill.className = `pill ${tagCls}`;
    tagPill.append(createIcon(enemy.isBoss ? "skull" : enemy.tag === "Rituel" ? "auto_fix_high" : "swords", "icon-xs"));
    tagPill.append(document.createTextNode(enemy.tag || "Hostile"));
    top.append(tagPill);

    if (isTarget) {
      const targetPill = document.createElement("span");
      targetPill.className = "pill pill-primary";
      targetPill.textContent = "CIBLE";
      top.append(targetPill);
    }

    const artWrap = document.createElement("div");
    artWrap.className = "enemy-art-wrap";
    const visual = enemyVisualMeta(enemy);
    if (visual.type === "boss") {
      artWrap.append(createHexaghostArt());
    } else {
      const img = document.createElement("img");
      img.src = visual.src;
      img.alt = enemy.name.trim();
      img.className = `enemy-art-img${visual.cls ? " " + visual.cls : ""}`;
      artWrap.append(img);
    }

    const info = document.createElement("div");
    info.className = "enemy-info";
    const nameRow = document.createElement("div");
    nameRow.className = "enemy-name-row";
    const nameEl = document.createElement("h3");
    nameEl.className = "enemy-name";
    nameEl.textContent = enemy.name.trim();
    nameRow.append(nameEl);

    if (enemy.block > 0) {
      const blockPill = document.createElement("span");
      blockPill.className = "pill pill-secondary";
      blockPill.append(createIcon("shield", "icon-xs"), document.createTextNode(String(enemy.block)));
      nameRow.append(blockPill);
    }

    const hpLabel = document.createElement("span");
    hpLabel.className = "enemy-hp-label";
    hpLabel.textContent = `PV ${enemy.hp} / ${enemy.maxHp}`;

    const track = document.createElement("div");
    track.className = "bar-track";
    const fill = document.createElement("div");
    fill.className = "bar-fill bar-fill-hp";
    fill.style.width = `${enemy.maxHp ? Math.max(0, Math.min(100, (enemy.hp / enemy.maxHp) * 100)) : 0}%`;
    track.append(fill);

    info.append(nameRow, hpLabel, track);

    const enemyStatuses = [];
    if (enemy.strength > 0) enemyStatuses.push({ text: `+${enemy.strength} Force`, cls: "pill-error" });
    if (enemy.weak > 0) enemyStatuses.push({ text: `Faible ${enemy.weak}`, cls: "pill-secondary" });
    if (enemy.vulnerable > 0) enemyStatuses.push({ text: `Vuln. ${enemy.vulnerable}`, cls: "pill-primary-soft" });
    if (enemyStatuses.length > 0) {
      const stWrap = document.createElement("div");
      stWrap.className = "enemy-statuses";
      enemyStatuses.forEach((st) => {
        const p = document.createElement("span");
        p.className = `pill ${st.cls}`;
        p.textContent = st.text;
        stWrap.append(p);
      });
      info.append(stWrap);
    }

    card.append(top, artWrap, info);
    card.addEventListener("click", () => {
      selectedTarget = index;
      renderEnemies(gameState.enemies || [], Boolean(gameState.isBoss));
      updatePlayButton();
    });
    return card;
  }));
}

function renderHand(cards) {
  const handEl = $("#hand");
  const energy = gameState.hero ? gameState.hero.energy : 0;

  handEl.replaceChildren(...cards.map((card, index) => {
    const info = parseCardInfo(card);
    const isCurse = !card.playable;
    const isSelected = selectedCard === index;
    const isDiscounted = card.playable && typeof card.baseCost === "number" && card.cost < card.baseCost;
    const isTaxed = card.playable && typeof card.baseCost === "number" && card.cost > card.baseCost;
    const unaffordable = card.playable && card.cost > energy;

    const btn = document.createElement("button");
    btn.type = "button";
    btn.disabled = isCurse || unaffordable;
    btn.setAttribute("aria-pressed", isSelected ? "true" : "false");
    btn.className = "play-card"
      + (isSelected ? " is-selected" : "")
      + (isCurse ? " is-curse" : "")
      + (!isCurse && info.upgraded ? " is-upgraded" : "")
      + (!isCurse && isTaxed ? " is-taxed" : "");

    const head = document.createElement("div");
    head.className = "card-head";
    const title = document.createElement("span");
    title.className = "card-title";
    title.textContent = info.title;
    const orb = document.createElement("span");
    orb.className = "cost-orb"
      + (isCurse ? " is-curse"
        : unaffordable ? " is-unaffordable"
        : isDiscounted ? " is-discounted"
        : isTaxed ? " is-taxed" : "");
    orb.textContent = isCurse ? "×" : String(card.cost);
    head.append(title, orb);

    const art = document.createElement("div");
    art.className = "card-art";
    const iconColor = isSelected ? "text-primary"
      : info.upgraded ? "text-emerald"
      : info.meta.colorClass;
    art.append(createIcon(info.meta.icon, iconColor));

    const metaWrap = document.createElement("div");
    metaWrap.className = "card-meta";
    const kind = document.createElement("span");
    const kindLabel = isSelected ? "Sélectionnée"
      : isTaxed ? "Confusion"
      : info.upgraded ? `${info.meta.label} [+]`
      : info.meta.label;
    kind.className = `card-kind ${isSelected ? "text-primary" : isTaxed ? "text-tertiary" : info.upgraded ? "text-emerald" : info.meta.colorClass}`;
    kind.textContent = kindLabel;

    const desc = document.createElement("p");
    desc.className = "card-desc";
    desc.textContent = info.description;

    metaWrap.append(kind, desc);
    btn.append(head, art, metaWrap);

    btn.addEventListener("click", () => {
      selectedCard = index;
      renderHand(cards);
      updatePlayButton();
    });
    return btn;
  }));

  $("#end-turn").disabled = false;
  updatePlayButton();
}

function updatePlayButton() {
  const playBtn = $("#play-card");
  const enemies = gameState?.enemies || [];
  playBtn.disabled = selectedCard === null || enemies.length === 0;
  const targetName = enemies[selectedTarget]?.name?.trim() || "aucune";
  setText("#selection-hint", selectedCard === null
    ? `Cible : ${targetName} · Sélectionnez une carte`
    : `Cible sélectionnée : ${targetName}`);
}

/* ==================== ÉVÉNEMENT (MAQUETTE 3) ==================== */
function renderEvent(state) {
  const ev = state.event;
  if (!ev) return;

  const category = ev.category || "encounter";
  const theme = EVENT_THEME[category] || EVENT_THEME.encounter;

  const card = $("#event-card");
  card.className = `event-stage is-${category}`;

  const artImg = $("#event-art-img");
  const emblem = $("#event-art-emblem");
  if (ev.id === "gobelin-myope") {
    artImg.src = "/assets/event_goblin_merchant.jpg";
    emblem.classList.add("hidden");
  } else {
    artImg.src = theme.art;
    emblem.classList.remove("hidden");
    emblem.className = `event-art-emblem ${theme.colorClass}`;
    setText("#event-art-icon", theme.icon);
  }

  const badge = $("#event-badge");
  badge.className = `pill ${theme.pillClass}`;
  setText("#event-badge-icon", theme.icon);
  setText("#event-badge-text", (ev.categoryLabel || "Événement").toUpperCase());

  setText("#event-title", ev.title || "Événement");
  setText("#event-description", ev.description || "");
  setText("#event-narrator", `« ${ev.narrator || ""} »`);

  const outcomeBox = $("#event-outcome-box");
  const choicesPanel = $("#event-choices-panel");
  if (ev.resolved && ev.outcome) {
    setText("#event-outcome-text", ev.outcome);
    outcomeBox.classList.remove("hidden");
    choicesPanel.classList.add("hidden");
  } else {
    outcomeBox.classList.add("hidden");
    choicesPanel.classList.remove("hidden");
    const choices = ev.choices || [];
    setText("#event-choices-title", "Faites votre choix");
    setText("#event-choices-count", `${choices.length} options disponibles`);
    renderEventChoices(choices);
  }
}

function renderEventChoices(choices) {
  const container = $("#event-choices");
  container.replaceChildren(...choices.map((choice) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "event-choice-card";
    btn.disabled = !choice.available;

    const top = document.createElement("div");
    top.className = "choice-top";
    const head = document.createElement("div");
    head.className = "choice-head";

    const label = document.createElement("span");
    label.className = "choice-label";
    label.textContent = choice.label;

    const costPill = document.createElement("span");
    if (choice.coinCost > 0) {
      costPill.className = `pill shrink-0 ${choice.available ? "pill-primary" : "pill-error"}`;
      costPill.textContent = `${choice.coinCost} pièces`;
    } else {
      costPill.className = "pill pill-neutral shrink-0";
      costPill.textContent = "Gratuit";
    }
    head.append(label, costPill);

    const detail = document.createElement("p");
    detail.className = "choice-detail";
    detail.textContent = choice.detail || "";
    top.append(head, detail);

    const footer = document.createElement("span");
    footer.className = "choice-footer";
    footer.textContent = choice.available ? "Choisir cette option →" : "Pièces insuffisantes";

    btn.append(top, footer);
    btn.addEventListener("click", () => act("/api/event", { choice: choice.index }));
    return btn;
  }));
}

/* ==================== FEU DE CAMP (MAQUETTE 4) ==================== */
function renderRest(state) {
  const hero = state.hero;
  const actionsUsed = state.restChoices || 0;
  const remaining = Math.max(0, 2 - actionsUsed);
  setText("#rest-actions-counter", `Actions : ${remaining} / 2`);
  setText("#rest-gold-pill", `${hero.coins} pièces disponibles`);
  setText("#rest-narrator", state.message ? `« ${state.message} »` : "« Profite des braises tant qu’il en reste. »");

  const services = [
    { choice: 2, title: "Dissiper les altérations", sub: "Retire Faiblesse & Vulnérable", cost: 10, icon: "healing", color: "text-secondary" },
    { choice: 3, title: "Récupérer 15 PV", sub: "Soin rapide", cost: 5, icon: "favorite", color: "text-emerald" },
    { choice: 4, title: "Récupérer 45 PV", sub: "Repos profond", cost: 7, icon: "local_hospital", color: "text-emerald" },
    { choice: 5, title: "Récupérer 70 PV", sub: "Soin complet", cost: 10, icon: "spa", color: "text-emerald" },
    { choice: 6, title: "Gagner +10 Blocage", sub: "Bonus de défense", cost: 10, icon: "shield", color: "text-secondary" },
    { choice: 7, title: "Gagner +5 Force", sub: "Bonus d’attaque", cost: 10, icon: "bolt", color: "text-primary" }
  ];

  const servicesEl = $("#rest-services");
  servicesEl.replaceChildren(...services.map((srv) => {
    const canAfford = hero.coins >= srv.cost;
    const disabled = remaining <= 0 || !canAfford;

    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "service-btn";
    btn.disabled = disabled;

    const left = document.createElement("div");
    left.className = "service-left";
    left.append(createIcon(srv.icon, `icon-md ${disabled ? "" : srv.color}`));

    const textWrap = document.createElement("div");
    const t = document.createElement("div");
    t.className = "service-title";
    t.textContent = srv.title;
    const s = document.createElement("div");
    s.className = "service-sub";
    s.textContent = !canAfford ? "Pièces insuffisantes" : remaining <= 0 ? "Limite atteinte" : srv.sub;
    textWrap.append(t, s);
    left.append(textWrap);

    const price = document.createElement("span");
    price.className = `pill shrink-0 ${disabled ? "pill-error" : "pill-primary"}`;
    price.textContent = `${srv.cost}`;

    btn.append(left, price);
    btn.addEventListener("click", () => act("/api/rest", { choice: srv.choice }));
    return btn;
  }));

  renderShowcaseCards("#rest-cards", state.rewards || [], {
    mode: "rest",
    disabled: remaining <= 0 || hero.coins < 30,
    onPick: (index) => act("/api/rest", { choice: 1, index })
  });
}

/* ==================== RÉCOMPENSE (MAQUETTE 4bis) ==================== */
function renderReward(state) {
  setText("#reward-coins-pill", `+${state.lastRewardCoins || 0} pièces gagnées`);
  setText("#reward-narrator", `« ${state.message || "Victoire ! Choisissez une carte."} »`);
  renderShowcaseCards("#reward-cards", state.rewards || [], {
    mode: "reward",
    disabled: false,
    onPick: (index) => act("/api/reward", { index })
  });
}

function renderShowcaseCards(selector, cards, opts) {
  const container = $(selector);
  container.replaceChildren(...cards.map((card, index) => {
    const info = parseCardInfo(card);
    const article = document.createElement("article");
    article.className = `showcase-card rarity-${info.rarity}`;

    const top = document.createElement("div");
    top.className = "showcase-card-top";

    const head = document.createElement("header");
    head.className = "card-head";
    const title = document.createElement("h4");
    title.className = "showcase-title";
    title.textContent = info.title;
    const orb = document.createElement("span");
    orb.className = "cost-orb";
    orb.textContent = String(card.cost);
    head.append(title, orb);

    const art = document.createElement("div");
    art.className = "showcase-card-art";
    art.append(createIcon(info.meta.icon, info.meta.colorClass));

    const kindLine = document.createElement("span");
    const rarityColor = info.rarity === "rare" ? "text-primary" : info.rarity === "uncommon" ? "text-secondary" : "stat-muted";
    kindLine.className = `card-kind ${rarityColor}`;
    kindLine.textContent = `${info.meta.label} · ${RARITY_LABELS[info.rarity] || "Commune"}`;

    const desc = document.createElement("p");
    desc.className = "card-desc";
    desc.textContent = info.description;

    top.append(head, art, kindLine, desc);

    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "showcase-btn";
    btn.disabled = Boolean(opts.disabled);
    btn.textContent = opts.mode === "rest"
      ? (opts.disabled ? "30 pièces requises" : "Acheter · 30 pièces")
      : "Choisir cette carte";
    btn.addEventListener("click", () => opts.onPick(index));

    article.append(top, btn);
    return article;
  }));
}

/* ==================== FIN DE PARTIE (MAQUETTE 5) ==================== */
function renderEndgame(state) {
  const isVictory = state.phase === "victory";
  const hero = state.hero;

  const banner = $("#endgame-banner");
  banner.className = `endgame-banner ${isVictory ? "is-victory" : "is-defeat"}`;

  const badge = $("#endgame-badge");
  badge.className = `pill ${isVictory ? "pill-emerald" : "pill-error"}`;
  setText("#endgame-badge-icon", isVictory ? "emoji_events" : "skull");
  setText("#endgame-badge-text", isVictory ? "EXPÉDITION ACCOMPLIE" : "DÉFAITE");

  const title = $("#endgame-title");
  title.className = `display-title ${isVictory ? "text-primary" : "text-tertiary"}`;
  title.textContent = isVictory ? "DONJON VAINCU" : "FIN DE L’EXPÉDITION";

  setText("#endgame-quote", `« ${state.message || (isVictory ? "Attends, tu as réussi ?!" : "Tu es vraiment mort ?")} »`);
  setText("#endgame-replay-label", isVictory ? "Nouvelle aventure" : "Prendre sa revanche");

  if (hero) {
    setText("#endgame-hero-name", hero.name);
    setText("#endgame-difficulty", `Difficulté : ${DIFFICULTY_LABELS[state.difficulty] || "Explorateur"}`);
    setText("#endgame-progress", `Salle ${state.room} / ${state.roomCount}`);
    setText("#endgame-hp", `${hero.hp} / ${hero.maxHp}`);
    setText("#endgame-coins", String(hero.coins));
    setText("#endgame-deck", `${hero.totalDeckSize ?? hero.deckSize} cartes`);

    const relics = hero.relics || [];
    setText("#endgame-relics-title", `RELIQUES OBTENUES (${relics.length})`);
    const relicsWrap = $("#endgame-relics");
    if (relics.length === 0) {
      const empty = document.createElement("span");
      empty.className = "status-empty";
      empty.textContent = "Aucune relique collectée lors de cette expédition.";
      relicsWrap.replaceChildren(empty);
    } else {
      relicsWrap.replaceChildren(...relics.map((relic) => {
        const pill = document.createElement("span");
        pill.className = "relic-item";
        const iconInfo = relicIconMeta(relic);
        pill.append(createIcon(iconInfo.icon, `icon-sm ${iconInfo.color}`), document.createTextNode(relic));
        return pill;
      }));
    }
  }

  const journal = state.journal || [];
  $("#endgame-journal").replaceChildren(...journal.slice(-6).map((entry, idx) => {
    const li = document.createElement("li");
    li.textContent = `${idx + 1}. ${entry}`;
    return li;
  }));
}

/* ==================== JOURNAL ==================== */
function renderJournal(entries) {
  const shown = entries.slice(-6);
  setText("#journal-count", `${shown.length} dernière${shown.length > 1 ? "s" : ""} action${shown.length > 1 ? "s" : ""}`);
  $("#journal").replaceChildren(...shown.map((entry, idx) => {
    const li = document.createElement("li");
    li.textContent = `${entries.length - shown.length + idx + 1}. ${entry}`;
    return li;
  }));
}

/* ==================== MODALS (DECK & RÈGLES) ==================== */
function openDeckModal(pile) {
  if (!gameState || !gameState.hero) return;
  activeDeckTab = pile || "deck";
  renderDeckModal();
  $("#modal-deck").classList.remove("hidden");
}

function renderDeckModal() {
  const hero = gameState?.hero;
  if (!hero) return;
  const piles = {
    deck: hero.deckCards || [],
    discard: hero.discardCards || [],
    exile: hero.exileCards || []
  };
  setText("#tab-deck-count", piles.deck.length);
  setText("#tab-discard-count", piles.discard.length);
  setText("#tab-exile-count", piles.exile.length);

  $$("[data-pile-tab]").forEach((btn) => {
    btn.classList.toggle("is-active", btn.dataset.pileTab === activeDeckTab);
  });

  const list = piles[activeDeckTab] || [];
  const grid = $("#modal-deck-list");
  if (list.length === 0) {
    const empty = document.createElement("p");
    empty.className = "status-empty";
    empty.textContent = "Aucune carte dans cette pile.";
    grid.replaceChildren(empty);
    return;
  }
  grid.replaceChildren(...list.map((card) => {
    const info = parseCardInfo(card);
    const el = document.createElement("div");
    el.className = "play-card"
      + (!card.playable ? " is-curse" : "")
      + (info.upgraded ? " is-upgraded" : "");

    const head = document.createElement("div");
    head.className = "card-head";
    const title = document.createElement("span");
    title.className = "card-title";
    title.textContent = info.title;
    const orb = document.createElement("span");
    orb.className = `cost-orb${!card.playable ? " is-curse" : ""}`;
    orb.textContent = card.playable ? String(card.cost) : "×";
    head.append(title, orb);

    const desc = document.createElement("p");
    desc.className = "card-desc";
    desc.textContent = info.description;

    el.append(head, desc);
    return el;
  }));
}

function closeModals() {
  $("#modal-deck").classList.add("hidden");
  $("#modal-rules").classList.add("hidden");
}

/* ==================== ACTIONS & LISTENERS ==================== */
async function act(path, payload) {
  if (requestInFlight) return;
  requestInFlight = true;
  try {
    const state = await request(path, payload);
    showingNewGameModal = false;
    render(state);
  } catch (error) {
    showError(error.message);
  } finally {
    requestInFlight = false;
  }
}

$$(".diff-card").forEach((card) => {
  card.addEventListener("click", () => selectDifficulty(card.dataset.difficulty));
});

startForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (requestInFlight) return;
  const name = $("#hero-name").value.trim() || "Aventurier";
  const difficulty = Number($("#difficulty").value) || 2;
  requestInFlight = true;
  try {
    const state = await request("/api/start", { name, difficulty });
    showingNewGameModal = false;
    render(state);
  } catch (error) {
    showError(error.message);
  } finally {
    requestInFlight = false;
  }
});

$("#new-game").addEventListener("click", () => {
  showingNewGameModal = true;
  if (gameState) render(gameState);
});

$("#cancel-start").addEventListener("click", () => {
  showingNewGameModal = false;
  if (gameState) render(gameState);
});

$("#endgame-replay").addEventListener("click", () => {
  showingNewGameModal = true;
  if (gameState) render(gameState);
  $("#hero-name").focus();
});

$("#play-card").addEventListener("click", () => {
  if (selectedCard === null) return;
  act("/api/play", { card: selectedCard, target: selectedTarget });
});

$("#end-turn").addEventListener("click", () => act("/api/end-turn", {}));
$("#event-continue-btn").addEventListener("click", () => act("/api/continue", {}));
$("#rest-leave-btn").addEventListener("click", () => act("/api/rest", { choice: 8 }));

$$(".js-open-deck").forEach((btn) => {
  btn.addEventListener("click", () => openDeckModal(btn.dataset.pile));
});

$$("[data-pile-tab]").forEach((btn) => {
  btn.addEventListener("click", () => {
    activeDeckTab = btn.dataset.pileTab;
    renderDeckModal();
  });
});

$$(".js-open-rules").forEach((btn) => {
  btn.addEventListener("click", () => $("#modal-rules").classList.remove("hidden"));
});

$$(".js-close-modal").forEach((btn) => btn.addEventListener("click", closeModals));
$$(".modal-backdrop").forEach((backdrop) => {
  backdrop.addEventListener("click", (event) => {
    if (event.target === backdrop) closeModals();
  });
});

document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") closeModals();
});

/* ==================== INITIAL LOAD WITH COLD-START OVERLAY ==================== */
configurePortfolioLinks();

const wakeupTimer = setTimeout(() => {
  wakeupOverlay.classList.remove("hidden");
}, 1200);

request("/api/state")
  .then((state) => {
    clearTimeout(wakeupTimer);
    wakeupOverlay.classList.add("hidden");
    render(state);
  })
  .catch((error) => {
    clearTimeout(wakeupTimer);
    wakeupOverlay.classList.add("hidden");
    showError(error.message);
  });
