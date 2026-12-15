package com.bank.model;

import java.math.BigDecimal;

/**
 * DTO предпросмотра перевода с комиссией (включая min/max границы) и валидацией от Java API.
 */
public class TransferPreview {

    private final String fromAccountId;
    private final String toAccountId;
    private final String recipientPhone;
    private final BigDecimal amount;
    private final BigDecimal fee;
    private final BigDecimal feeRatePercent;
    private final BigDecimal minFee;
    private final BigDecimal maxFee;
    private final BigDecimal totalDebit;
    private final BigDecimal availableAfter;
    private final String currency;
    private final String fromAccountTypeLabel;
    private final boolean valid;
    private final String message;

    public TransferPreview(String fromAccountId,
                           String toAccountId,
                           String recipientPhone,
                           BigDecimal amount,
                           BigDecimal fee,
                           BigDecimal feeRatePercent,
                           BigDecimal minFee,
                           BigDecimal maxFee,
                           BigDecimal totalDebit,
                           BigDecimal availableAfter,
                           String currency,
                           String fromAccountTypeLabel,
                           boolean valid,
                           String message) {
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.recipientPhone = recipientPhone;
        this.amount = amount;
        this.fee = fee;
        this.feeRatePercent = feeRatePercent;
        this.minFee = minFee;
        this.maxFee = maxFee;
        this.totalDebit = totalDebit;
        this.availableAfter = availableAfter;
        this.currency = currency;
        this.fromAccountTypeLabel = fromAccountTypeLabel;
        this.valid = valid;
        this.message = message;
    }

    public String getFromAccountId() {
        return fromAccountId;
    }

    public String getToAccountId() {
        return toAccountId;
    }

    public String getRecipientPhone() {
        return recipientPhone;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public BigDecimal getFeeRatePercent() {
        return feeRatePercent;
    }

    public BigDecimal getMinFee() {
        return minFee;
    }

    public BigDecimal getMaxFee() {
        return maxFee;
    }

    public BigDecimal getTotalDebit() {
        return totalDebit;
    }

    public BigDecimal getAvailableAfter() {
        return availableAfter;
    }

    public String getCurrency() {
        return currency;
    }

    public String getFromAccountTypeLabel() {
        return fromAccountTypeLabel;
    }

    public boolean isValid() {
        return valid;
    }

    public String getMessage() {
        return message;
    }
}
