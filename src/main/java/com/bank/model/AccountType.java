package com.bank.model;

/**
 * Типы банковских счетов с человекочитаемыми названиями для UI и выписок.
 */
public enum AccountType {
    CHECKING("Текущий счёт"),
    SAVINGS("Накопительный счёт"),
    CREDIT("Кредитный счёт");

    private final String displayName;

    AccountType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
