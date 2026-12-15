package com.bank.model;

/**
 * Типы финансовых операций в системе.
 */
public enum TransactionType {
    DEPOSIT("Пополнение"),
    WITHDRAWAL("Снятие"),
    TRANSFER("Перевод"),
    EXTERNAL_TRANSFER("Внешний перевод");

    private final String displayName;

    TransactionType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
