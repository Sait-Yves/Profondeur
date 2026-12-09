package fr.projetpo.carte;

import fr.projetpo.Entite;

public class Hallucination extends CarteH {
    {
        cout = 1;
        exilable = 1;
        name = "Hallucination (Ne fait rien, s'exile après usage)";
    }

    @Override
    public void effet(Entite a, Entite b) {
        a.setEnergie(a.getEnergie() - cout);
    }

    @Override
    public String presentation() {
        return name;
    }
}
