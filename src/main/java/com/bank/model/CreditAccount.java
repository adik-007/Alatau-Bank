package com.bank.model;

import com.bank.exception.InsufficientFundsException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * Кредитный счёт с разрешённым овердрафтом в пределах установленного кредитного лимита.
 * Комиссия за переводы составляет 2.5% (от 15.00 до 200.00).
 */
public class CreditAccount extends Account {

    private static final BigDecimal FEE_RATE = new BigDecimal("0.025");
    private static final BigDecimal FEE_RATE_PERCENT = new BigDecimal("2.50");
    private static final BigDecimal MIN_FEE = new BigDecimal("15.00");
    private static final BigDecimal MAX_FEE = new BigDecimal("200.00");

    private final BigDecimal creditLimit;

    public CreditAccount(String id,
                         String ownerName,
                         String iban,
                         BigDecimal balance,
                         String currency,
                         AccountStatus status,
                         LocalDateTime createdAt,
                         BigDecimal creditLimit) {
        super(id, ownerName, iban, balance, currency, status, AccountType.CREDIT, createdAt);
        this.creditLimit = normalizeMoney(creditLimit);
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
        BigDecimal projectedBalance = balance.subtract(total);
        BigDecimal minAllowedBalance = creditLimit.negate();
        if (projectedBalance.compareTo(minAllowedBalance) < 0) {
            throw new InsufficientFundsException(
                    "Превышен кредитный лимит. Доступно с учётом овердрафта: "
                            + formatAmount(getAvailableBalance())
            );
        }
    }

    @Override
    public BigDecimal getAvailableBalance() {
        return normalizeMoney(balance.add(creditLimit));
    }

    /**
     * Размер использованного кредитного овердрафта (0.00 при положительном балансе).
     */
    public BigDecimal getUsedCredit() {
        if (balance.compareTo(BigDecimal.ZERO) < 0) {
            return normalizeMoney(balance.abs());
        }
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public String getConditionsSummary() {
        return "Кредитный лимит " + formatAmount(creditLimit)
                + " · Комиссия 2.5% (" + formatAmount(MIN_FEE) + " – " + formatAmount(MAX_FEE) + ")";
    }

    public BigDecimal getCreditLimit() {
        return creditLimit;
    }
}
