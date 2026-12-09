package fr.projetpo.carte;

import fr.projetpo.Entite;

public class Honte extends Carte {
    {
        cout = 0;
        name = "Honte (Malédiction injouable — encombre votre main)";
    }

    @Override
    public void effet(Entite a, Entite b) {
    }

    @Override
    public String presentation() {
        return name;
    }
}
