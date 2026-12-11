package fr.projetpo;

import fr.projetpo.carte.Amnesie;
import fr.projetpo.carte.Carte;
import fr.projetpo.carte.Defense;
import fr.projetpo.carte.Frappe;
import fr.projetpo.carte.Gourdin;
import fr.projetpo.carte.Hallucination;
import fr.projetpo.carte.Heurt;
import fr.projetpo.carte.Honte;
import fr.projetpo.carte.Lourdeur;
import fr.projetpo.carte.Offrande;
import fr.projetpo.carte.VoleeCoups;
import fr.projetpo.event.DungeonEvent;
import fr.projetpo.event.EventCatalog;
import fr.projetpo.event.EventCategory;
import fr.projetpo.event.EventDifficultyProfile;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public final class EngineSmokeChecks {
    private EngineSmokeChecks() {
    }

    public static void main(String[] args) throws Exception {
        verifyHeroAndCardProperties();
        verifyDamageAndHealing();
        verifyDiscardReshuffle();
        verifyCombatTurn();
        verifyEventCatalogAndDifficultyScaling();
        verifyEventResolutionsAndCombatEffects();
        verifyWebServerEndpointsAndSessions();
        System.out.println("Vérifications du moteur, des événements et du serveur réussies.");
    }

    private static void verifyHeroAndCardProperties() {
        Hero hero = new Hero("Test");
        check(hero.getPvmax() == 70 && hero.getPvnow() == 70, "Les PV initiaux du héros doivent être cohérents.");
        check(hero.getEnergie() == 3, "Le héros doit commencer avec 3 points d'énergie.");
        check(new Frappe().getCout() == 1, "Le coût de Frappe doit être initialisé.");
        check(new Defense().getCout() == 1, "Le coût de Défense doit être initialisé.");
        check(new Heurt().getCout() == 2, "Le coût de Heurt doit être initialisé.");
        check(new Gourdin().getCout() == 3, "Le coût de Gourdin doit être initialisé.");
        check(new Offrande().getCout() == 0, "Offrande doit être gratuite.");
        check(new VoleeCoups().getCout() == 1 && new VoleeCoups().getExilable() == 1,
                "Volée de coups doit coûter 1 énergie et être exilée après usage.");
    }

    private static void verifyDamageAndHealing() {
        Hero target = new Hero("Cible");
        PSP attacker = new PSP();
        target.getEtat().setBlock(5);
        attacker.faireDegat(attacker, target, 10);
        check(target.getPvnow() == 65 && target.getEtat().getBlock() == 0,
                "Le blocage doit absorber les dégâts avant les PV.");

        target.setPvnow(70);
        attacker.getEtat().setFaible(1);
        attacker.faireDegat(attacker, target, 10);
        check(target.getPvnow() == 63, "La faiblesse doit réduire les dégâts de 25 %.");

        target.setPvnow(70);
        attacker.getEtat().setFaible(0);
        target.getEtat().setVuln(1);
        attacker.faireDegat(attacker, target, 10);
        check(target.getPvnow() == 55, "La vulnérabilité doit augmenter les dégâts de 50 %.");

        target.setPvnow(20);
        target.soigner(10);
        check(target.getPvnow() == 30, "Les soins doivent s'ajouter aux PV actuels.");
        target.soigner(100);
        check(target.getPvnow() == 70, "Les soins ne doivent pas dépasser les PV maximum.");
    }

    private static void verifyDiscardReshuffle() {
        Hero hero = new Hero("Pioche");
        for (int i = 0; i < 10; i++) hero.piocheHero();
        check(hero.getDeck().empty(), "Le deck de départ doit avoir été entièrement pioché.");
        for (fr.projetpo.carte.Carte card : new ArrayList<>(hero.getMain().getCartes())) {
            hero.getMain().remove(card);
            hero.getDefausse().add(card);
        }
        hero.piocheHero();
        check(hero.getMain().size() == 1 && hero.getDeck().size() == 9 && hero.getDefausse().empty(),
                "La défausse doit être remélangée avant de piocher.");
    }

    private static void verifyCombatTurn() {
        WebGameSession session = new WebGameSession();
        session.start("Test", 2);
        check(session.stateJson().contains("\"phase\":\"combat\""), "Une partie doit commencer en combat.");
        session.playCard(0, 0);
        check(!session.stateJson().contains("\"energy\":3"), "Une carte doit consommer son coût en énergie.");
        session.endTurn();
        check(session.stateJson().contains("\"turn\":2"), "Le tour suivant doit être correctement initialisé.");
    }

    private static void verifyEventCatalogAndDifficultyScaling() {
        check(EventCatalog.allEvents().size() == 15, "Le catalogue doit contenir les 15 événements.");
        for (EventCategory category : EventCategory.values()) {
            check(!EventCatalog.byCategory(category).isEmpty(),
                    "Chaque catégorie d'événement doit contenir au moins un événement : " + category);
        }

        // Vérifier l'augmentation du nombre de salles d'événements selon la difficulté
        Chemin easy = new Chemin();
        easy.easy();
        Chemin mid = new Chemin();
        mid.mid();
        Chemin hard = new Chemin();
        hard.hard();
        long easyEvents = easy.getRoute().stream().filter(s -> s instanceof SalleChance).count();
        long midEvents = mid.getRoute().stream().filter(s -> s instanceof SalleChance).count();
        long hardEvents = hard.getRoute().stream().filter(s -> s instanceof SalleChance).count();
        check(easyEvents < midEvents && midEvents < hardEvents,
                "Le nombre de salles d'événements doit croître avec la difficulté.");

        // Vérifier l'augmentation statistique des événements risqués (Piège + Malédiction)
        EventDifficultyProfile p1 = EventDifficultyProfile.forDifficulty(1);
        EventDifficultyProfile p2 = EventDifficultyProfile.forDifficulty(2);
        EventDifficultyProfile p3 = EventDifficultyProfile.forDifficulty(3);
        check(p1.getRiskWeight() < p2.getRiskWeight() && p2.getRiskWeight() < p3.getRiskWeight(),
                "La proportion de pièges/malédictions doit croître avec la difficulté.");

        Random rngEasy = new Random(42);
        Random rngHard = new Random(42);
        int easyRisky = 0;
        int hardRisky = 0;
        for (int i = 0; i < 1000; i++) {
            EventCategory c1 = EventCatalog.pickEvent(1, Set.of(), rngEasy).getCategory();
            EventCategory c3 = EventCatalog.pickEvent(3, Set.of(), rngHard).getCategory();
            if (c1 == EventCategory.TRAP || c1 == EventCategory.CURSE) easyRisky++;
            if (c3 == EventCategory.TRAP || c3 == EventCategory.CURSE) hardRisky++;
        }
        check(hardRisky > easyRisky + 150,
                "La difficulté Survivant doit déclencher nettement plus d'événements risqués qu'Éclaireur.");

        // Vérifier l'absence de doublon dans une partie tant que le catalogue n'est pas épuisé
        Set<String> seen = new HashSet<>();
        Random rngUnique = new Random(7);
        for (int i = 0; i < 15; i++) {
            DungeonEvent picked = EventCatalog.pickEvent(2, seen, rngUnique);
            check(seen.add(picked.getId()), "Les événements ne doivent pas se répéter avant épuisement du catalogue.");
        }
    }

    private static void verifyEventResolutionsAndCombatEffects() {
        // 1. Rencontre : Chevalier Coincé (voler sa bourse -> +30 pièces + Honte ; aider -> bouclier)
        WebGameSession session = new WebGameSession(new Random(1));
        session.start("Testeur", 2);
        Hero hero = session.getHeroForTest();
        session.triggerEventForTest(EventCatalog.byId("chevalier-coince"));
        check(session.stateJson().contains("\"category\":\"encounter\""), "Le JSON doit exposer la catégorie d'événement.");
        session.chooseEvent(1);
        check(hero.getCoin() == 30, "Fouiller la bourse du chevalier doit rapporter 30 pièces.");
        check(hero.getDeck().getCartes().stream().anyMatch(c -> c instanceof Honte),
                "Fouiller la bourse doit ajouter la malédiction Honte.");
        check(session.stateJson().contains("\"resolved\":true"), "L'événement doit être marqué résolu après choix.");

        // 2. Rencontre : Marchand Gobelin (vérifie le coût en pièces et la Confusion au prochain combat)
        session.triggerEventForTest(EventCatalog.byId("gobelin-myope"));
        hero.setPvnow(50);
        session.chooseEvent(0); // coûte 15 pièces, il en a 30
        check(hero.getCoin() == 15 && hero.getPvnow() == 65,
                "La potion miracle doit coûter 15 pièces et soigner 15 PV.");

        // 3. Piège : Nuage de Spores (carte rare + Hallucination exilable)
        int deckBeforeSpores = hero.getDeck().size();
        session.triggerEventForTest(EventCatalog.byId("spores-euphorisantes"));
        session.chooseEvent(1);
        check(hero.getDeck().size() == deckBeforeSpores + 2,
                "Inhaler les spores doit ajouter 1 carte rare et 1 Hallucination.");
        check(hero.getDeck().getCartes().stream().anyMatch(c -> c instanceof Hallucination && c.getExilable() == 1),
                "Hallucination doit être présente et exilable.");

        // 4. Piège : Coffre Mimique (ration -> améliore une carte)
        session.triggerEventForTest(EventCatalog.byId("coffre-mimique"));
        session.chooseEvent(1); // coûte 10 pièces (15 -> 5)
        check(hero.getCoin() == 5, "La ration pour le coffre mimique doit coûter 10 pièces.");
        check(hero.getDeck().getCartes().stream().anyMatch(Carte::isAmelioree),
                "Le coffre mimique doit améliorer une carte du deck.");

        // 5. Bénédictions : Ambroisie (+8 PV max) + Lanterne (+2 pioche T1) + Dé à 7 faces (1re carte gratuite)
        session.triggerEventForTest(EventCatalog.byId("ambroisie-profondeurs"));
        session.chooseEvent(0);
        check(hero.getPvmax() == 78 && hero.getPvnow() == 73,
                "L'Ambroisie doit augmenter les PV max de 8 et soigner 8 PV.");

        session.triggerEventForTest(EventCatalog.byId("lanterne-veilleur"));
        session.chooseEvent(0);
        check(hero.getExtraTurn1Draw() == 2, "La Lanterne doit octroyer +2 cartes piochées au tour 1.");

        session.triggerEventForTest(EventCatalog.byId("de-sept-faces"));
        session.chooseEvent(0);
        check(hero.hasSevenSidedDie(), "Le Dé à Sept Faces doit être actif sur le héros.");

        // 6. Malédictions : Anneau Berserker + Bourse Sans Fond + Grimoire des Murmures
        session.triggerEventForTest(EventCatalog.byId("anneau-berserker"));
        session.chooseEvent(0);
        check(hero.getPermanentStrengthBonus() == 3 && hero.getEndTurnSelfDamage() == 2,
                "L'Anneau du Berserker doit donner +3 Force permanente et 2 dégâts de fin de tour.");

        session.triggerEventForTest(EventCatalog.byId("bourse-sans-fond"));
        session.chooseEvent(0);
        check(hero.getCoin() == 65 && hero.getDeck().getCartes().stream().anyMatch(c -> c instanceof Lourdeur),
                "La Bourse Sans Fond doit ajouter 60 pièces et la carte Lourdeur.");

        int maxHpBeforeGrimoire = hero.getPvmax();
        session.triggerEventForTest(EventCatalog.byId("grimoire-murmures"));
        session.chooseEvent(0);
        check(hero.getPvmax() == maxHpBeforeGrimoire - 10, "Le Grimoire doit réduire les PV max de 10.");
        check(hero.getDeck().getCartes().stream().anyMatch(c -> c instanceof Amnesie),
                "Le Grimoire doit ajouter la carte Amnésie.");

        // 7. Vérifier les effets en combat : Lanterne (7 cartes piochées), Bourse (-1 énergie T1 -> 2),
        // Dé à 7 faces (1re carte coûte 0), Anneau (+3 Force et -2 PV en fin de tour)
        hero.getMain().vider();
        hero.getDeck().melange(hero.getDeck(), hero.getDefausse());
        hero.prepareForCombat(new Random(2));
        check(hero.getMain().size() == 7 || hero.getExile().size() > 0,
                "La Lanterne doit faire piocher 7 cartes (sauf si Amnésie en a exilé une).");
        check(hero.getEnergie() == 2, "La Bourse Sans Fond doit réduire l'énergie du tour 1 de 3 à 2.");
        check(hero.getEtat().getForce() >= 3, "La Force permanente de l'Anneau doit être appliquée au début du combat.");
        check(hero.isFirstCardFreeThisCombat(), "Le Dé à Sept Faces doit rendre la première carte gratuite.");
        Carte playable = hero.getMain().getCartes().stream()
                .filter(c -> c instanceof fr.projetpo.carte.CarteH)
                .findFirst().orElseThrow();
        check(hero.getEffectiveCardCost(playable) == 0, "Le coût effectif de la 1re carte doit être 0.");
        int hpBeforeEndTurn = hero.getPvnow();
        hero.applyEndOfTurnEventEffects();
        check(hero.getPvnow() == hpBeforeEndTurn - 2,
                "L'Anneau du Berserker doit infliger 2 dégâts en fin de tour.");

        // 8. Piège : Plafond Instable (sprint -> -7 PV et saute la salle suivante)
        WebGameSession skipSession = new WebGameSession(new Random(3));
        skipSession.start("Coureur", 2);
        int startPos = skipSession.getPositionForTest();
        skipSession.triggerEventForTest(EventCatalog.byId("plafond-instable"));
        skipSession.chooseEvent(0);
        check(skipSession.getHeroForTest().getPvnow() == 63, "Sprinter sous les gravats doit infliger 7 dégâts.");
        skipSession.continueEvent();
        check(skipSession.getPositionForTest() == startPos + 2,
                "Sprinter sous les gravats doit permettre de sauter la salle suivante.");

        // 9. Vérifier la carte Amnésie à la pioche (exile une carte aléatoire de la main)
        Hero amnesiaHero = new Hero("Oubli");
        amnesiaHero.getDeck().vider();
        amnesiaHero.getDefausse().vider();
        amnesiaHero.getMain().vider();
        amnesiaHero.getMain().add(new Frappe());
        amnesiaHero.getDeck().add(new Amnesie());
        amnesiaHero.piocheHero();
        check(amnesiaHero.getExile().size() == 1 && amnesiaHero.getMain().size() == 1,
                "Piocher Amnésie doit exiler une carte aléatoire déjà en main.");
    }

    private static void verifyWebServerEndpointsAndSessions() throws Exception {
        WebServer server = new WebServer("127.0.0.1", 0);
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getPort();
            HttpClient clientA = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpClient clientB = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
            HttpClient statelessClient = HttpClient.newHttpClient();

            HttpResponse<String> health = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/health")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            check(health.statusCode() == 200 && health.body().contains("\"status\":\"ok\""),
                    "GET /health doit renvoyer 200 OK.");

            HttpResponse<Void> headRoot = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/"))
                            .method("HEAD", HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.discarding());
            check(headRoot.statusCode() == 200, "HEAD / doit renvoyer 200 OK.");

            HttpResponse<Void> favicon = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/favicon.ico")).GET().build(),
                    HttpResponse.BodyHandlers.discarding());
            check(favicon.statusCode() == 204, "GET /favicon.ico doit renvoyer 204.");

            HttpResponse<byte[]> bgAsset = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/assets/dungeon_arena_bg.jpg")).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            check(bgAsset.statusCode() == 200
                            && bgAsset.headers().firstValue("Content-Type").orElse("").equals("image/jpeg")
                            && bgAsset.body().length > 1000
                            && (bgAsset.body()[0] & 0xFF) == 0xFF && (bgAsset.body()[1] & 0xFF) == 0xD8,
                    "GET /assets/dungeon_arena_bg.jpg doit servir une image JPEG valide.");

            HttpResponse<Void> invalidAsset = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/assets/..%2Findex.html")).GET().build(),
                    HttpResponse.BodyHandlers.discarding());
            check(invalidAsset.statusCode() == 404, "Les chemins invalides sous /assets doivent renvoyer 404.");

            HttpResponse<String> initialState = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/state")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            check(initialState.statusCode() == 200 && initialState.body().contains("\"phase\":\"title\""),
                    "GET /api/state sans cookie doit renvoyer l'écran titre.");

            HttpResponse<String> playWithoutSession = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/play"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"card\":0,\"target\":0}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            check(playWithoutSession.statusCode() == 400,
                    "POST /api/play sans session doit renvoyer 400.");

            HttpResponse<String> eventWithoutSession = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/event"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"choice\":0}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            check(eventWithoutSession.statusCode() == 400,
                    "POST /api/event sans session doit renvoyer 400.");

            HttpResponse<String> startA = clientA.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/start"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"Alice\",\"difficulty\":1}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            check(startA.statusCode() == 200 && startA.body().contains("\"name\":\"Alice\""),
                    "Le client A doit démarrer sa partie sous le nom Alice.");
            check(startA.body().contains("\"rooms\":[") && startA.body().contains("\"deckCards\":[")
                            && startA.body().contains("\"exileSize\":") && startA.body().contains("\"rarity\":"),
                    "L'état JSON doit exposer la frise des salles, les piles du deck et la rareté des cartes.");
            check(startA.headers().firstValue("Set-Cookie").orElse("").contains("PROFONDEURS_SESSION="),
                    "POST /api/start doit définir le cookie de session.");

            HttpResponse<String> startB = clientB.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/start"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"BobAvecUnNomBeaucoupTropLongPourLaLimite\",\"difficulty\":2}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            check(startB.statusCode() == 200 && startB.body().contains("\"name\":\"BobAvecUnNomBeaucoupTrop\""),
                    "Le nom du héros doit être tronqué à 24 caractères côté serveur.");

            HttpResponse<String> startHttps = statelessClient.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/start"))
                            .header("Content-Type", "application/json")
                            .header("X-Forwarded-Proto", "https")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"Claire\",\"difficulty\":1}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            check(startHttps.headers().firstValue("Set-Cookie").orElse("").contains("; Secure"),
                    "Le cookie doit être marqué Secure derrière un proxy HTTPS.");

            HttpResponse<String> stateA = clientA.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/state")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            HttpResponse<String> stateB = clientB.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/state")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            check(stateA.body().contains("\"name\":\"Alice\"") && !stateA.body().contains("BobAvecUnNomBeaucoupTrop"),
                    "La session du client A doit rester isolée de celle du client B.");
            check(stateB.body().contains("\"name\":\"BobAvecUnNomBeaucoupTrop\"") && !stateB.body().contains("\"name\":\"Alice\""),
                    "La session du client B doit rester isolée de celle du client A.");
        } finally {
            server.stop();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
