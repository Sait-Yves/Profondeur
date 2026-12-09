package fr.projetpo.carte;

import fr.projetpo.Entite;

public class Amnesie extends Carte {
    {
        cout = 0;
        name = "Amnésie (Malédiction injouable — exile une carte aléatoire de votre main à la pioche)";
    }

    @Override
    public void effet(Entite a, Entite b) {
    }

    @Override
    public String presentation() {
        return name;
    }
}
