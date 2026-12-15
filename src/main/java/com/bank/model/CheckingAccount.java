package com.bank.model;

import com.bank.exception.InsufficientFundsException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Текущий (расчётный) счёт для повседневных операций.
 * Комиссия за переводы составляет 0.5% (от 5.00 до 50.00), овердрафт запрещён.
 */
public class CheckingAccount extends Account {

    private static final BigDecimal FEE_RATE = new BigDecimal("0.005");
    private static final BigDecimal FEE_RATE_PERCENT = new BigDecimal("0.50");
    private static final BigDecimal MIN_FEE = new BigDecimal("5.00");
    private static final BigDecimal MAX_FEE = new BigDecimal("50.00");

    public CheckingAccount(String id,
                           String ownerName,
                           String iban,
                           BigDecimal balance,
                           String currency,
                           AccountStatus status,
                           LocalDateTime createdAt) {
        super(id, ownerName, iban, balance, currency, status, AccountType.CHECKING, createdAt);
    }

    @Override
    public BigDecimal calculateFee(BigDecimal amount) {
        BigDecimal validAmount = requirePositiveAmount(amount, "Сумма перевода");
        return clampFee(validAmount.multiply(FEE_RATE));
    }

    @Override
    public BigDecimal getFeeRatePercent() {
        return FEE_RATE_PERCENT;
    }

    @Override
    public BigDecimal getMinFee() {
        return MIN_FEE;
    }

    @Override
    public BigDecimal getMaxFee() {
        return MAX_FEE;
    }

    @Override
    public void validateDebit(BigDecimal amount, BigDecimal fee) {
        BigDecimal total = amount.add(fee);
        if (balance.compareTo(total) < 0) {
            throw new InsufficientFundsException(
                    "Недостаточно средств на текущем счёте. Требуется: " + formatAmount(total)
                            + ", доступно: " + formatAmount(balance)
            );
        }
    }

    @Override
    public BigDecimal getAvailableBalance() {
        return balance;
    }

    @Override
    public String getConditionsSummary() {
        return "Комиссия 0.5% (" + formatAmount(MIN_FEE) + " – " + formatAmount(MAX_FEE)
                + ") · Без лимита на снятие";
    }
}
