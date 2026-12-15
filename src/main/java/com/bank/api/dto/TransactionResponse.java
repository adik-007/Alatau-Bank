package com.bank.api.dto;

import com.bank.model.Account;
import com.bank.model.Category;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * API DTO транзакции с расшифровкой типов, категорий, счетов и внешних получателей.
 */
public class TransactionResponse {

    private final String id;
    private final String fromAccountId;
    private final String fromAccountIban;
    private final String fromAccountTypeLabel;
    private final String toAccountId;
    private final String toAccountIban;
    private final String toAccountTypeLabel;
    private final String recipientPhone;
    private final String recipientName;
    private final BigDecimal amount;
    private final BigDecimal fee;
    private final TransactionType type;
    private final String typeLabel;
    private final Category category;
    private final String categoryLabel;
    private final String description;
    private final LocalDateTime timestamp;
    private final String status;
    private final String currency;

    private TransactionResponse(String id,
                                String fromAccountId,
                                String fromAccountIban,
                                String fromAccountTypeLabel,
                                String toAccountId,
                                String toAccountIban,
                                String toAccountTypeLabel,
                                String recipientPhone,
                                String recipientName,
                                BigDecimal amount,
                                BigDecimal fee,
                                TransactionType type,
                                String typeLabel,
                                Category category,
                                String categoryLabel,
                                String description,
                                LocalDateTime timestamp,
                                String status,
                                String currency) {
        this.id = id;
        this.fromAccountId = fromAccountId;
        this.fromAccountIban = fromAccountIban;
        this.fromAccountTypeLabel = fromAccountTypeLabel;
        this.toAccountId = toAccountId;
        this.toAccountIban = toAccountIban;
        this.toAccountTypeLabel = toAccountTypeLabel;
        this.recipientPhone = recipientPhone;
        this.recipientName = recipientName;
        this.amount = amount;
        this.fee = fee;
        this.type = type;
        this.typeLabel = typeLabel;
        this.category = category;
        this.categoryLabel = categoryLabel;
        this.description = description;
        this.timestamp = timestamp;
        this.status = status;
        this.currency = currency;
    }

    public static TransactionResponse from(Transaction tx, Map<String, Account> accountMap) {
        Account fromAcc = tx.getFromAccountId() != null ? accountMap.get(tx.getFromAccountId()) : null;
        Account toAcc = tx.getToAccountId() != null ? accountMap.get(tx.getToAccountId()) : null;
        String currency = fromAcc != null ? fromAcc.getCurrency()
                : (toAcc != null ? toAcc.getCurrency() : "KZT");

        return new TransactionResponse(
                tx.getId(),
                tx.getFromAccountId(),
                fromAcc != null ? fromAcc.getIban() : null,
                fromAcc != null ? fromAcc.getType().getDisplayName() : null,
                tx.getToAccountId(),
                toAcc != null ? toAcc.getIban() : null,
                toAcc != null ? toAcc.getType().getDisplayName() : null,
                tx.getRecipientPhone(),
                tx.getRecipientName(),
                tx.getAmount(),
                tx.getFee(),
                tx.getType(),
                tx.getType().getDisplayName(),
                tx.getCategory(),
                tx.getCategory().getDisplayName(),
                tx.getDescription(),
                tx.getTimestamp(),
                tx.getStatus(),
                currency
        );
    }

    public String getId() {
        return id;
    }

    public String getFromAccountId() {
        return fromAccountId;
    }

    public String getFromAccountIban() {
        return fromAccountIban;
    }

    public String getFromAccountTypeLabel() {
        return fromAccountTypeLabel;
    }

    public String getToAccountId() {
        return toAccountId;
    }

    public String getToAccountIban() {
        return toAccountIban;
    }

    public String getToAccountTypeLabel() {
        return toAccountTypeLabel;
    }

    public String getRecipientPhone() {
        return recipientPhone;
    }

    public String getRecipientName() {
        return recipientName;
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

    public String getTypeLabel() {
        return typeLabel;
    }

    public Category getCategory() {
        return category;
    }

    public String getCategoryLabel() {
        return categoryLabel;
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

    public String getCurrency() {
        return currency;
    }
}
