package fr.projetpo.carte;

import fr.projetpo.*;


public abstract class Carte implements Cloneable {
    protected int exilable;
    protected int cout;
    protected String name;
    protected int coutTemporaire;
    protected boolean amelioree;

    public int getCout(){
        return this.cout;
    }
    public int getExilable() {
        return exilable;
    }

    public int getCoutTemporaire() {
        return coutTemporaire;
    }

    public void setCoutTemporaire(int coutTemporaire) {
        this.coutTemporaire = coutTemporaire;
    }

    public int getCoutEffectif() {
        return Math.max(0, getCout() + coutTemporaire);
    }

    public boolean isAmelioree() {
        return amelioree;
    }

    public boolean peutEtreAmelioree() {
        return this instanceof CarteH && !amelioree;
    }

    public void ameliorer() {
        if (!amelioree) {
            amelioree = true;
            if (cout > 0) {
                cout--;
            }
        }
    }

    @Override
    public Carte clone() {
        try {
            Carte copy = (Carte) super.clone();
            copy.coutTemporaire = 0;
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new IllegalStateException("Impossible de cloner la carte", e);
        }
    }

    public abstract void effet(Entite a, Entite b);

    public String presentation(){
        return "La carte "+name+" qui a un coût de "+cout;
    }

    public String presentationAffichee() {
        String base = presentation();
        return amelioree ? "[+] " + base : base;
    }
}
