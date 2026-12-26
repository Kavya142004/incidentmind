package com.incidentmind.incident;

/** The teams of the service desk. The labels are the names in the training data. */
public enum Team {
    HARDWARE("Hardware"),
    ACCESS("Access"),
    ADMIN_RIGHTS("Administrative rights"),
    STORAGE("Storage"),
    PURCHASE("Purchase"),
    HR_SUPPORT("HR Support"),
    INTERNAL_PROJECT("Internal Project"),
    MISCELLANEOUS("Miscellaneous");

    private final String label;

    Team(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Team of(String label) {
        for (Team team : values()) {
            if (team.label.equals(label)) {
                return team;
            }
        }
        throw new IllegalArgumentException("Unknown team: " + label);
    }
}
