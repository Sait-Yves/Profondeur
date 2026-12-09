package fr.projetpo.carte;

import fr.projetpo.Entite;

public class Lourdeur extends Carte {
    {
        cout = 0;
        name = "Lourdeur (Malédiction injouable — alourdit votre main)";
    }

    @Override
    public void effet(Entite a, Entite b) {
    }

    @Override
    public String presentation() {
        return name;
    }
}
