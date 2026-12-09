package fr.projetpo;

import fr.projetpo.carte.Defense;
import fr.projetpo.carte.Frappe;
import fr.projetpo.carte.Gourdin;
import fr.projetpo.carte.Heurt;
import fr.projetpo.carte.Offrande;
import fr.projetpo.carte.VoleeCoups;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;

public final class EngineSmokeChecks {
    private EngineSmokeChecks() {
    }

    public static void main(String[] args) throws Exception {
        verifyHeroAndCardProperties();
        verifyDamageAndHealing();
        verifyDiscardReshuffle();
        verifyCombatTurn();
        verifyWebServerEndpointsAndSessions();
        System.out.println("Vérifications du moteur et du serveur réussies.");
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

            HttpResponse<String> startA = clientA.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/start"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"Alice\",\"difficulty\":1}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            check(startA.statusCode() == 200 && startA.body().contains("\"name\":\"Alice\""),
                    "Le client A doit démarrer sa partie sous le nom Alice.");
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
