package com.bank.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Запись о финансовой операции (пополнение, снятие, внутренний или внешний перевод).
 */
public class Transaction {

    private final String id;
    private final String fromAccountId;
    private final String toAccountId;
    private final BigDecimal amount;
    private final BigDecimal fee;
    private final TransactionType type;
    private final Category category;
    private final String description;
    private final LocalDateTime timestamp;
    private final String status;
    private final String recipientPhone;
    private final String recipientName;

    public Transaction(String id,
                       String fromAccountId,
                       String toAccountId,
                       BigDecimal amount,
                       BigDecimal fee,
                       TransactionType type,
                       Category category,
                       String description,
                       LocalDateTime timestamp,
                       String status) {
        this(id, fromAccountId, toAccountId, amount, fee, type, category,
                description, timestamp, status, null, null);
    }

    public Transaction(String id,
                       String fromAccountId,
                       String toAccountId,
                       BigDecimal amount,
                       BigDecimal fee,
                       TransactionType type,
                       Category category,
                       String description,
                       LocalDateTime timestamp,
                       String status,
                       String recipientPhone,
                       String recipientName) {
        this.id = Objects.requireNonNull(id, "id не может быть null");
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = normalize(amount);
        this.fee = normalize(fee);
        this.type = Objects.requireNonNull(type, "type не может быть null");
        this.category = category != null ? category : Category.OTHER;
        this.description = description != null ? description : "";
        this.timestamp = timestamp != null ? timestamp : LocalDateTime.now();
        this.status = status != null ? status : "COMPLETED";
        this.recipientPhone = normalizeOptionalText(recipientPhone);
        this.recipientName = normalizeOptionalText(recipientName);
    }

    private static BigDecimal normalize(BigDecimal value) {
        return value == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    public String getId() {
        return id;
    }

    public String getFromAccountId() {
        return fromAccountId;
    }

    public String getToAccountId() {
        return toAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public TransactionType getType() {
        return type;
    }

    public Category getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public String getStatus() {
        return status;
    }

    public String getRecipientPhone() {
        return recipientPhone;
    }

    public String getRecipientName() {
        return recipientName;
    }
}
