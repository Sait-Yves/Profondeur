package fr.projetpo.event;

import java.util.Collections;
import java.util.List;

public final class DungeonEvent {
    private final String id;
    private final EventCategory category;
    private final String title;
    private final String description;
    private final String narratorLine;
    private final List<EventChoice> choices;

    public DungeonEvent(String id, EventCategory category, String title, String description,
                        String narratorLine, List<EventChoice> choices) {
        this.id = id;
        this.category = category;
        this.title = title;
        this.description = description;
        this.narratorLine = narratorLine;
        this.choices = Collections.unmodifiableList(choices);
    }

    public String getId() {
        return id;
    }

    public EventCategory getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getNarratorLine() {
        return narratorLine;
    }

    public List<EventChoice> getChoices() {
        return choices;
    }
}
