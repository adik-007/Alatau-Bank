package com.bank.model;

import com.bank.exception.InsufficientFundsException;
import com.bank.exception.InvalidAmountException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Накопительный счёт с годовой процентной ставкой и лимитом на разовое списание (включая комиссию).
 * Комиссия за переводы составляет 1.5% (от 10.00 до 100.00).
 */
public class SavingsAccount extends Account {

    private static final BigDecimal FEE_RATE = new BigDecimal("0.015");
    private static final BigDecimal FEE_RATE_PERCENT = new BigDecimal("1.50");
    private static final BigDecimal MIN_FEE = new BigDecimal("10.00");
    private static final BigDecimal MAX_FEE = new BigDecimal("100.00");

    private final BigDecimal interestRate;
    private final BigDecimal withdrawalLimit;

    public SavingsAccount(String id,
                          String ownerName,
                          String iban,
                          BigDecimal balance,
                          String currency,
                          AccountStatus status,
                          LocalDateTime createdAt,
                          BigDecimal interestRate,
                          BigDecimal withdrawalLimit) {
        super(id, ownerName, iban, balance, currency, status, AccountType.SAVINGS, createdAt);
        this.interestRate = normalizeMoney(interestRate);
        this.withdrawalLimit = normalizeMoney(withdrawalLimit);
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
        if (total.compareTo(withdrawalLimit) > 0) {
            throw new InvalidAmountException(
                    "Превышен лимит разового списания по накопительному счёту: максимум "
                            + formatAmount(withdrawalLimit) + " с учётом комиссии (к списанию "
                            + formatAmount(total) + ")"
            );
        }
        if (balance.compareTo(total) < 0) {
            throw new InsufficientFundsException(
                    "Недостаточно средств на накопительном счёте. Требуется: " + formatAmount(total)
                            + ", доступно: " + formatAmount(balance)
            );
        }
    }

    /**
     * Прогнозируемый годовой доход по текущей процентной ставке.
     */
    public BigDecimal calculateProjectedAnnualInterest() {
        if (balance.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return balance.multiply(interestRate)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getAvailableBalance() {
        return balance;
    }

    @Override
    public String getConditionsSummary() {
        return "Ставка " + interestRate.stripTrailingZeros().toPlainString()
                + "% годовых · Лимит " + formatAmount(withdrawalLimit)
                + " (с комиссией) · Комиссия 1.5% (" + formatAmount(MIN_FEE)
                + " – " + formatAmount(MAX_FEE) + ")";
    }

    public BigDecimal getInterestRate() {
        return interestRate;
    }

    public BigDecimal getWithdrawalLimit() {
        return withdrawalLimit;
    }
}
