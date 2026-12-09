# Les profondeurs

**Les profondeurs** est un jeu de cartes et d'aventure solo (roguelike deck-builder) réalisé en Java. Le joueur traverse un donjon composé de combats, de salles de repos et de rencontres. Il doit gérer sa santé, son énergie et ses pièces, jouer ses cartes au bon moment et choisir une récompense après ses victoires.

Le projet repose sur un moteur de jeu en **Java 17 pur** (sans framework externe ni base de données) et une interface web en **HTML, CSS et JavaScript**. Un serveur HTTP intégré expose l'interface ainsi qu'une API JSON avec gestion de sessions isolées par cookie, permettant de jouer aussi bien en local qu'en ligne via un conteneur **Docker** déployé sur **Render**.

## Fonctionnalités

- Choix du nom du héros et de trois niveaux de difficulté.
- Parcours de donjons de longueurs différentes, avec des combats, des événements et des feux de camp.
- Combats au tour par tour : pioche de cartes, gestion de l'énergie, choix des cibles et fin de tour.
- Plusieurs catégories de cartes : attaque, défense, effets de statut et effets de zone.
- Ennemis dotés de comportements et de caractéristiques différents, ainsi qu'un combat de boss.
- Gestion de la vie, du blocage, de la force, des altérations, de la défausse et des cartes exilées.
- Récompenses de combat, pièces et options de repos.
- Interface adaptative (ordinateur et téléphone) avec journal d'expédition et parties multi-visiteurs isolées par cookie de session.

## Architecture & fonctionnement en ligne (Render)

```text
Navigateur du joueur
   │  HTTPS (port 443 — certificat TLS automatique Let's Encrypt)
   ▼
Reverse Proxy Render
   │  HTTP interne + X-Forwarded-Proto: https
   ▼
Conteneur Docker (Linux Alpine + JRE 17)
   ├── GET /, /styles.css, /app.js   → interface web embarquée dans le JAR
   ├── GET /health                   → sonde de disponibilité (healthcheck)
   └── GET/POST /api/* (JSON)        → moteur Java + sessions isolées en RAM par cookie
```

- **Build Docker multi-étapes** ([Dockerfile](Dockerfile)) :
  1. Étape `build` (`maven:3.9-eclipse-temurin-17-alpine`) : compile les sources, emballe `web/` dans le JAR exécutable et exécute les tests de fumée (`EngineSmokeChecks`).
  2. Étape `runtime` (`eclipse-temurin:17-jre-alpine`) : image finale légère exécutant uniquement `/app/app.jar` sous un utilisateur non-root, avec des limites mémoire adaptées au conteneur (`-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0`).
- **Sessions isolées** : chaque joueur reçoit un cookie `PROFONDEURS_SESSION` (`HttpOnly`, `SameSite=Lax`, et `Secure` en HTTPS). Les sessions inactives expirent automatiquement après 60 minutes.
- **Déploiement continu (CI/CD)** : chaque `git push` déclenche automatiquement un build et un redéploiement sur Render via [render.yaml](render.yaml).

## Prérequis (exécution locale)

- Java 17 ou version ultérieure.
- Maven 3.8 ou version ultérieure (ou Docker).

## Compiler et lancer en local

Depuis la racine du dépôt, dans PowerShell :

```powershell
mvn clean package
java -jar target\les-profondeurs-1.0.0.jar
```

Ouvrez [http://127.0.0.1:8080](http://127.0.0.1:8080) dans votre navigateur. Le serveur doit rester lancé pendant la partie ; arrêtez-le avec `Ctrl+C`.

Le serveur écoute par défaut sur `0.0.0.0` et lit automatiquement les variables d'environnement `PORT` (défaut `8080`) et `HOST` (défaut `0.0.0.0`). Pour utiliser un autre port en argument :

```powershell
java -jar target\les-profondeurs-1.0.0.jar 9090
```

Puis ouvrez [http://127.0.0.1:9090](http://127.0.0.1:9090).

### Lancer avec Docker (optionnel)

```powershell
docker build -t les-profondeurs .
docker run --rm -p 8080:8080 les-profondeurs
```

## Déployer gratuitement sur Render

Le dépôt inclut un `Dockerfile` et un blueprint `render.yaml` prêts pour l'offre gratuite de **Render** :

1. Poussez vos modifications sur GitHub (`git push`).
2. Sur [render.com](https://render.com), cliquez sur **New + → Blueprint**, puis sélectionnez ce dépôt GitHub.
3. Render détecte automatiquement `render.yaml` (région `frankfurt`, plan `free`, healthcheck `/health`), construit l'image Docker et met le site en ligne en HTTPS.
4. Copiez l'URL publique (ex. `https://les-profondeurs.onrender.com`) pour la relier à votre portfolio.

> Note : sur le plan gratuit de Render (*scale-to-zero*), le conteneur s'arrête après 15 minutes d'inactivité et redémarre automatiquement lors de la visite suivante (~20 à 40 secondes au premier chargement).

## Vérifier le moteur et le serveur

Le script PowerShell ci-dessous compile les sources et exécute les tests de régression du moteur et des endpoints HTTP (healthcheck, `HEAD`, isolation des sessions) :

```powershell
.\test.ps1
```

## Organisation du projet

```text
src/
  main/java/fr/projetpo/       Moteur, entités, donjon, serveur HTTP et sessions
  main/java/fr/projetpo/carte/ Cartes et effets associés
  test/java/fr/projetpo/       Tests de régression moteur et serveur HTTP
web/                           Interface HTML, styles CSS et JavaScript
Dockerfile                     Build multi-étapes Maven + image runtime JRE 17 Alpine
.dockerignore                  Exclusions du contexte de build Docker
render.yaml                    Configuration Render Blueprint (Docker, Free, /health)
pom.xml                        Configuration Maven et création du JAR exécutable
test.ps1                       Compilation et exécution des tests sous Windows
```

## Technologies

- **Java 17** : moteur de jeu, API JSON et serveur HTTP intégré (`com.sun.net.httpserver.HttpServer`) avec sessions par cookie.
- **HTML5, CSS3 & JavaScript Vanilla** : interface web responsive communiquant avec l'API via `fetch`.
- **Maven** : compilation et empaquetage du JAR exécutable embarquant les ressources web.
- **Docker & Render** : conteneurisation multi-étapes (Alpine / Eclipse Temurin JRE 17), déploiement continu depuis GitHub et reverse proxy HTTPS managé.
