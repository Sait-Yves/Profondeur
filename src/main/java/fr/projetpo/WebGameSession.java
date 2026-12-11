package fr.projetpo;

import fr.projetpo.carte.*;
import fr.projetpo.event.DungeonEvent;
import fr.projetpo.event.EventCatalog;
import fr.projetpo.event.EventChoice;
import fr.projetpo.event.EventOutcome;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class WebGameSession {
    private final Random random;
    private Hero hero;
    private ArrayList<Salle> route;
    private Salle salle;
    private int difficulty = 2;
    private int position;
    private int restChoices;
    private int turn;
    private String phase = "title";
    private String message = "Bienvenue dans les profondeurs.";
    private final List<String> journal = new ArrayList<>();
    private final Set<String> seenEvents = new HashSet<>();
    private DungeonEvent currentEvent;
    private boolean eventResolved;
    private String eventOutcomeMessage;
    private boolean skipNextRoom;
    private int lastRewardCoins;

    public WebGameSession() {
        this(new Random());
    }

    public WebGameSession(Random random) {
        this.random = random;
    }

    public synchronized void start(String name, int difficulty) {
        if (difficulty < 1 || difficulty > 3) {
            throw new IllegalArgumentException("La difficulté doit être comprise entre 1 et 3.");
        }

        this.difficulty = difficulty;
        String sanitizedName = sanitizeHeroName(name);
        hero = new Hero(sanitizedName);
        Chemin chemin = new Chemin();
        if (difficulty == 1) {
            chemin.easy();
        } else if (difficulty == 2) {
            chemin.mid();
        } else {
            chemin.hard();
        }
        route = chemin.getRoute();
        position = 0;
        turn = 1;
        journal.clear();
        seenEvents.clear();
        currentEvent = null;
        eventResolved = false;
        eventOutcomeMessage = null;
        skipNextRoom = false;
        lastRewardCoins = 0;
        log("L'aventure de " + hero.getName() + " commence (" + difficultyIntro(difficulty) + ").");
        openNextRoom();
    }

    public synchronized void playCard(int cardIndex, int targetIndex) {
        requirePhase("combat");
        if (cardIndex < 0 || cardIndex >= hero.getMain().size()) {
            throw new IllegalArgumentException("Cette carte n'est plus dans votre main.");
        }
        List<Entite> enemies = livingEnemies();
        if (targetIndex < 0 || targetIndex >= enemies.size()) {
            throw new IllegalArgumentException("Choisissez une cible encore en vie.");
        }

        Carte card = hero.getMain().get(cardIndex);
        if (!(card instanceof CarteH)) {
            throw new IllegalArgumentException("Cette carte ne peut pas être jouée par le héros.");
        }
        int effectiveCost = hero.getEffectiveCardCost(card);
        if (effectiveCost > hero.getEnergie()) {
            throw new IllegalArgumentException("Vous n'avez pas assez d'énergie.");
        }

        hero.action(card, hero, enemies.get(targetIndex));
        flushHeroCombatLogs();
        message = "Vous jouez " + card.presentationAffichee() + ".";
        log("Carte jouée : " + card.presentationAffichee() + ".");
        if (!hero.alive()) {
            hero.finishCombatCleanup();
            phase = "gameOver";
            message = "Cette carte t'a coûté tes derniers PV. Franchement, c'est fort.";
            log(message);
            return;
        }
        finishCombatIfNeeded();
    }

    public synchronized void endTurn() {
        requirePhase("combat");
        for (Carte card : new ArrayList<>(hero.getMain().getCartes())) {
            hero.getMain().remove(card);
            hero.getDefausse().add(card);
            if (card instanceof Brulure) {
                hero.setPvnow(hero.getPvnow() - 2);
                log("Une brûlure inflige 2 dégâts.");
            }
        }

        hero.applyEndOfTurnEventEffects();
        flushHeroCombatLogs();

        if (!hero.alive()) {
            hero.finishCombatCleanup();
            phase = "gameOver";
            message = "Ton aventure s'arrête ici. Pff, je ne sais même pas à quoi je m'attendais.";
            log("Vous avez succombé à la fin du tour.");
            return;
        }

        for (Entite enemy : livingEnemies()) {
            ((Monstre) enemy).action((Monstre) enemy, hero);
            if (!hero.alive()) {
                break;
            }
        }
        if (!hero.alive()) {
            hero.finishCombatCleanup();
            phase = "gameOver";
            message = "Attends, tu es vraiment mort ? Pff, je ne sais même pas à quoi je m'attendais.";
            log("Vous avez été vaincu.");
            return;
        }

        if (livingEnemies().isEmpty()) {
            winCombat();
            return;
        }

        turn++;
        hero.getEtat().setBlock(0);
        hero.beginNextTurn();
        flushHeroCombatLogs();
        message = "Tour " + turn + " : votre énergie et votre main sont renouvelées.";
        log("Tour " + turn + " : 5 cartes piochées.");
    }

    public synchronized void chooseReward(int rewardIndex) {
        requirePhase("reward");
        List<Carte> rewards = salle.getRewardDeck().getCartes();
        if (rewardIndex < 0 || rewardIndex >= rewards.size()) {
            throw new IllegalArgumentException("Choisissez une récompense valide.");
        }
        Carte reward = rewards.get(rewardIndex);
        hero.getDeck().add(reward.clone());
        log("Carte ajoutée au deck : " + reward.presentationAffichee() + ".");
        position++;
        openNextRoom();
    }

    public synchronized void chooseRest(int choice) {
        chooseRest(choice, -1);
    }

    public synchronized void chooseRest(int choice, int rewardIndex) {
        requirePhase("rest");
        if (choice == 8) {
            log("Vous quittez le feu de camp.");
            position++;
            openNextRoom();
            return;
        }
        if (restChoices >= 2) {
            throw new IllegalArgumentException("Vous avez déjà effectué deux actions à ce feu de camp.");
        }

        if (choice == 1) {
            if (hero.getCoin() < 30) {
                throw new IllegalArgumentException("Il vous faut 30 pièces pour ajouter une carte... sale pauvre.");
            }
            List<Carte> restRewards = salle.getRewardDeck().getCartes();
            if (rewardIndex < 0 || rewardIndex >= restRewards.size()) {
                throw new IllegalArgumentException("Choisissez une carte valide.");
            }
            Carte card = restRewards.get(rewardIndex);
            hero.getDeck().add(card.clone());
            hero.setCoin(hero.getCoin() - 30);
            restChoices++;
            log("Carte achetée au feu de camp : " + card.presentationAffichee() + ".");
            if (restChoices == 2) {
                position++;
                openNextRoom();
            }
            return;
        }

        int cost;
        switch (choice) {
            case 2: cost = 10; break;
            case 3: cost = 5; break;
            case 4: cost = 7; break;
            case 5: cost = 10; break;
            case 6: cost = 10; break;
            case 7: cost = 10; break;
            default: throw new IllegalArgumentException("Choisissez une option de repos valide.");
        }
        if (hero.getCoin() < cost) {
            throw new IllegalArgumentException("Vous n'avez pas assez de pièces pour cette action... sale pauvre.");
        }

        switch (choice) {
            case 2:
                hero.getEtat().statutReset();
                log("Vos altérations négatives sont dissipées.");
                break;
            case 3:
                hero.soigner(15);
                log("Vous récupérez jusqu'à 15 PV.");
                break;
            case 4:
                hero.soigner(45);
                log("Vous récupérez jusqu'à 45 PV.");
                break;
            case 5:
                hero.soigner(70);
                log("Vous récupérez jusqu'à 70 PV.");
                break;
            case 6:
                hero.getEtat().setBlock(hero.getEtat().getBlock() + 10);
                log("Vous gagnez 10 points de blocage.");
                break;
            case 7:
                hero.getEtat().setForce(hero.getEtat().getForce() + 5);
                log("Vous gagnez 5 points de force.");
                break;
            default:
                throw new IllegalArgumentException("Option de repos inconnue.");
        }
        hero.setCoin(hero.getCoin() - cost);
        restChoices++;
        if (restChoices == 2) {
            position++;
            openNextRoom();
        }
    }

    public synchronized void chooseEvent(int choiceIndex) {
        requirePhase("event");
        if (currentEvent == null) {
            throw new IllegalArgumentException("Aucun événement actif dans cette salle.");
        }
        if (eventResolved) {
            throw new IllegalArgumentException("Cet événement est déjà résolu. Poursuivez votre route.");
        }
        List<EventChoice> choices = currentEvent.getChoices();
        if (choiceIndex < 0 || choiceIndex >= choices.size()) {
            throw new IllegalArgumentException("Choisissez une option valide.");
        }

        EventOutcome outcome = choices.get(choiceIndex).resolve(hero, random);
        eventResolved = true;
        skipNextRoom = outcome.shouldSkipNextRoom();
        String outcomeText = outcome.getMessage();
        if (skipNextRoom) {
            if (position + 1 >= route.size() || route.get(position + 1) instanceof SalleBoss) {
                skipNextRoom = false;
                outcomeText += " (Bon, tu ne vas quand même pas esquiver le boss, faut pas rêver.)";
            }
        }
        eventOutcomeMessage = outcomeText;
        message = outcomeText;
        log(outcome.getJournalEntry());

        if (!hero.alive()) {
            phase = "gameOver";
            message = outcomeText + " Bref, tu es mort. Je ne sais même pas à quoi je m'attendais.";
            log("Vous avez succombé pendant l'événement.");
        }
    }

    public synchronized void continueEvent() {
        requirePhase("event");
        if (!eventResolved) {
            throw new IllegalArgumentException("Fais un choix avant de vouloir filer vers la salle suivante.");
        }
        position += skipNextRoom ? 2 : 1;
        skipNextRoom = false;
        openNextRoom();
    }

    synchronized void triggerEventForTest(DungeonEvent event) {
        if (hero == null) {
            throw new IllegalStateException("Démarrez une partie avant de déclencher un événement.");
        }
        this.currentEvent = event;
        this.eventResolved = false;
        this.eventOutcomeMessage = null;
        this.skipNextRoom = false;
        this.phase = "event";
        this.message = event.getNarratorLine();
    }

    synchronized Hero getHeroForTest() {
        return hero;
    }

    synchronized int getPositionForTest() {
        return position;
    }

    public synchronized String stateJson() {
        StringBuilder json = new StringBuilder("{");
        field(json, "phase", phase).append(',');
        field(json, "message", message).append(',');
        json.append("\"difficulty\":").append(difficulty).append(',');
        json.append("\"room\":").append(hero == null ? 0 : Math.min(position + 1, route.size())).append(',');
        json.append("\"roomCount\":").append(route == null ? 0 : route.size()).append(',');
        json.append("\"isBoss\":").append(salle instanceof SalleBoss).append(',');
        json.append("\"lastRewardCoins\":").append(lastRewardCoins).append(',');
        json.append("\"rooms\":[");
        if (route != null) {
            appendRooms(json, route, position, phase);
        }
        json.append("],\"turn\":").append(turn).append(',');
        json.append("\"restChoices\":").append(restChoices).append(',');
        json.append("\"hero\":");
        if (hero == null) {
            json.append("null");
        } else {
            appendHero(json, hero);
        }
        json.append(",\"hand\":[");
        if (hero != null) {
            appendHandCards(json, hero, hero.getMain().getCartes());
        }
        json.append("],\"enemies\":[");
        if (salle instanceof SalleCombat) {
            appendEntities(json, livingEnemies());
        }
        json.append("],\"rewards\":[");
        if (("reward".equals(phase) || "rest".equals(phase)) && salle != null && salle.getRewardDeck() != null) {
            appendRewardCards(json, salle.getRewardDeck().getCartes());
        }
        json.append("],\"event\":");
        if (currentEvent != null && ("event".equals(phase) || "gameOver".equals(phase))) {
            appendEvent(json, currentEvent, hero, eventResolved, eventOutcomeMessage);
        } else {
            json.append("null");
        }
        json.append(",\"journal\":[");
        for (int i = 0; i < journal.size(); i++) {
            if (i > 0) json.append(',');
            quote(json, journal.get(i));
        }
        return json.append("]}").toString();
    }

    private void openNextRoom() {
        currentEvent = null;
        eventResolved = false;
        eventOutcomeMessage = null;
        skipNextRoom = false;
        lastRewardCoins = 0;

        if (hero == null || !hero.alive()) {
            phase = "gameOver";
            return;
        }
        if (position >= route.size()) {
            phase = "victory";
            message = "Attends, tu as réussi ? Noooon j'y crois pas ! Mes plus sincères félicitations.";
            log(message);
            return;
        }

        salle = route.get(position);
        hero.setSalle(salle);
        restChoices = 0;
        if (salle instanceof SalleCombat) {
            phase = "combat";
            turn = 1;
            hero.getMain().vider();
            hero.getDeck().melange(hero.getDeck(), hero.getExile());
            hero.getDeck().melange(hero.getDeck(), hero.getDefausse());
            hero.prepareForCombat(random);
            flushHeroCombatLogs();
            message = salle instanceof SalleBoss
                    ? "Le boss t'attend. Essaie de ne pas mourir au premier tour."
                    : "Un combat commence. Montre-moi ce que tu vaux.";
            log(message);
        } else if (salle instanceof SalleRepos) {
            phase = "rest";
            message = "Un feu de camp ! Choisis jusqu'à deux améliorations si tes poches suivent.";
            log("Vous atteignez un feu de camp.");
        } else {
            currentEvent = EventCatalog.pickEvent(difficulty, seenEvents, random);
            seenEvents.add(currentEvent.getId());
            eventResolved = false;
            eventOutcomeMessage = null;
            phase = "event";
            message = currentEvent.getNarratorLine();
            log("Événement [" + currentEvent.getCategory().getLabel() + "] : " + currentEvent.getTitle() + ".");
        }
    }

    private void finishCombatIfNeeded() {
        if (livingEnemies().isEmpty()) {
            winCombat();
        }
    }

    private void winCombat() {
        int coins = salle.getCoin();
        lastRewardCoins = coins;
        hero.setCoin(hero.getCoin() + coins);
        hero.finishCombatCleanup();
        phase = "reward";
        message = "Si tu n'es pas mort, c'est déjà pas mal ! +" + coins + " pièces. Choisis une carte.";
        for (Carte card : new ArrayList<>(hero.getMain().getCartes())) {
            hero.getMain().remove(card);
            hero.getDefausse().add(card);
        }
        log("Victoire ! +" + coins + " pièces gagnées.");
    }

    private void flushHeroCombatLogs() {
        if (hero == null) return;
        for (String entry : hero.drainCombatLogs()) {
            log(entry);
        }
    }

    private List<Entite> livingEnemies() {
        List<Entite> enemies = new ArrayList<>();
        if (salle != null) {
            for (Entite entity : salle.getGang()) {
                if (entity.alive()) enemies.add(entity);
            }
        }
        return enemies;
    }

    private void requirePhase(String expected) {
        if (hero == null) {
            throw new IllegalArgumentException("Commencez une aventure avant de jouer.");
        }
        if (!expected.equals(phase)) {
            throw new IllegalArgumentException("Cette action n'est pas disponible à cette étape.");
        }
    }

    private static String difficultyIntro(int difficulty) {
        if (difficulty == 1) return "Éclaireur — tu peux faire mieux que ça";
        if (difficulty == 2) return "Explorateur";
        return "Survivant — tout sauf équilibré";
    }

    private static String sanitizeHeroName(String rawName) {
        if (rawName == null) {
            return "Aventurier";
        }
        String cleaned = rawName.replaceAll("[\\p{Cntrl}]", "").trim();
        if (cleaned.isEmpty()) {
            return "Aventurier";
        }
        return cleaned.length() > 24 ? cleaned.substring(0, 24) : cleaned;
    }

    private void log(String entry) {
        journal.add(entry);
        if (journal.size() > 10) journal.remove(0);
    }

    private static void appendHero(StringBuilder json, Hero hero) {
        json.append('{');
        field(json, "name", hero.getName()).append(',');
        json.append("\"hp\":").append(hero.getPvnow()).append(',');
        json.append("\"maxHp\":").append(hero.getPvmax()).append(',');
        json.append("\"block\":").append(hero.getEtat().getBlock()).append(',');
        json.append("\"strength\":").append(hero.getEtat().getForce()).append(',');
        json.append("\"weak\":").append(hero.getEtat().getFaible()).append(',');
        json.append("\"vulnerable\":").append(hero.getEtat().getVuln()).append(',');
        json.append("\"energy\":").append(hero.getEnergie()).append(',');
        json.append("\"maxEnergy\":").append(hero.getCurrentCombatMaxEnergy()).append(',');
        json.append("\"coins\":").append(hero.getCoin()).append(',');
        json.append("\"deckSize\":").append(hero.getDeck().size()).append(',');
        json.append("\"discardSize\":").append(hero.getDefausse().size()).append(',');
        json.append("\"exileSize\":").append(hero.getExile().size()).append(',');
        json.append("\"totalDeckSize\":").append(
                hero.getDeck().size() + hero.getMain().size() + hero.getDefausse().size() + hero.getExile().size()
        ).append(',');
        json.append("\"deckCards\":[");
        appendRewardCards(json, hero.getDeck().getCartes());
        json.append("],\"discardCards\":[");
        appendRewardCards(json, hero.getDefausse().getCartes());
        json.append("],\"exileCards\":[");
        appendRewardCards(json, hero.getExile().getCartes());
        json.append("],\"relics\":");
        appendStringArray(json, hero.getRelics());
        json.append(",\"activeEffects\":");
        appendStringArray(json, hero.getActiveEffectBadges());
        json.append('}');
    }

    private static void appendHandCards(StringBuilder json, Hero hero, List<Carte> cards) {
        for (int i = 0; i < cards.size(); i++) {
            if (i > 0) json.append(',');
            Carte card = cards.get(i);
            int effectiveCost = hero.getEffectiveCardCost(card);
            json.append('{');
            json.append("\"index\":").append(i).append(',');
            json.append("\"cost\":").append(effectiveCost).append(',');
            json.append("\"baseCost\":").append(card.getCout()).append(',');
            json.append("\"upgraded\":").append(card.isAmelioree()).append(',');
            field(json, "rarity", cardRarity(card)).append(',');
            field(json, "cardKind", cardKind(card)).append(',');
            field(json, "name", card.presentationAffichee()).append(',');
            json.append("\"playable\":").append(card instanceof CarteH);
            json.append('}');
        }
    }

    private static void appendRewardCards(StringBuilder json, List<Carte> cards) {
        for (int i = 0; i < cards.size(); i++) {
            if (i > 0) json.append(',');
            Carte card = cards.get(i);
            json.append('{');
            json.append("\"index\":").append(i).append(',');
            json.append("\"cost\":").append(card.getCout()).append(',');
            json.append("\"upgraded\":").append(card.isAmelioree()).append(',');
            field(json, "rarity", cardRarity(card)).append(',');
            field(json, "cardKind", cardKind(card)).append(',');
            field(json, "name", card.presentationAffichee()).append(',');
            json.append("\"playable\":").append(card instanceof CarteH);
            json.append('}');
        }
    }

    private static void appendRooms(StringBuilder json, List<Salle> route, int position, String phase) {
        for (int i = 0; i < route.size(); i++) {
            if (i > 0) json.append(',');
            Salle room = route.get(i);
            String type = room instanceof SalleBoss ? "boss"
                    : room instanceof SalleCombat ? "combat"
                    : room instanceof SalleRepos ? "rest"
                    : "event";
            String status = "victory".equals(phase) || i < position ? "done"
                    : i == position ? "current"
                    : "upcoming";
            json.append('{');
            json.append("\"index\":").append(i + 1).append(',');
            field(json, "type", type).append(',');
            field(json, "status", status);
            json.append('}');
        }
    }

    private static String cardRarity(Carte card) {
        if (!(card instanceof CarteH) || card instanceof Hallucination) {
            return "curse";
        }
        String simple = card.getClass().getSimpleName();
        switch (simple) {
            case "Gourdin":
            case "Invincible":
            case "Offrande":
            case "FormeDemoniaque":
                return "rare";
            case "Saignee":
            case "Hemokinesie":
            case "Uppercut":
            case "VoleeCoups":
            case "VoirRouge":
            case "Enflammer":
            case "Desarmement":
            case "OndeChoc":
            case "Tenacite":
                return "uncommon";
            default:
                return "common";
        }
    }

    private static String cardKind(Carte card) {
        if (!(card instanceof CarteH) || card instanceof Hallucination) {
            return "curse";
        }
        if (card instanceof Multicible) {
            return "aoe";
        }
        String simple = card.getClass().getSimpleName();
        switch (simple) {
            case "Defense":
            case "VagueFer":
            case "Invincible":
            case "Tenacite":
                return "defense";
            case "Saignee":
            case "VoirRouge":
            case "Enflammer":
            case "Desarmement":
            case "Offrande":
            case "FormeDemoniaque":
                return "skill";
            default:
                return "attack";
        }
    }

    private static void appendEvent(StringBuilder json, DungeonEvent event, Hero hero,
                                    boolean resolved, String outcomeMessage) {
        json.append('{');
        field(json, "id", event.getId()).append(',');
        field(json, "category", event.getCategory().getCode()).append(',');
        field(json, "categoryLabel", event.getCategory().getLabel()).append(',');
        field(json, "title", event.getTitle()).append(',');
        field(json, "description", event.getDescription()).append(',');
        field(json, "narrator", event.getNarratorLine()).append(',');
        json.append("\"resolved\":").append(resolved).append(',');
        json.append("\"outcome\":");
        if (outcomeMessage == null) {
            json.append("null");
        } else {
            quote(json, outcomeMessage);
        }
        json.append(",\"choices\":[");
        List<EventChoice> choices = event.getChoices();
        for (int i = 0; i < choices.size(); i++) {
            if (i > 0) json.append(',');
            EventChoice choice = choices.get(i);
            json.append('{');
            json.append("\"index\":").append(i).append(',');
            field(json, "label", choice.getLabel()).append(',');
            field(json, "detail", choice.getDetail()).append(',');
            json.append("\"coinCost\":").append(choice.getCoinCost()).append(',');
            json.append("\"available\":").append(!resolved && choice.isAvailable(hero));
            json.append('}');
        }
        json.append("]}");
    }

    private static void appendEntities(StringBuilder json, List<Entite> entities) {
        for (int i = 0; i < entities.size(); i++) {
            if (i > 0) json.append(',');
            Entite entity = entities.get(i);
            String tag = entity instanceof Hexaghost ? "Boss"
                    : entity instanceof Cultiste ? "Rituel"
                    : entity instanceof Machouilleur ? "Fauve"
                    : entity instanceof PSA || entity instanceof SA ? "Acide"
                    : entity instanceof PSP || entity instanceof SP ? "Piquant"
                    : "Hostile";
            json.append('{');
            json.append("\"index\":").append(i).append(',');
            field(json, "name", entity.getName()).append(',');
            field(json, "tag", tag).append(',');
            json.append("\"isBoss\":").append(entity instanceof Hexaghost).append(',');
            json.append("\"hp\":").append(entity.getPvnow()).append(',');
            json.append("\"maxHp\":").append(entity.getPvmax()).append(',');
            json.append("\"block\":").append(entity.getEtat().getBlock()).append(',');
            json.append("\"strength\":").append(entity.getEtat().getForce()).append(',');
            json.append("\"weak\":").append(entity.getEtat().getFaible()).append(',');
            json.append("\"vulnerable\":").append(entity.getEtat().getVuln());
            json.append('}');
        }
    }

    private static void appendStringArray(StringBuilder json, List<String> items) {
        json.append('[');
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) json.append(',');
            quote(json, items.get(i));
        }
        json.append(']');
    }

    private static StringBuilder field(StringBuilder json, String key, String value) {
        quote(json, key);
        json.append(':');
        quote(json, value);
        return json;
    }

    private static void quote(StringBuilder json, String value) {
        json.append('"');
        if (value != null) {
            for (int i = 0; i < value.length(); i++) {
                char character = value.charAt(i);
                if (character == '"' || character == '\\') {
                    json.append('\\').append(character);
                } else if (character == '\n') {
                    json.append("\\n");
                } else if (character == '\r') {
                    json.append("\\r");
                } else if (character == '\t') {
                    json.append("\\t");
                } else if (character < 0x20) {
                    json.append(String.format("\\u%04x", (int) character));
                } else {
                    json.append(character);
                }
            }
        }
        json.append('"');
    }
}
