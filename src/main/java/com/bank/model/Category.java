package com.bank.model;

/**
 * Категории операций для фильтрации и финансовой аналитики.
 */
public enum Category {
    SALARY("Зарплата"),
    FOOD("Еда и рестораны"),
    TRANSPORT("Транспорт"),
    HOUSING("Жильё и ЖКХ"),
    ENTERTAINMENT("Развлечения"),
    TRANSFER("Переводы"),
    OTHER("Прочее");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
