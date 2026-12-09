package fr.projetpo.event;

public enum EventCategory {
    ENCOUNTER("encounter", "Rencontre"),
    TRAP("trap", "Piège"),
    BLESSING("blessing", "Bénédiction"),
    CURSE("curse", "Malédiction");

    private final String code;
    private final String label;

    EventCategory(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}
