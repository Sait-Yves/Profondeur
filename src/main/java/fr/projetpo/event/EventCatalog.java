package fr.projetpo.event;

import fr.projetpo.Hero;
import fr.projetpo.Reward;
import fr.projetpo.carte.Amnesie;
import fr.projetpo.carte.Carte;
import fr.projetpo.carte.Hallucination;
import fr.projetpo.carte.Honte;
import fr.projetpo.carte.Lourdeur;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public final class EventCatalog {
    private static final List<DungeonEvent> EVENTS = buildEvents();
    private static final Map<String, DungeonEvent> BY_ID = indexById(EVENTS);
    private static final Map<EventCategory, List<DungeonEvent>> BY_CATEGORY = indexByCategory(EVENTS);

    private EventCatalog() {
    }

    public static List<DungeonEvent> allEvents() {
        return EVENTS;
    }

    public static DungeonEvent byId(String id) {
        return BY_ID.get(id);
    }

    public static List<DungeonEvent> byCategory(EventCategory category) {
        return BY_CATEGORY.getOrDefault(category, Collections.emptyList());
    }

    public static DungeonEvent pickEvent(int difficulty, Set<String> seenEventIds, Random random) {
        EventDifficultyProfile profile = EventDifficultyProfile.forDifficulty(difficulty);
        EventCategory chosenCategory = profile.pickCategory(random);

        List<DungeonEvent> candidates = unseenInCategory(chosenCategory, seenEventIds);
        if (candidates.isEmpty()) {
            candidates = unseenAcrossAll(seenEventIds);
        }
        if (candidates.isEmpty()) {
            candidates = byCategory(chosenCategory);
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    private static List<DungeonEvent> unseenInCategory(EventCategory category, Set<String> seenEventIds) {
        List<DungeonEvent> result = new ArrayList<>();
        for (DungeonEvent event : byCategory(category)) {
            if (seenEventIds == null || !seenEventIds.contains(event.getId())) {
                result.add(event);
            }
        }
        return result;
    }

    private static List<DungeonEvent> unseenAcrossAll(Set<String> seenEventIds) {
        List<DungeonEvent> result = new ArrayList<>();
        for (DungeonEvent event : EVENTS) {
            if (seenEventIds == null || !seenEventIds.contains(event.getId())) {
                result.add(event);
            }
        }
        return result;
    }

    private static Map<String, DungeonEvent> indexById(List<DungeonEvent> events) {
        Map<String, DungeonEvent> map = new HashMap<>();
        for (DungeonEvent event : events) {
            map.put(event.getId(), event);
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<EventCategory, List<DungeonEvent>> indexByCategory(List<DungeonEvent> events) {
        Map<EventCategory, List<DungeonEvent>> grouped = new EnumMap<>(EventCategory.class);
        for (EventCategory category : EventCategory.values()) {
            grouped.put(category, new ArrayList<>());
        }
        for (DungeonEvent event : events) {
            grouped.get(event.getCategory()).add(event);
        }
        Map<EventCategory, List<DungeonEvent>> immutable = new EnumMap<>(EventCategory.class);
        for (Map.Entry<EventCategory, List<DungeonEvent>> entry : grouped.entrySet()) {
            immutable.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        return Collections.unmodifiableMap(immutable);
    }

    private static List<DungeonEvent> buildEvents() {
        List<DungeonEvent> list = new ArrayList<>();

        // 1. RENCONTRES INSOLITES
        list.add(new DungeonEvent(
                "gobelin-myope",
                EventCategory.ENCOUNTER,
                "Le Marchand Gobelin Myope",
                "Un gobelin porte trois paires de lunettes superposées et confond manifestement ton épée avec une baguette de pain. « Affaire en or, voyageur ! Garanti sans tétanos ! »",
                "Allez, fais affaire avec un gars qui n'arrive même pas à voir sa propre caisse. Qu'est-ce qui pourrait mal tourner ?",
                List.of(
                        new EventChoice(
                                "Acheter sa « potion miracle »",
                                "15 pièces · Soigne 15 PV, mais Confusion (1 carte coûte +1 énergie) au prochain combat",
                                15,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() - 15);
                                    hero.soigner(15);
                                    hero.setNextCombatConfusion(true);
                                    return new EventOutcome(
                                            "Tu avales le breuvage fluo : +15 PV ! Par contre ton cerveau vient de perdre trois neurones pour le prochain combat.",
                                            "Marchand Gobelin : -15 pièces, +15 PV, Confusion au prochain combat."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Lui vendre un caillou ramassé par terre",
                                "50 % : +20 pièces · 50 % : il te mord la cheville (-5 PV)",
                                0,
                                (hero, random) -> {
                                    if (random.nextBoolean()) {
                                        hero.setCoin(hero.getCoin() + 20);
                                        return new EventOutcome(
                                                "« Quelle pépite magnifique ! » Franchement, arnaquer un gobelin myope... c'est moche, mais j'applaudis (+20 pièces).",
                                                "Marchand Gobelin : arnaque réussie (+20 pièces)."
                                        );
                                    }
                                    hero.setPvnow(hero.getPvnow() - 5);
                                    return new EventOutcome(
                                            "Il croque la pierre pour tester l'or, réalise la supercherie et te plante les dents dans le mollet (-5 PV). Bien fait.",
                                            "Marchand Gobelin : arnaque ratée (-5 PV)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Passer ton chemin",
                                "Aucun effet",
                                0,
                                (hero, random) -> new EventOutcome(
                                        "Tu l'ignores royalement. Il salue poliment le mur derrière toi pendant que tu t'éloignes.",
                                        "Marchand Gobelin : ignoré sans incident."
                                )
                        )
                )
        ));

        list.add(new DungeonEvent(
                "chevalier-coince",
                EventCategory.ENCOUNTER,
                "Le Chevalier Coincé",
                "Une armure de plaques complète gît sur le dos, agitée de petits soubresauts comme une tortue renversée. « C'est juste une pause stratégique, l'ami... un petit coup de main ? »",
                "Regarde-moi cette dignité en boîte de conserve. Tu l'aides ou tu profites de son angle mort ?",
                List.of(
                        new EventChoice(
                                "L'aider à se relever",
                                "-1 énergie au tour 1 du prochain combat · +10 Blocage au début des 2 prochains combats",
                                0,
                                (hero, random) -> {
                                    hero.addNextCombatTurn1EnergyDelta(-1);
                                    hero.grantKnightShield(2);
                                    return new EventOutcome(
                                            "Tu te casses le dos à redresser ses 90 kilos de ferraille (-1 énergie au prochain combat), mais il te prête son bouclier (+10 Blocage pour 2 combats).",
                                            "Chevalier Coincé : aidé (-1 énergie prochain tour 1, +10 Blocage sur 2 combats)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Fouiller sa bourse pendant qu'il est bloqué",
                                "+30 pièces · Ajoute la malédiction Honte (injouable) à ton deck",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 30);
                                    hero.getDeck().add(new Honte());
                                    return new EventOutcome(
                                            "Tu lui fais les poches (+30 pièces) pendant qu'il gigote impuissant. Sympa la morale... tiens, prends la malédiction Honte en souvenir.",
                                            "Chevalier Coincé : dépouillé (+30 pièces, malédiction Honte ajoutée)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Lui raconter une blague pour lui remonter le moral",
                                "Soigne 5 PV",
                                0,
                                (hero, random) -> {
                                    hero.soigner(5);
                                    return new EventOutcome(
                                            "Ta blague est catastrophique, mais son fou rire résonne dans son heaume et te remet d'aplomb (+5 PV). On l'a laissé par terre, par contre.",
                                            "Chevalier Coincé : blague partagée (+5 PV)."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "spectre-comptable",
                EventCategory.ENCOUNTER,
                "Le Spectre Comptable",
                "Un fantôme en blouse grise ajuste un boulier spectral en soupirant. « Vos dépenses énergétiques du dernier étage sont catastrophiques. On régularise ? »",
                "Même mort, ce type adore la paperasse. Bonne chance pour négocier avec les impôts de l'au-delà.",
                List.of(
                        new EventChoice(
                                "Payer la « taxe d'habitation du donjon »",
                                "25 pièces · +1 Énergie max à chaque tour du prochain combat",
                                25,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() - 25);
                                    hero.addNextCombatMaxEnergyBonus(1);
                                    return new EventOutcome(
                                            "Il tamponne ton reçu en ectoplasme certifié (-25 pièces). Te voilà avec un crédit d'énergie royal (+1 Énergie max au prochain combat).",
                                            "Spectre Comptable : taxe payée (-25 pièces, +1 Énergie max au prochain combat)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Contester le bilan comptable",
                                "+2 Force au prochain combat, mais 0 Blocage possible au tour 1",
                                0,
                                (hero, random) -> {
                                    hero.addNextCombatStrengthBonus(2);
                                    hero.setNextCombatNoBlockTurn1(true);
                                    return new EventOutcome(
                                            "La rage administrative te rend plus fort (+2 Force au prochain combat), mais il saisit ton bouclier par huissier au tour 1 (0 Blocage possible).",
                                            "Spectre Comptable : bilan contesté (+2 Force, 0 Blocage au tour 1 du prochain combat)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Traverser le fantôme en courant",
                                "Perte de 4 PV (frisson mortel)",
                                0,
                                (hero, random) -> {
                                    hero.setPvnow(hero.getPvnow() - 4);
                                    return new EventOutcome(
                                            "Tu fonces droit dans son torse glacé (-4 PV). C'était la méthode la moins subtile, mais au moins t'as rien payé.",
                                            "Spectre Comptable : traversé en courant (-4 PV)."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "marmite-bouillonne",
                EventCategory.ENCOUNTER,
                "La Marmite qui Bouillonne",
                "Une soupe violette émet des bulles qui disent vaguement « gloup » avec un accent du terroir. Une louche en bois flotte à la surface.",
                "Ça sent le champignon radioactif et le fond de chaussette. Tu vas quand même goûter, avoue ?",
                List.of(
                        new EventChoice(
                                "Boire une grande louche",
                                "Soigne 20 PV · Empoisonné (-2 PV/tour pendant 3 tours au prochain combat)",
                                0,
                                (hero, random) -> {
                                    hero.soigner(20);
                                    hero.addNextCombatPoisonTurns(3);
                                    return new EventOutcome(
                                            "Étonnamment réconfortant (+20 PV) ! Bon, ton estomac vient d'annoncer un préavis de grève pour le prochain combat (Poison 3 tours).",
                                            "Marmite : soupe bue (+20 PV, Poison 3 tours au prochain combat)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Tremper uniquement ton arme",
                                "+1 Force permanente · Perte de 6 PV (éclaboussures acides)",
                                0,
                                (hero, random) -> {
                                    hero.addPermanentStrengthBonus(1);
                                    hero.addRelic("Arme trempée (+1 Force)");
                                    hero.setPvnow(hero.getPvnow() - 6);
                                    return new EventOutcome(
                                            "Ta lame crépite d'une aura douteuse (+1 Force permanente), et tes avant-bras gardent un joli souvenir acide (-6 PV).",
                                            "Marmite : arme trempée (+1 Force permanente, -6 PV)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Renverser la marmite",
                                "+12 pièces trouvées au fond",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 12);
                                    return new EventOutcome(
                                            "Tu gâches un chef-d'œuvre culinaire, mais 12 pièces tintaient au fond du chaudron. Pragmatique.",
                                            "Marmite : renversée (+12 pièces)."
                                    );
                                }
                        )
                )
        ));

        // 2. ACCIDENTS & PIÈGES
        list.add(new DungeonEvent(
                "dalle-clic",
                EventCategory.TRAP,
                "La Dalle qui Fait « Clic »",
                "Ta botte s'enfonce de deux millimètres. Un mécanisme rouillé toussote dans le mur d'en face. Tu as une demi-seconde.",
                "Ah ! Un grand classique de la maison. Voyons voir tes réflexes de champion.",
                List.of(
                        new EventChoice(
                                "Plonger en avant",
                                "Évite les fléchettes, mais -5 PV (tibia explosé)",
                                0,
                                (hero, random) -> {
                                    hero.setPvnow(hero.getPvnow() - 5);
                                    return new EventOutcome(
                                            "Roulade artistique ! Les fléchettes passent au-dessus, mais ton tibia vient d'embrasser une marche en granit (-5 PV).",
                                            "Dalle piégée : plongeon réussi (-5 PV)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Lever ta garde",
                                "Subit 10 dégâts réduits par ton Blocage (ou -4 PV si tu as une carte Défense)",
                                0,
                                (hero, random) -> {
                                    int block = hero.getEtat().getBlock();
                                    int damage;
                                    String detail;
                                    if (block > 0) {
                                        int absorbed = Math.min(block, 10);
                                        hero.getEtat().setBlock(block - absorbed);
                                        damage = 10 - absorbed;
                                        detail = absorbed + " bloqués, -" + damage + " PV";
                                    } else if (hero.hasDefenseInDeck()) {
                                        damage = 4;
                                        detail = "carte Défense en renfort, -4 PV";
                                    } else {
                                        damage = 10;
                                        detail = "aucune défense, -10 PV";
                                    }
                                    hero.setPvnow(hero.getPvnow() - damage);
                                    return new EventOutcome(
                                            "Tu encaisses la volée de fléchettes en serrant les dents (" + detail + "). Pas glamour, mais toujours debout.",
                                            "Dalle piégée : garde levée (" + detail + ")."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Rester parfaitement immobile",
                                "50 % : 0 dégât (enrayé) · 50 % : -12 PV",
                                0,
                                (hero, random) -> {
                                    if (random.nextBoolean()) {
                                        return new EventOutcome(
                                                "Un ressort rouillé lâche dans le mur avec un « boing » pitoyable. 0 dégât. Tu as plus de chance que de talent.",
                                                "Dalle piégée : mécanisme enrayé (0 dégât)."
                                        );
                                    }
                                    hero.setPvnow(hero.getPvnow() - 12);
                                    return new EventOutcome(
                                            "Le piège fonctionnait très bien, merci pour lui. Tu ressembles à une pelote d'épingles (-12 PV).",
                                            "Dalle piégée : volée en plein torse (-12 PV)."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "spores-euphorisantes",
                EventCategory.TRAP,
                "Nuage de Spores Euphorisantes",
                "Un champignon géant éternue à ton passage. Un brouillard rose fluo t'enveloppe et tu as soudain très envie de faire un câlin aux chauves-souris.",
                "Respire un bon coup ! Au pire tu verras des dragons violets, au mieux tu survies.",
                List.of(
                        new EventChoice(
                                "Retenir ta respiration",
                                "-6 PV d'apnée · Aucun malus",
                                0,
                                (hero, random) -> {
                                    hero.setPvnow(hero.getPvnow() - 6);
                                    return new EventOutcome(
                                            "Tu deviens aussi violet que les champignons (-6 PV), mais tu traverses le nuage avec l'esprit intact.",
                                            "Nuage de Spores : apnée réussie (-6 PV)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Inhaler à pleins poumons",
                                "+1 carte Rare aléatoire · Ajoute Hallucination (coût 1, inutile, s'exile) à ton deck",
                                0,
                                (hero, random) -> {
                                    Carte rare = Reward.genererCarteRare();
                                    hero.getDeck().add(rare);
                                    hero.getDeck().add(new Hallucination());
                                    return new EventOutcome(
                                            "Illumination cosmique ! Tu repars avec « " + rare.presentationAffichee() + " »... et une jolie Hallucination dans le deck.",
                                            "Nuage de Spores : carte rare ajoutée + Hallucination."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "coffre-mimique",
                EventCategory.TRAP,
                "Le Coffre Mimique Dyslexique",
                "Le coffre ouvre une gueule pleine de dents... puis referme son couvercle avec gêne. Il a visiblement attaqué le mur avant toi et a mal aux gencives.",
                "Même mes pièges sont cassés aujourd'hui. Profites-en avant qu'il retrouve son dentier.",
                List.of(
                        new EventChoice(
                                "Forcer sa mâchoire pour prendre le butin",
                                "+35 pièces · -8 PV",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 35);
                                    hero.setPvnow(hero.getPvnow() - 8);
                                    return new EventOutcome(
                                            "Il te croque les doigts au passage (-8 PV), mais tu lui arraches 35 pièces. La cupidité paie toujours... en sang.",
                                            "Coffre Mimique : forcé (+35 pièces, -8 PV)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Lui offrir une ration bien tendre",
                                "10 pièces · Améliore une carte de ton deck (-1 coût)",
                                10,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() - 10);
                                    Carte upgraded = hero.upgradeRandomCard(random);
                                    if (upgraded != null) {
                                        return new EventOutcome(
                                                "Il mâchouille avec bonheur (-10 pièces) et recrache ta carte améliorée : " + upgraded.presentationAffichee() + " !",
                                                "Coffre Mimique : -10 pièces, carte améliorée (" + upgraded.presentationAffichee() + ")."
                                        );
                                    }
                                    Carte bonus = Reward.genererCarteRare();
                                    hero.getDeck().add(bonus);
                                    return new EventOutcome(
                                            "Ton deck est déjà au max ! Reconnaissant, il te recrache « " + bonus.presentationAffichee() + " ».",
                                            "Coffre Mimique : -10 pièces, carte rare offerte."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Le laisser tranquille",
                                "Aucun effet",
                                0,
                                (hero, random) -> new EventOutcome(
                                        "Tu recules doucement. Le coffre pousse un soupir de soulagement et retourne ronger une brique.",
                                        "Coffre Mimique : laissé tranquille."
                                )
                        )
                )
        ));

        list.add(new DungeonEvent(
                "plafond-instable",
                EventCategory.TRAP,
                "Plafond Instable",
                "De petits cailloux rebondissent sur ton casque. Tout le plafond du couloir menace de s'effondrer d'une seconde à l'autre.",
                "Promis, c'est aux normes du donjon. Enfin... presque. Cours ou paie la facture !",
                List.of(
                        new EventChoice(
                                "Sprinter sous les gravats",
                                "-7 PV · Passe la salle suivante sans encombre (hors Boss)",
                                0,
                                (hero, random) -> {
                                    hero.setPvnow(hero.getPvnow() - 7);
                                    return new EventOutcome(
                                            "Tu prends un moellon sur l'épaule (-7 PV), mais l'éboulement te propulse directement au-delà de la salle suivante !",
                                            "Plafond Instable : sprint sous les gravats (-7 PV, raccourci ouvert).",
                                            true
                                    );
                                }
                        ),
                        new EventChoice(
                                "Déblayer prudemment",
                                "0 dégât · Perds jusqu'à 15 pièces dans la poussière",
                                0,
                                (hero, random) -> {
                                    int lost = Math.min(15, hero.getCoin());
                                    hero.setCoin(hero.getCoin() - lost);
                                    if (lost == 0) {
                                        return new EventOutcome(
                                                "Aucune égratignure ! Tu aurais dû perdre 15 pièces, mais t'as les poches vides... sale pauvre, ça te sauve pour une fois.",
                                                "Plafond Instable : déblayé sans perte (0 pièce en poche)."
                                        );
                                    }
                                    return new EventOutcome(
                                            "Tu dégages le passage sans une bosse, mais " + lost + " pièces glissent entre les gravats. C'est le prix de la prudence.",
                                            "Plafond Instable : déblayé prudemment (-" + lost + " pièces)."
                                    );
                                }
                        )
                )
        ));

        // 3. OBJETS BÉNIS
        list.add(new DungeonEvent(
                "lanterne-veilleur",
                EventCategory.BLESSING,
                "La Lanterne du Veilleur",
                "Une petite flamme bleue danse dans une cage de laiton. Sa lueur semble désigner d'elle-même les points faibles dans l'obscurité.",
                "Tiens, un truc utile pour changer. Ne va pas te brûler les doigts avec.",
                List.of(
                        new EventChoice(
                                "Prendre la lanterne",
                                "Relique permanente : pioche +2 cartes au tour 1 de chaque combat",
                                0,
                                (hero, random) -> {
                                    hero.addExtraTurn1Draw(2);
                                    hero.addRelic("Lanterne du Veilleur (+2 pioche T1)");
                                    return new EventOutcome(
                                            "La flamme bleue t'accompagne désormais. Tu commenceras chaque combat avec +2 cartes en main !",
                                            "Relique obtenue : Lanterne du Veilleur (+2 cartes au tour 1)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "La laisser reposer ici",
                                "Soigne 8 PV par sérénité",
                                0,
                                (hero, random) -> {
                                    hero.soigner(8);
                                    return new EventOutcome(
                                            "Tu respires un bon coup devant la flamme bleue et reprends des forces (+8 PV). Zen, le gars.",
                                            "Lanterne du Veilleur : laissée sur place (+8 PV)."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "pierre-runique",
                EventCategory.BLESSING,
                "La Pierre à Aiguiser Runique",
                "Une pierre gravée vibre doucement sur un socle. En approchant ta lame, elle émet un tintement cristallin presque joyeux.",
                "Un peu d'affûtage pour compenser ton manque de muscles ? Ou tu préfères le cash ?",
                List.of(
                        new EventChoice(
                                "Aiguiser ton arme",
                                "Relique permanente : +1 Force au début de chaque combat",
                                0,
                                (hero, random) -> {
                                    hero.addPermanentStrengthBonus(1);
                                    hero.addRelic("Pierre à Aiguiser (+1 Force)");
                                    return new EventOutcome(
                                            "Ta lame coupe maintenant le vent lui-même (+1 Force au début de chaque combat). Les slimes vont adorer.",
                                            "Relique obtenue : Pierre à Aiguiser Runique (+1 Force permanente)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Empocher la pierre pour la revendre",
                                "+25 pièces immédiates",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 25);
                                    return new EventOutcome(
                                            "T'as l'âme d'un brocanteur : +25 pièces dans la poche. Espérons que l'argent suffise à tabasser le boss.",
                                            "Pierre à Aiguiser : convertie en +25 pièces."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "ambroisie-profondeurs",
                EventCategory.BLESSING,
                "L'Ambroisie des Profondeurs",
                "Une fiole scellée dans un bloc de sel blanc. Le liquide doré sent le miel chaud et le feu de camp.",
                "Incroyable, un truc dans ce donjon qui ne cherche pas activement à te tuer. Profites-en.",
                List.of(
                        new EventChoice(
                                "Boire l'ambroisie",
                                "+8 PV maximum permanents et soigne immédiatement 8 PV",
                                0,
                                (hero, random) -> {
                                    hero.setPvmax(hero.getPvmax() + 8);
                                    hero.soigner(8);
                                    hero.addRelic("Ambroisie (+8 PV max)");
                                    return new EventOutcome(
                                            "Une chaleur divine te parcourt : +8 PV max et +8 PV soignés ! T'as presque l'air solide maintenant.",
                                            "Bénédiction : Ambroisie des Profondeurs (+8 PV max, +8 PV)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Gratter les cristaux de sel sans boire",
                                "+10 pièces (méfiance récompensée)",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 10);
                                    return new EventOutcome(
                                            "Paranoïaque jusqu'au bout ! Tu refuses le nectar divin, mais tu récupères 10 pièces coincées dans le sel.",
                                            "Ambroisie : ignorée par méfiance (+10 pièces)."
                                    );
                                }
                        )
                )
        ));

        list.add(new DungeonEvent(
                "de-sept-faces",
                EventCategory.BLESSING,
                "Le Dé à Sept Faces",
                "Un petit cube d'ivoire qui défie la géométrie euclidienne. À chaque lancer, il retombe impeccablement sur la tranche.",
                "Ne me demande pas comment il a sept faces, c'est les devs qui ont mal codé la physique.",
                List.of(
                        new EventChoice(
                                "Prendre le dé",
                                "Relique permanente : la 1re carte jouée à chaque combat coûte 0 énergie",
                                0,
                                (hero, random) -> {
                                    hero.grantSevenSidedDie();
                                    hero.addRelic("Dé à Sept Faces (1re carte gratuite)");
                                    return new EventOutcome(
                                            "Le dé glisse dans ta poche et tord légèrement les règles : ta première carte de chaque combat coûtera 0 énergie !",
                                            "Relique obtenue : Dé à Sept Faces (1re carte gratuite chaque combat)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Le laisser et ramasser la mise au sol",
                                "+10 pièces",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 10);
                                    return new EventOutcome(
                                            "Tu n'aimes pas les mathématiques interdites, mais tu ne craches pas sur 10 pièces.",
                                            "Dé à Sept Faces : laissé sur place (+10 pièces)."
                                    );
                                }
                        )
                )
        ));

        // 4. OBJETS MAUDITS
        list.add(new DungeonEvent(
                "anneau-berserker",
                EventCategory.CURSE,
                "L'Anneau du Berserker Hémophile",
                "Un anneau en fer noir qui serre ton doigt jusqu'à pulser au rythme de ton cœur. Une gravure murmure : « Plus vite ils tombent, moins tu saignes. »",
                "Ça brille, ça mord, ça rend brutal. Un bijou parfait pour quelqu'un sans instinct de survie.",
                List.of(
                        new EventChoice(
                                "Enfiler l'anneau",
                                "+3 Force permanente · MAIS -2 PV à chaque fin de tour en combat",
                                0,
                                (hero, random) -> {
                                    hero.addPermanentStrengthBonus(3);
                                    hero.addEndTurnSelfDamage(2);
                                    hero.addRelic("Anneau Berserker (+3 Force / -2 PV fin de tour)");
                                    return new EventOutcome(
                                            "L'anneau se referme sur ton doigt avec un clic sinistre. +3 Force permanente... mais tu vas saigner de 2 PV à chaque fin de tour !",
                                            "Relique maudite : Anneau du Berserker (+3 Force, -2 PV/tour)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Le jeter dans un gouffre",
                                "Aucun effet",
                                0,
                                (hero, random) -> new EventOutcome(
                                        "Sage décision. L'anneau tombe dans le noir en jurant contre ta lâcheté.",
                                        "Anneau du Berserker : jeté dans le gouffre."
                                )
                        )
                )
        ));

        list.add(new DungeonEvent(
                "bourse-sans-fond",
                EventCategory.CURSE,
                "La Bourse Sans Fond (et Sans Pitié)",
                "Une bourse en cuir de dragon qui tinte joyeusement, mais semble peser le poids d'une enclume dès que tu essaies de courir.",
                "Soixante pièces d'un coup ! Par contre prévois un kiné pour tes lombaires.",
                List.of(
                        new EventChoice(
                                "Empocher la bourse",
                                "+60 pièces · MAIS -1 Énergie au tour 1 de chaque combat + carte Lourdeur",
                                0,
                                (hero, random) -> {
                                    hero.setCoin(hero.getCoin() + 60);
                                    hero.addPermanentTurn1EnergyDelta(-1);
                                    hero.getDeck().add(new Lourdeur());
                                    hero.addRelic("Bourse Sans Fond (-1 Énergie T1)");
                                    return new EventOutcome(
                                            "Jackpot (+60 pièces) ! Par contre tu te traînes comme un escargot : -1 énergie au tour 1 de chaque combat et une malédiction Lourdeur.",
                                            "Relique maudite : Bourse Sans Fond (+60 pièces, -1 énergie T1, Lourdeur)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "La laisser au sol",
                                "Aucun effet",
                                0,
                                (hero, random) -> new EventOutcome(
                                        "Tu résistes à l'appel de l'or. Étonnant venant de toi, mais probablement plus malin.",
                                        "Bourse Sans Fond : refusée."
                                )
                        )
                )
        ));

        list.add(new DungeonEvent(
                "grimoire-murmures",
                EventCategory.CURSE,
                "Le Grimoire des Murmures",
                "Les pages tournent toutes seules et te soufflent des techniques interdites... en échange d'un petit morceau de ta mémoire.",
                "Lire un livre qui chuchote dans une cave humide ? Mes créateurs m'ont dit que les joueurs adoraient ça.",
                List.of(
                        new EventChoice(
                                "Lire les pages interdites",
                                "+2 cartes puissantes · MAIS -10 PV max et ajoute la malédiction Amnésie",
                                0,
                                (hero, random) -> {
                                    Carte card1 = Reward.genererCartePuissante(random);
                                    Carte card2 = Reward.genererCartePuissante(random);
                                    hero.getDeck().add(card1);
                                    hero.getDeck().add(card2);
                                    hero.setPvmax(hero.getPvmax() - 10);
                                    hero.getDeck().add(new Amnesie());
                                    hero.addRelic("Grimoire des Murmures (-10 PV max)");
                                    return new EventOutcome(
                                            "Puissance débloquée : tu apprends « " + card1.presentationAffichee() + " » et « " + card2.presentationAffichee() + " » ! En échange : -10 PV max et la carte Amnésie.",
                                            "Relique maudite : Grimoire (+2 cartes puissantes, -10 PV max, Amnésie)."
                                    );
                                }
                        ),
                        new EventChoice(
                                "Refermer le grimoire",
                                "Aucun effet",
                                0,
                                (hero, random) -> new EventOutcome(
                                        "Tu claques la couverture sur ses chuchotements. Tu gardes ta mémoire... même si elle n'a jamais été bien remplie.",
                                        "Grimoire des Murmures : refermé."
                                )
                        )
                )
        ));

        return Collections.unmodifiableList(list);
    }
}
