package com.bank.api.dto;

import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.CreditAccount;
import com.bank.model.SavingsAccount;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * API DTO счёта с предрасчитанными на стороне Java полями для отображения.
 */
public class AccountResponse {

    private final String id;
    private final String ownerName;
    private final String iban;
    private final BigDecimal balance;
    private final BigDecimal availableBalance;
    private final String currency;
    private final AccountStatus status;
    private final String statusLabel;
    private final AccountType type;
    private final String typeLabel;
    private final String conditionsSummary;
    private final BigDecimal feeRatePercent;
    private final BigDecimal minFee;
    private final BigDecimal maxFee;
    private final BigDecimal interestRate;
    private final BigDecimal withdrawalLimit;
    private final BigDecimal creditLimit;
    private final BigDecimal usedCredit;
    private final LocalDateTime createdAt;

    private AccountResponse(String id,
                            String ownerName,
                            String iban,
                            BigDecimal balance,
                            BigDecimal availableBalance,
                            String currency,
                            AccountStatus status,
                            String statusLabel,
                            AccountType type,
                            String typeLabel,
                            String conditionsSummary,
                            BigDecimal feeRatePercent,
                            BigDecimal minFee,
                            BigDecimal maxFee,
                            BigDecimal interestRate,
                            BigDecimal withdrawalLimit,
                            BigDecimal creditLimit,
                            BigDecimal usedCredit,
                            LocalDateTime createdAt) {
        this.id = id;
        this.ownerName = ownerName;
        this.iban = iban;
        this.balance = balance;
        this.availableBalance = availableBalance;
        this.currency = currency;
        this.status = status;
        this.statusLabel = statusLabel;
        this.type = type;
        this.typeLabel = typeLabel;
        this.conditionsSummary = conditionsSummary;
        this.feeRatePercent = feeRatePercent;
        this.minFee = minFee;
        this.maxFee = maxFee;
        this.interestRate = interestRate;
        this.withdrawalLimit = withdrawalLimit;
        this.creditLimit = creditLimit;
        this.usedCredit = usedCredit;
        this.createdAt = createdAt;
    }

    public static AccountResponse from(Account account) {
        BigDecimal interestRate = null;
        BigDecimal withdrawalLimit = null;
        BigDecimal creditLimit = null;
        BigDecimal usedCredit = null;

        if (account instanceof SavingsAccount savings) {
            interestRate = savings.getInterestRate();
            withdrawalLimit = savings.getWithdrawalLimit();
        } else if (account instanceof CreditAccount credit) {
            creditLimit = credit.getCreditLimit();
            usedCredit = credit.getUsedCredit();
        }

        return new AccountResponse(
                account.getId(),
                account.getOwnerName(),
                account.getIban(),
                account.getBalance(),
                account.getAvailableBalance(),
                account.getCurrency(),
                account.getStatus(),
                account.getStatus().getDisplayName(),
                account.getType(),
                account.getType().getDisplayName(),
                account.getConditionsSummary(),
                account.getFeeRatePercent(),
                account.getMinFee(),
                account.getMaxFee(),
                interestRate,
                withdrawalLimit,
                creditLimit,
                usedCredit,
                account.getCreatedAt()
        );
    }

    public String getId() {
        return id;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getIban() {
        return iban;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getAvailableBalance() {
        return availableBalance;
    }

    public String getCurrency() {
        return currency;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public String getStatusLabel() {
        return statusLabel;
    }

    public AccountType getType() {
        return type;
    }

    public String getTypeLabel() {
        return typeLabel;
    }

    public String getConditionsSummary() {
        return conditionsSummary;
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

    public BigDecimal getInterestRate() {
        return interestRate;
    }

    public BigDecimal getWithdrawalLimit() {
        return withdrawalLimit;
    }

    public BigDecimal getCreditLimit() {
        return creditLimit;
    }

    public BigDecimal getUsedCredit() {
        return usedCredit;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
