package com.dics.entity;

public enum EffectiveRole {
    OWNER,
    EDITOR,
    VIEWER;

    public int rank() {
        return switch (this) {
            case OWNER -> 3;
            case EDITOR -> 2;
            case VIEWER -> 1;
        };
    }

    public boolean isAtLeast(EffectiveRole other) {
        if (other == null) {
            return true;
        }
        return this.rank() >= other.rank();
    }
}
