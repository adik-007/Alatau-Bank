package com.bank.service;

import com.bank.exception.AccountNotFoundException;
import com.bank.exception.BankException;
import com.bank.exception.InvalidAmountException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Category;
import com.bank.model.CheckingAccount;
import com.bank.model.CreditAccount;
import com.bank.model.SavingsAccount;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.repository.AccountRepository;
import com.bank.repository.TransactionRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Сервис управления счетами: открытие, пополнение, снятие, заморозка и закрытие.
 * Все мутирующие операции синхронизируются общей банковской блокировкой.
 */
public class AccountService {

    private static final String DEFAULT_CURRENCY = "KZT";
    private static final BigDecimal DEFAULT_INTEREST_RATE = new BigDecimal("6.50");
    private static final BigDecimal DEFAULT_WITHDRAWAL_LIMIT = new BigDecimal("1500.00");
    private static final BigDecimal DEFAULT_CREDIT_LIMIT = new BigDecimal("3000.00");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final ReentrantLock bankLock;

    public record AccountOperationResult(Account account, Transaction transaction) {
    }

    public AccountService(AccountRepository accountRepository,
                          TransactionRepository transactionRepository,
                          ReentrantLock bankLock) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.bankLock = bankLock;
    }

    public List<Account> getAllAccounts() {
        return accountRepository.findAll();
    }

    public Account getAccountById(String accountId) {
        if (accountId == null || accountId.isBlank()) {
            throw new BankException(400, "INVALID_ACCOUNT_ID", "Идентификатор счёта не указан");
        }
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    /**
     * Открывает новый счёт выбранного типа и при ненулевом начальном взносе фиксирует транзакцию.
     */
    public Account createAccount(String ownerName,
                                 AccountType type,
                                 String currency,
                                 BigDecimal initialDeposit,
                                 BigDecimal interestRate,
                                 BigDecimal withdrawalLimit,
                                 BigDecimal creditLimit) {
        if (ownerName == null || ownerName.isBlank()) {
            throw new BankException(400, "INVALID_OWNER", "Имя владельца счёта обязательно");
        }
        if (type == null) {
            throw new BankException(400, "INVALID_ACCOUNT_TYPE", "Тип счёта обязателен");
        }
        String normalizedCurrency = normalizeCurrency(currency);
        BigDecimal normalizedInitial = initialDeposit == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : initialDeposit.setScale(2, RoundingMode.HALF_UP);
        if (normalizedInitial.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidAmountException("Начальный баланс не может быть отрицательным");
        }

        bankLock.lock();
        try {
            String accountId = generateAccountId();
            String iban = generateUniqueIban(normalizedCurrency);
            LocalDateTime now = LocalDateTime.now();

            Account created = switch (type) {
                case CHECKING -> new CheckingAccount(
                        accountId, ownerName.trim(), iban, normalizedInitial,
                        normalizedCurrency, AccountStatus.ACTIVE, now
                );
                case SAVINGS -> {
                    BigDecimal rate = requirePositiveOrDefault(
                            interestRate, DEFAULT_INTEREST_RATE, "Процентная ставка");
                    if (rate.compareTo(new BigDecimal("100")) > 0) {
                        throw new InvalidAmountException("Процентная ставка не может превышать 100%");
                    }
                    BigDecimal limit = requirePositiveOrDefault(
                            withdrawalLimit, DEFAULT_WITHDRAWAL_LIMIT, "Лимит снятия");
                    yield new SavingsAccount(
                            accountId, ownerName.trim(), iban, normalizedInitial,
                            normalizedCurrency, AccountStatus.ACTIVE, now, rate, limit
                    );
                }
                case CREDIT -> {
                    BigDecimal limit = requirePositiveOrDefault(
                            creditLimit, DEFAULT_CREDIT_LIMIT, "Кредитный лимит");
                    yield new CreditAccount(
                            accountId, ownerName.trim(), iban, normalizedInitial,
                            normalizedCurrency, AccountStatus.ACTIVE, now, limit
                    );
                }
            };

            accountRepository.save(created);

            if (normalizedInitial.compareTo(BigDecimal.ZERO) > 0) {
                Transaction initialTx = new Transaction(
                        generateTransactionId(),
                        null,
                        created.getId(),
                        normalizedInitial,
                        BigDecimal.ZERO,
                        TransactionType.DEPOSIT,
                        Category.OTHER,
                        "Начальное пополнение при открытии счёта",
                        now,
                        "COMPLETED"
                );
                transactionRepository.save(initialTx);
            }

            return created;
        } finally {
            bankLock.unlock();
        }
    }

    /**
     * Пополняет указанный счёт и сохраняет запись транзакции DEPOSIT.
     * Категория необязательна: при отсутствии устанавливается Category.OTHER.
     */
    public AccountOperationResult deposit(String accountId,
                                          BigDecimal amount,
                                          Category category,
                                          String description) {
        BigDecimal validAmount = requirePositiveAmount(amount, "Сумма пополнения");
        bankLock.lock();
        try {
            Account account = getAccountById(accountId);
            account.credit(validAmount);
            accountRepository.save(account);

            String finalDesc = (description == null || description.isBlank())
                    ? "Пополнение счёта"
                    : description.trim();
            Transaction tx = new Transaction(
                    generateTransactionId(),
                    null,
                    account.getId(),
                    validAmount,
                    BigDecimal.ZERO,
                    TransactionType.DEPOSIT,
                    category != null ? category : Category.OTHER,
                    finalDesc,
                    LocalDateTime.now(),
                    "COMPLETED"
            );
            transactionRepository.save(tx);
            return new AccountOperationResult(account, tx);
        } finally {
            bankLock.unlock();
        }
    }

    /**
     * Снимает средства со счёта с учётом полиморфных ограничений типа счёта.
     */
    public AccountOperationResult withdraw(String accountId,
                                           BigDecimal amount,
                                           Category category,
                                           String description) {
        BigDecimal validAmount = requirePositiveAmount(amount, "Сумма снятия");
        bankLock.lock();
        try {
            Account account = getAccountById(accountId);
            account.debit(validAmount, BigDecimal.ZERO);
            accountRepository.save(account);

            String finalDesc = (description == null || description.isBlank())
                    ? "Снятие средств со счёта"
                    : description.trim();
            Transaction tx = new Transaction(
                    generateTransactionId(),
                    account.getId(),
                    null,
                    validAmount,
                    BigDecimal.ZERO,
                    TransactionType.WITHDRAWAL,
                    category != null ? category : Category.OTHER,
                    finalDesc,
                    LocalDateTime.now(),
                    "COMPLETED"
            );
            transactionRepository.save(tx);
            return new AccountOperationResult(account, tx);
        } finally {
            bankLock.unlock();
        }
    }

    /**
     * Изменяет статус счёта (ACTIVE / FROZEN).
     */
    public Account setAccountStatus(String accountId, AccountStatus status) {
        if (status == null) {
            throw new BankException(400, "INVALID_STATUS", "Статус счёта не указан");
        }
        bankLock.lock();
        try {
            Account account = getAccountById(accountId);
            account.setStatus(status);
            return accountRepository.save(account);
        } finally {
            bankLock.unlock();
        }
    }

    /**
     * Закрывает счёт при условии нулевого баланса.
     */
    public void closeAccount(String accountId) {
        bankLock.lock();
        try {
            Account account = getAccountById(accountId);
            if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
                String unit = DEFAULT_CURRENCY.equals(account.getCurrency()) ? "₸" : account.getCurrency();
                throw new BankException(
                        409,
                        "NON_ZERO_BALANCE",
                        "Для закрытия счёта баланс должен быть равен 0,00 " + unit
                );
            }
            accountRepository.deleteById(account.getId());
        } finally {
            bankLock.unlock();
        }
    }

    private static BigDecimal requirePositiveAmount(BigDecimal amount, String label) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException(label + " должна быть больше нуля");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal requirePositiveOrDefault(BigDecimal value, BigDecimal fallback, String label) {
        if (value == null) {
            return fallback;
        }
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException(label + " должен быть больше нуля");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return DEFAULT_CURRENCY;
        }
        String normalized = currency.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z]{3}")) {
            throw new BankException(400, "INVALID_CURRENCY", "Код валюты должен состоять из 3 латинских букв");
        }
        return normalized;
    }

    private static String generateAccountId() {
        return "acc-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String generateTransactionId() {
        return "tx-" + UUID.randomUUID().toString().substring(0, 10);
    }

    private String generateUniqueIban(String currency) {
        String candidate;
        do {
            if ("EUR".equals(currency)) {
                candidate = "DE89" + randomDigits(18);
            } else {
                candidate = "KZ" + randomDigits(2) + "125KZT" + randomDigits(10);
            }
        } while (accountRepository.findByIban(candidate).isPresent());
        return candidate;
    }

    private static String randomDigits(int count) {
        StringBuilder digits = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            digits.append(RANDOM.nextInt(10));
        }
        return digits.toString();
    }
}
