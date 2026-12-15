package com.bank.model;

/**
 * Возможные статусы банковского счёта.
 */
public enum AccountStatus {
    ACTIVE("Активен"),
    FROZEN("Заморожен");

    private final String displayName;

    AccountStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
