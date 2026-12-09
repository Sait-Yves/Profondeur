package fr.projetpo.event;

import fr.projetpo.Hero;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Predicate;

public final class EventChoice {
    private final String label;
    private final String detail;
    private final int coinCost;
    private final Predicate<Hero> availability;
    private final BiFunction<Hero, Random, EventOutcome> resolver;

    public EventChoice(String label, String detail, int coinCost, BiFunction<Hero, Random, EventOutcome> resolver) {
        this(label, detail, coinCost, hero -> hero.getCoin() >= coinCost, resolver);
    }

    public EventChoice(String label, String detail, int coinCost, Predicate<Hero> availability,
                       BiFunction<Hero, Random, EventOutcome> resolver) {
        this.label = label;
        this.detail = detail;
        this.coinCost = coinCost;
        this.availability = availability;
        this.resolver = resolver;
    }

    public String getLabel() {
        return label;
    }

    public String getDetail() {
        return detail;
    }

    public int getCoinCost() {
        return coinCost;
    }

    public boolean isAvailable(Hero hero) {
        return hero != null && hero.getCoin() >= coinCost && availability.test(hero);
    }

    public EventOutcome resolve(Hero hero, Random random) {
        if (!isAvailable(hero)) {
            if (coinCost > 0 && hero.getCoin() < coinCost) {
                throw new IllegalArgumentException("Il te faut " + coinCost + " pièces pour ce choix... sale pauvre.");
            }
            throw new IllegalArgumentException("Tu ne remplis pas les conditions pour ce choix.");
        }
        return resolver.apply(hero, random);
    }
}
