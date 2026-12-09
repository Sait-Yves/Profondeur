package fr.projetpo.event;

import java.util.Random;

public final class EventDifficultyProfile {
    private final int difficulty;
    private final int blessingWeight;
    private final int encounterWeight;
    private final int trapWeight;
    private final int curseWeight;

    public EventDifficultyProfile(int difficulty, int blessingWeight, int encounterWeight, int trapWeight, int curseWeight) {
        if (blessingWeight < 0 || encounterWeight < 0 || trapWeight < 0 || curseWeight < 0) {
            throw new IllegalArgumentException("Les poids de probabilité doivent être positifs.");
        }
        int total = blessingWeight + encounterWeight + trapWeight + curseWeight;
        if (total <= 0) {
            throw new IllegalArgumentException("La somme des poids doit être strictement positive.");
        }
        this.difficulty = difficulty;
        this.blessingWeight = blessingWeight;
        this.encounterWeight = encounterWeight;
        this.trapWeight = trapWeight;
        this.curseWeight = curseWeight;
    }

    public static EventDifficultyProfile forDifficulty(int difficulty) {
        if (difficulty <= 1) {
            return new EventDifficultyProfile(1, 35, 40, 15, 10);
        }
        if (difficulty == 2) {
            return new EventDifficultyProfile(2, 25, 35, 25, 15);
        }
        return new EventDifficultyProfile(3, 15, 25, 35, 25);
    }

    public int getDifficulty() {
        return difficulty;
    }

    public int getBlessingWeight() {
        return blessingWeight;
    }

    public int getEncounterWeight() {
        return encounterWeight;
    }

    public int getTrapWeight() {
        return trapWeight;
    }

    public int getCurseWeight() {
        return curseWeight;
    }

    public int getRiskWeight() {
        return trapWeight + curseWeight;
    }

    public int getTotalWeight() {
        return blessingWeight + encounterWeight + trapWeight + curseWeight;
    }

    public EventCategory pickCategory(Random random) {
        int roll = random.nextInt(getTotalWeight());
        if (roll < blessingWeight) {
            return EventCategory.BLESSING;
        }
        roll -= blessingWeight;
        if (roll < encounterWeight) {
            return EventCategory.ENCOUNTER;
        }
        roll -= encounterWeight;
        if (roll < trapWeight) {
            return EventCategory.TRAP;
        }
        return EventCategory.CURSE;
    }
}
