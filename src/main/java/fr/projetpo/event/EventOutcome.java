package fr.projetpo.event;

public final class EventOutcome {
    private final String message;
    private final String journalEntry;
    private final boolean skipNextRoom;

    public EventOutcome(String message, String journalEntry) {
        this(message, journalEntry, false);
    }

    public EventOutcome(String message, String journalEntry, boolean skipNextRoom) {
        this.message = message;
        this.journalEntry = journalEntry;
        this.skipNextRoom = skipNextRoom;
    }

    public String getMessage() {
        return message;
    }

    public String getJournalEntry() {
        return journalEntry;
    }

    public boolean shouldSkipNextRoom() {
        return skipNextRoom;
    }
}
