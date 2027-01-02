package com.mayank.aicompanion.entity;

public enum CompanionMoveMode {
    FOLLOW(0, "Follow"),
    STAY(1, "Stay"),
    ROAM(2, "Roam");

    private final int id;
    private final String label;

    CompanionMoveMode(int id, String label) {
        this.id = id;
        this.label = label;
    }

    public int getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public CompanionMoveMode next() {
        CompanionMoveMode[] vals = values();
        return vals[(this.ordinal() + 1) % vals.length];
    }

    public static CompanionMoveMode byId(int id) {
        for (CompanionMoveMode mode : values()) {
            if (mode.id == id) return mode;
        }
        return FOLLOW;
    }
}
