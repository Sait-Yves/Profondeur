package fr.projetpo;

import fr.projetpo.carte.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class Hero extends Entite {
    private Deck main;
    private Deck defausse;
    private Deck exile;
    private int demoniaque;
    private int coin;
    private Salle salle;

    // Reliques et modificateurs permanents issus des événements
    private final List<String> relics = new ArrayList<>();
    private int permanentStrengthBonus;
    private int extraTurn1Draw;
    private boolean hasSevenSidedDie;
    private int endTurnSelfDamage;
    private int permanentTurn1EnergyDelta;

    // Effets temporaires pour le(s) prochain(s) combat(s)
    private int knightShieldCombatsRemaining;
    private int nextCombatTurn1EnergyDelta;
    private int nextCombatMaxEnergyBonus;
    private int nextCombatStrengthBonus;
    private boolean nextCombatNoBlockTurn1;
    private int nextCombatPoisonTurns;
    private boolean nextCombatConfusion;

    // État dynamique du combat courant
    private boolean firstCardFreeThisCombat;
    private boolean blockDisabledThisTurn;
    private int currentCombatMaxEnergy = 3;
    private int activePoisonTurns;
    private final List<String> pendingCombatLogs = new ArrayList<>();

    public int getCoin() {
        return coin;
    }

    public void setCoin(int coin) {
        this.coin = Math.max(0, coin);
    }

    public int getDemoniaque() {
        return demoniaque;
    }

    public void setDemoniaque(int demoniaque) {
        this.demoniaque = demoniaque;
    }

    public Salle getSalle() {
        return salle;
    }

    public void setSalle(Salle salle) {
        this.salle = salle;
    }

    public List<String> getRelics() {
        return Collections.unmodifiableList(relics);
    }

    public void addRelic(String relicName) {
        if (relicName != null && !relicName.isBlank() && !relics.contains(relicName)) {
            relics.add(relicName);
        }
    }

    public void addPermanentStrengthBonus(int amount) {
        this.permanentStrengthBonus += amount;
    }

    public int getPermanentStrengthBonus() {
        return permanentStrengthBonus;
    }

    public void addExtraTurn1Draw(int cards) {
        this.extraTurn1Draw += cards;
    }

    public int getExtraTurn1Draw() {
        return extraTurn1Draw;
    }

    public void grantSevenSidedDie() {
        this.hasSevenSidedDie = true;
    }

    public boolean hasSevenSidedDie() {
        return hasSevenSidedDie;
    }

    public void addEndTurnSelfDamage(int damage) {
        this.endTurnSelfDamage += damage;
    }

    public int getEndTurnSelfDamage() {
        return endTurnSelfDamage;
    }

    public void addPermanentTurn1EnergyDelta(int delta) {
        this.permanentTurn1EnergyDelta += delta;
    }

    public void grantKnightShield(int combats) {
        this.knightShieldCombatsRemaining += combats;
    }

    public int getKnightShieldCombatsRemaining() {
        return knightShieldCombatsRemaining;
    }

    public void addNextCombatTurn1EnergyDelta(int delta) {
        this.nextCombatTurn1EnergyDelta += delta;
    }

    public void addNextCombatMaxEnergyBonus(int bonus) {
        this.nextCombatMaxEnergyBonus += bonus;
    }

    public void addNextCombatStrengthBonus(int bonus) {
        this.nextCombatStrengthBonus += bonus;
    }

    public void setNextCombatNoBlockTurn1(boolean noBlock) {
        this.nextCombatNoBlockTurn1 = noBlock;
    }

    public void addNextCombatPoisonTurns(int turns) {
        this.nextCombatPoisonTurns += turns;
    }

    public void setNextCombatConfusion(boolean confusion) {
        this.nextCombatConfusion = confusion;
    }

    public boolean isFirstCardFreeThisCombat() {
        return firstCardFreeThisCombat;
    }

    public boolean isBlockDisabledThisTurn() {
        return blockDisabledThisTurn;
    }

    public int getCurrentCombatMaxEnergy() {
        return currentCombatMaxEnergy;
    }

    public int getActivePoisonTurns() {
        return activePoisonTurns;
    }

    public List<String> getActiveEffectBadges() {
        List<String> badges = new ArrayList<>();
        if (activePoisonTurns > 0) badges.add("Poison " + activePoisonTurns + "t");
        if (blockDisabledThisTurn) badges.add("Blocage interdit (tour 1)");
        if (firstCardFreeThisCombat) badges.add("1re carte gratuite");
        if (knightShieldCombatsRemaining > 0) badges.add("Bouclier chevalier (" + knightShieldCombatsRemaining + " combats)");
        if (nextCombatPoisonTurns > 0) badges.add("Poison au prochain combat");
        if (nextCombatConfusion) badges.add("Confusion au prochain combat");
        if (nextCombatMaxEnergyBonus > 0) badges.add("+" + nextCombatMaxEnergyBonus + " Énergie max (prochain combat)");
        if (nextCombatTurn1EnergyDelta != 0) {
            badges.add((nextCombatTurn1EnergyDelta > 0 ? "+" : "") + nextCombatTurn1EnergyDelta + " Énergie tour 1 (prochain combat)");
        }
        if (nextCombatStrengthBonus > 0) badges.add("+" + nextCombatStrengthBonus + " Force (prochain combat)");
        if (nextCombatNoBlockTurn1) badges.add("0 Blocage tour 1 (prochain combat)");
        return badges;
    }

    public List<String> drainCombatLogs() {
        List<String> logs = new ArrayList<>(pendingCombatLogs);
        pendingCombatLogs.clear();
        return logs;
    }

    public Hero(String name) {
        super();
        this.name = name == null || name.trim().isEmpty() ? "Aventurier" : name.trim();
        this.pvmax = 70;
        this.exile = new Deck();
        this.main = new Deck();
        main.setName("main");
        this.defausse = new Deck();
        defausse.setName("defausse");
        deck.add(new Frappe());
        deck.add(new Frappe());
        deck.add(new Frappe());
        deck.add(new Frappe());
        deck.add(new Frappe());
        deck.add(new Defense());
        deck.add(new Defense());
        deck.add(new Defense());
        deck.add(new Defense());
        deck.add(new Heurt());
        this.energie = 3;
        this.pvnow = this.pvmax;
    }

    public int getEffectiveCardCost(Carte card) {
        if (card == null) {
            return 0;
        }
        if (card instanceof CarteH && firstCardFreeThisCombat) {
            return 0;
        }
        return card.getCoutEffectif();
    }

    public boolean hasDefenseInDeck() {
        for (Carte card : deck.getCartes()) {
            if (card instanceof Defense) return true;
        }
        for (Carte card : main.getCartes()) {
            if (card instanceof Defense) return true;
        }
        for (Carte card : defausse.getCartes()) {
            if (card instanceof Defense) return true;
        }
        return false;
    }

    public Carte upgradeRandomCard(Random random) {
        List<Carte> candidates = new ArrayList<>();
        for (Carte card : deck.getCartes()) {
            if (card.peutEtreAmelioree()) {
                candidates.add(card);
            }
        }
        for (Carte card : defausse.getCartes()) {
            if (card.peutEtreAmelioree()) {
                candidates.add(card);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        Carte chosen = candidates.get(random.nextInt(candidates.size()));
        chosen.ameliorer();
        return chosen;
    }

    public void resetTemporaryCardCosts() {
        for (Carte card : deck.getCartes()) card.setCoutTemporaire(0);
        for (Carte card : main.getCartes()) card.setCoutTemporaire(0);
        for (Carte card : defausse.getCartes()) card.setCoutTemporaire(0);
        for (Carte card : exile.getCartes()) card.setCoutTemporaire(0);
    }

    public void prepareForCombat(Random random) {
        pendingCombatLogs.clear();
        resetTemporaryCardCosts();

        currentCombatMaxEnergy = Math.max(1, 3 + nextCombatMaxEnergyBonus);
        int turn1Energy = Math.max(0, currentCombatMaxEnergy + permanentTurn1EnergyDelta + nextCombatTurn1EnergyDelta);
        setEnergie(turn1Energy);

        int totalStrengthGain = permanentStrengthBonus + nextCombatStrengthBonus;
        if (totalStrengthGain != 0) {
            etat.setForce(Math.max(0, etat.getForce() + totalStrengthGain));
        }

        blockDisabledThisTurn = nextCombatNoBlockTurn1;
        if (blockDisabledThisTurn) {
            etat.setBlock(0);
            pendingCombatLogs.add("Bilan comptable contesté : impossible de bloquer au tour 1.");
        } else {
            int startingBlock = 0;
            if (knightShieldCombatsRemaining > 0) {
                startingBlock += 10;
                knightShieldCombatsRemaining--;
                pendingCombatLogs.add("Le bouclier du chevalier vous octroie +10 Blocage.");
            }
            etat.setBlock(startingBlock);
        }

        firstCardFreeThisCombat = hasSevenSidedDie;
        if (firstCardFreeThisCombat) {
            pendingCombatLogs.add("Le Dé à Sept Faces rend votre première carte gratuite.");
        }

        activePoisonTurns = nextCombatPoisonTurns;
        if (activePoisonTurns > 0) {
            pendingCombatLogs.add("Le poison de la marmite vous ronge (" + activePoisonTurns + " tours).");
        }

        boolean applyConfusion = nextCombatConfusion;

        // Consommation des modificateurs "prochain combat"
        nextCombatTurn1EnergyDelta = 0;
        nextCombatMaxEnergyBonus = 0;
        nextCombatStrengthBonus = 0;
        nextCombatNoBlockTurn1 = false;
        nextCombatPoisonTurns = 0;
        nextCombatConfusion = false;

        int drawCount = 5 + extraTurn1Draw;
        for (int i = 0; i < drawCount; i++) {
            piocheHero();
        }
        if (extraTurn1Draw > 0) {
            pendingCombatLogs.add("La Lanterne du Veilleur éclaire votre main (+" + extraTurn1Draw + " cartes piochées).");
        }

        if (applyConfusion) {
            List<Carte> playableInHand = new ArrayList<>();
            for (Carte card : main.getCartes()) {
                if (card instanceof CarteH) {
                    playableInHand.add(card);
                }
            }
            if (!playableInHand.isEmpty()) {
                Carte confused = playableInHand.get(random.nextInt(playableInHand.size()));
                confused.setCoutTemporaire(confused.getCoutTemporaire() + 1);
                pendingCombatLogs.add("Confusion : " + confused.presentationAffichee() + " coûte +1 énergie pendant ce combat.");
            }
        }
    }

    public void applyEndOfTurnEventEffects() {
        if (activePoisonTurns > 0 && alive()) {
            setPvnow(getPvnow() - 2);
            activePoisonTurns--;
            pendingCombatLogs.add("Le poison vous inflige 2 dégâts.");
        }
        if (endTurnSelfDamage > 0 && alive()) {
            setPvnow(getPvnow() - endTurnSelfDamage);
            pendingCombatLogs.add("L'Anneau du Berserker Hémophile vous coûte " + endTurnSelfDamage + " PV.");
        }
        blockDisabledThisTurn = false;
    }

    public void beginNextTurn() {
        blockDisabledThisTurn = false;
        setEnergie(currentCombatMaxEnergy);
        for (int i = 0; i < 5; i++) {
            piocheHero();
        }
    }

    public void finishCombatCleanup() {
        resetTemporaryCardCosts();
        firstCardFreeThisCombat = false;
        blockDisabledThisTurn = false;
        activePoisonTurns = 0;
        currentCombatMaxEnergy = 3;
    }

    public void piocheHero() {
        Carte res = deck.pioche();
        if (res == null) {
            if (defausse.empty()) {
                return;
            }
            deck.melange(deck, defausse);
            res = deck.pioche();
        }
        if (res == null) {
            return;
        }
        if (res instanceof Pollution || res instanceof Plaie) {
            etat.setFaible(etat.getFaible() + 1); // debuff
        }
        if (res instanceof Amnesie && !main.empty()) {
            List<Carte> currentHand = main.getCartes();
            Carte forgotten = currentHand.get(new Random().nextInt(currentHand.size()));
            main.remove(forgotten);
            exile.add(forgotten);
            pendingCombatLogs.add("Amnésie : vous oubliez « " + forgotten.presentationAffichee() + " » (exilée).");
        }
        main.add(res);
    }

    public void soigner(int soins) {
        if (soins > 0) {
            setPvnow(pvnow + soins);
        }
    }

    public void action(Carte z, Hero a, Entite b) {
        if (z == null || !(z instanceof CarteH) || !main.contains(z)) {
            return;
        }
        int effectiveCost = getEffectiveCardCost(z);
        if (effectiveCost > energie) {
            return;
        }
        boolean usedFreeDie = firstCardFreeThisCombat;
        etat.setForce(etat.getForce() + demoniaque);
        if (z instanceof Multicible && salle != null) {
            ArrayList<Entite> livingEnemies = new ArrayList<>();
            for (Entite enemy : salle.getGang()) {
                if (enemy.alive()) {
                    livingEnemies.add(enemy);
                }
            }
            ((Multicible) z).effetMultiple(a, livingEnemies);
        }
        z.effet(a, b);
        int energyDelta = z.getCout() - effectiveCost;
        if (energyDelta != 0) {
            setEnergie(Math.max(0, getEnergie() + energyDelta));
        }
        if (usedFreeDie) {
            firstCardFreeThisCombat = false;
        }
        if (blockDisabledThisTurn) {
            etat.setBlock(0);
        }
        main.remove(z);
        if (z.getExilable() == 1) exile.add(z);
        else defausse.add(z);
        a.etat.statutBaisse(a);
    }

    public Deck getMain() {
        return main;
    }

    public void setMain(Deck main) {
        this.main = main;
    }

    public Deck getDefausse() {
        return defausse;
    }

    public Deck getExile() {
        return exile;
    }
}
