package com.bank.model;

import com.bank.exception.AccountFrozenException;
import com.bank.exception.InvalidAmountException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

/**
 * Абстрактная базовая модель банковского счёта.
 * Инкапсулирует состояние счёта и определяет полиморфный контракт расчёта
 * комиссий (включая границы min/max), проверки лимитов списания и доступного остатка.
 */
public abstract class Account {

    protected final String id;
    protected final String ownerName;
    protected final String iban;
    protected BigDecimal balance;
    protected final String currency;
    protected AccountStatus status;
    protected final AccountType type;
    protected final LocalDateTime createdAt;

    protected Account(String id,
                      String ownerName,
                      String iban,
                      BigDecimal balance,
                      String currency,
                      AccountStatus status,
                      AccountType type,
                      LocalDateTime createdAt) {
        this.id = Objects.requireNonNull(id, "id не может быть null");
        this.ownerName = Objects.requireNonNull(ownerName, "ownerName не может быть null");
        this.iban = Objects.requireNonNull(iban, "iban не может быть null");
        this.balance = normalizeMoney(balance);
        this.currency = Objects.requireNonNull(currency, "currency не может быть null");
        this.status = status != null ? status : AccountStatus.ACTIVE;
        this.type = Objects.requireNonNull(type, "type не может быть null");
        this.createdAt = createdAt != null ? createdAt : LocalDateTime.now();
    }

    /**
     * Проверяет, что счёт не заморожен перед выполнением финансовой операции.
     */
    public void ensureActive() {
        if (status == AccountStatus.FROZEN) {
            throw new AccountFrozenException(id);
        }
    }

    /**
     * Зачисляет средства на счёт после проверки его активности и корректности суммы.
     */
    public void credit(BigDecimal amount) {
        ensureActive();
        BigDecimal validAmount = requirePositiveAmount(amount, "Сумма пополнения");
        this.balance = normalizeMoney(this.balance.add(validAmount));
    }

    /**
     * Списывает сумму операции и комиссию с применением полиморфной проверки лимитов.
     */
    public void debit(BigDecimal amount, BigDecimal fee) {
        ensureActive();
        BigDecimal validAmount = requirePositiveAmount(amount, "Сумма списания");
        BigDecimal validFee = fee == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : normalizeMoney(fee);
        if (validFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidAmountException("Комиссия не может быть отрицательной");
        }
        validateDebit(validAmount, validFee);
        this.balance = normalizeMoney(this.balance.subtract(validAmount.add(validFee)));
    }

    /**
     * Восстанавливает баланс при откате атомарной транзакции.
     */
    public void restoreBalance(BigDecimal originalBalance) {
        this.balance = normalizeMoney(originalBalance);
    }

    /**
     * Полиморфный расчёт комиссии за перевод с учётом минимального и максимального порога.
     */
    public abstract BigDecimal calculateFee(BigDecimal amount);

    /**
     * Процентная ставка комиссии за перевод (например, 0.50 для 0.5%).
     */
    public abstract BigDecimal getFeeRatePercent();

    /**
     * Минимальная комиссия за перевод для данного типа счёта.
     */
    public abstract BigDecimal getMinFee();

    /**
     * Максимальная комиссия за перевод для данного типа счёта.
     */
    public abstract BigDecimal getMaxFee();

    /**
     * Полиморфная проверка правил и лимитов перед списанием средств.
     */
    public abstract void validateDebit(BigDecimal amount, BigDecimal fee);

    /**
     * Возвращает доступный к трате остаток (с учётом кредитного лимита для кредитного счёта).
     */
    public abstract BigDecimal getAvailableBalance();

    /**
     * Краткое описание тарифных условий счёта для отображения в интерфейсе.
     */
    public abstract String getConditionsSummary();

    /**
     * Ограничивает расчётную комиссию диапазоном [minFee, maxFee].
     */
    protected BigDecimal clampFee(BigDecimal rawFee) {
        BigDecimal scaled = normalizeMoney(rawFee);
        BigDecimal min = normalizeMoney(getMinFee());
        BigDecimal max = normalizeMoney(getMaxFee());
        if (scaled.compareTo(min) < 0) {
            return min;
        }
        if (scaled.compareTo(max) > 0) {
            return max;
        }
        return scaled;
    }

    /**
     * Форматирует сумму с учётом валюты счёта для сообщений и условий обслуживания.
     */
    protected String formatAmount(BigDecimal value) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.forLanguageTag("ru-RU"));
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
        String formatted = df.format(normalizeMoney(value));
        return switch (currency) {
            case "KZT" -> formatted + " ₸";
            case "USD" -> formatted + " $";
            case "EUR" -> formatted + " €";
            case "GBP" -> formatted + " £";
            default -> formatted + " " + currency;
        };
    }

    protected static BigDecimal normalizeMoney(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    protected static BigDecimal requirePositiveAmount(BigDecimal amount, String label) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException(label + " должна быть больше нуля");
        }
        return normalizeMoney(amount);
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

    public String getCurrency() {
        return currency;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = Objects.requireNonNull(status, "status не может быть null");
    }

    public AccountType getType() {
        return type;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
