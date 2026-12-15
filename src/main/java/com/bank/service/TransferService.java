package com.bank.service;

import com.bank.exception.AccountNotFoundException;
import com.bank.exception.BankException;
import com.bank.exception.InvalidAmountException;
import com.bank.model.Account;
import com.bank.model.Category;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.TransferPreview;
import com.bank.repository.AccountRepository;
import com.bank.repository.TransactionRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Сервис атомарных переводов (между счетами и внешних по номеру телефона).
 * Рассчитывает комиссию через полиморфизм Account и гарантирует откат при сбое.
 */
public class TransferService {

    private static final String DEFAULT_CURRENCY = "KZT";

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final ReentrantLock bankLock;

    public record TransferResult(Transaction transaction, Account fromAccount, Account toAccount) {
    }

    public record ExternalTransferResult(Transaction transaction, Account fromAccount) {
    }

    public TransferService(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           ReentrantLock bankLock) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.bankLock = bankLock;
    }

    /**
     * Вычисляет комиссию и проверяет бизнес-ограничения внутреннего перевода без изменения балансов.
     */
    public TransferPreview previewTransfer(String fromAccountId, String toAccountId, BigDecimal amount) {
        if (fromAccountId == null || fromAccountId.isBlank()) {
            return invalidPreview(fromAccountId, toAccountId, null, amount, "Выберите счёт списания");
        }
        Account fromAccount = accountRepository.findById(fromAccountId).orElse(null);
        if (fromAccount == null) {
            return invalidPreview(fromAccountId, toAccountId, null, amount, "Счёт списания не найден");
        }

        BigDecimal safeAmount = normalizeSafeAmount(amount);
        BigDecimal feeRatePercent = fromAccount.getFeeRatePercent();
        BigDecimal minFee = fromAccount.getMinFee();
        BigDecimal maxFee = fromAccount.getMaxFee();
        String currency = fromAccount.getCurrency();
        String typeLabel = fromAccount.getType().getDisplayName();

        if (safeAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return new TransferPreview(
                    fromAccountId, toAccountId, null, safeAmount,
                    zero(), feeRatePercent, minFee, maxFee,
                    zero(), fromAccount.getAvailableBalance(),
                    currency, typeLabel, false,
                    "Введите сумму перевода больше 0"
            );
        }

        BigDecimal fee = fromAccount.calculateFee(safeAmount);
        BigDecimal totalDebit = safeAmount.add(fee).setScale(2, RoundingMode.HALF_UP);
        BigDecimal availableAfter = fromAccount.getAvailableBalance().subtract(totalDebit)
                .setScale(2, RoundingMode.HALF_UP);

        if (toAccountId == null || toAccountId.isBlank()) {
            return new TransferPreview(
                    fromAccountId, toAccountId, null, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, false,
                    "Выберите счёт зачисления"
            );
        }
        if (fromAccountId.equals(toAccountId)) {
            return new TransferPreview(
                    fromAccountId, toAccountId, null, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, false,
                    "Счёт списания и счёт зачисления должны отличаться"
            );
        }

        Account toAccount = accountRepository.findById(toAccountId).orElse(null);
        if (toAccount == null) {
            return new TransferPreview(
                    fromAccountId, toAccountId, null, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, false,
                    "Счёт зачисления не найден"
            );
        }

        try {
            validateAccountsForTransfer(fromAccount, toAccount, safeAmount, fee);
            return new TransferPreview(
                    fromAccountId, toAccountId, null, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, true,
                    "Перевод доступен к выполнению"
            );
        } catch (BankException ex) {
            return new TransferPreview(
                    fromAccountId, toAccountId, null, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, false,
                    ex.getMessage()
            );
        }
    }

    /**
     * Предпросмотр внешнего перевода по номеру телефона (без изменения балансов).
     */
    public TransferPreview previewExternalTransfer(String fromAccountId,
                                                   String recipientPhone,
                                                   BigDecimal amount) {
        if (fromAccountId == null || fromAccountId.isBlank()) {
            return invalidPreview(fromAccountId, null, recipientPhone, amount, "Выберите счёт списания");
        }
        Account fromAccount = accountRepository.findById(fromAccountId).orElse(null);
        if (fromAccount == null) {
            return invalidPreview(fromAccountId, null, recipientPhone, amount, "Счёт списания не найден");
        }

        BigDecimal safeAmount = normalizeSafeAmount(amount);
        BigDecimal feeRatePercent = fromAccount.getFeeRatePercent();
        BigDecimal minFee = fromAccount.getMinFee();
        BigDecimal maxFee = fromAccount.getMaxFee();
        String currency = fromAccount.getCurrency();
        String typeLabel = fromAccount.getType().getDisplayName();
        String cleanPhone = recipientPhone != null ? recipientPhone.trim() : null;

        if (safeAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return new TransferPreview(
                    fromAccountId, null, cleanPhone, safeAmount,
                    zero(), feeRatePercent, minFee, maxFee,
                    zero(), fromAccount.getAvailableBalance(),
                    currency, typeLabel, false,
                    "Введите сумму перевода больше 0"
            );
        }

        BigDecimal fee = fromAccount.calculateFee(safeAmount);
        BigDecimal totalDebit = safeAmount.add(fee).setScale(2, RoundingMode.HALF_UP);
        BigDecimal availableAfter = fromAccount.getAvailableBalance().subtract(totalDebit)
                .setScale(2, RoundingMode.HALF_UP);

        try {
            String normalizedPhone = validateAndNormalizePhone(recipientPhone);
            fromAccount.ensureActive();
            fromAccount.validateDebit(safeAmount, fee);
            return new TransferPreview(
                    fromAccountId, null, normalizedPhone, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, true,
                    "Перевод по номеру телефона доступен к выполнению"
            );
        } catch (BankException ex) {
            return new TransferPreview(
                    fromAccountId, null, cleanPhone, safeAmount, fee, feeRatePercent, minFee, maxFee,
                    totalDebit, availableAfter, currency, typeLabel, false,
                    ex.getMessage()
            );
        }
    }

    /**
     * Выполняет атомарный внутренний перевод между двумя счетами.
     * При возникновении исключения выполняется откат исходных балансов.
     */
    public TransferResult transfer(String fromAccountId,
                                   String toAccountId,
                                   BigDecimal amount,
                                   String description) {
        if (fromAccountId == null || fromAccountId.isBlank()
                || toAccountId == null || toAccountId.isBlank()) {
            throw new BankException(400, "INVALID_ACCOUNTS", "Укажите счёт списания и счёт зачисления");
        }
        if (fromAccountId.equals(toAccountId)) {
            throw new BankException(400, "SAME_ACCOUNT", "Нельзя перевести средства на тот же самый счёт");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Сумма перевода должна быть больше нуля");
        }
        BigDecimal normalizedAmount = amount.setScale(2, RoundingMode.HALF_UP);

        bankLock.lock();
        try {
            Account fromAccount = accountRepository.findById(fromAccountId)
                    .orElseThrow(() -> new AccountNotFoundException(fromAccountId));
            Account toAccount = accountRepository.findById(toAccountId)
                    .orElseThrow(() -> new AccountNotFoundException(toAccountId));

            BigDecimal fee = fromAccount.calculateFee(normalizedAmount);
            validateAccountsForTransfer(fromAccount, toAccount, normalizedAmount, fee);

            // Снимок исходных балансов для гарантированного отката при сбое
            BigDecimal originalFromBalance = fromAccount.getBalance();
            BigDecimal originalToBalance = toAccount.getBalance();

            try {
                fromAccount.debit(normalizedAmount, fee);
                toAccount.credit(normalizedAmount);
                accountRepository.saveAll(List.of(fromAccount, toAccount));

                String finalDesc = (description == null || description.isBlank())
                        ? "Перевод между счетами"
                        : description.trim();

                Transaction tx = new Transaction(
                        "tx-" + UUID.randomUUID().toString().substring(0, 10),
                        fromAccount.getId(),
                        toAccount.getId(),
                        normalizedAmount,
                        fee,
                        TransactionType.TRANSFER,
                        Category.TRANSFER,
                        finalDesc,
                        LocalDateTime.now(),
                        "COMPLETED"
                );
                transactionRepository.save(tx);
                return new TransferResult(tx, fromAccount, toAccount);
            } catch (RuntimeException ex) {
                fromAccount.restoreBalance(originalFromBalance);
                toAccount.restoreBalance(originalToBalance);
                try {
                    accountRepository.saveAll(List.of(fromAccount, toAccount));
                } catch (RuntimeException suppressed) {
                    ex.addSuppressed(suppressed);
                }
                throw ex;
            }
        } finally {
            bankLock.unlock();
        }
    }

    /**
     * Выполняет внешний перевод по номеру телефона с полиморфной проверкой комиссии и лимита.
     * Средства списываются со счёта отправителя (toAccountId = null), при ошибке выполняется откат.
     */
    public ExternalTransferResult transferExternal(String fromAccountId,
                                                   String recipientPhone,
                                                   String recipientName,
                                                   BigDecimal amount,
                                                   String description) {
        if (fromAccountId == null || fromAccountId.isBlank()) {
            throw new BankException(400, "INVALID_ACCOUNT_ID", "Укажите счёт списания");
        }
        String normalizedPhone = validateAndNormalizePhone(recipientPhone);
        String cleanName = (recipientName == null || recipientName.isBlank()) ? null : recipientName.trim();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Сумма перевода должна быть больше нуля");
        }
        BigDecimal normalizedAmount = amount.setScale(2, RoundingMode.HALF_UP);

        bankLock.lock();
        try {
            Account fromAccount = accountRepository.findById(fromAccountId)
                    .orElseThrow(() -> new AccountNotFoundException(fromAccountId));

            fromAccount.ensureActive();
            BigDecimal fee = fromAccount.calculateFee(normalizedAmount);
            fromAccount.validateDebit(normalizedAmount, fee);

            BigDecimal originalBalance = fromAccount.getBalance();
            try {
                fromAccount.debit(normalizedAmount, fee);
                accountRepository.save(fromAccount);

                String finalDesc = (description == null || description.isBlank())
                        ? "Перевод по номеру " + normalizedPhone
                        : description.trim();

                Transaction tx = new Transaction(
                        "tx-" + UUID.randomUUID().toString().substring(0, 10),
                        fromAccount.getId(),
                        null,
                        normalizedAmount,
                        fee,
                        TransactionType.EXTERNAL_TRANSFER,
                        Category.TRANSFER,
                        finalDesc,
                        LocalDateTime.now(),
                        "COMPLETED",
                        normalizedPhone,
                        cleanName
                );
                transactionRepository.save(tx);
                return new ExternalTransferResult(tx, fromAccount);
            } catch (RuntimeException ex) {
                fromAccount.restoreBalance(originalBalance);
                try {
                    accountRepository.save(fromAccount);
                } catch (RuntimeException suppressed) {
                    ex.addSuppressed(suppressed);
                }
                throw ex;
            }
        } finally {
            bankLock.unlock();
        }
    }

    private static String validateAndNormalizePhone(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new BankException(400, "INVALID_PHONE",
                    "Укажите номер телефона получателя (например, +7 777 123 45 67)");
        }
        String trimmed = rawPhone.trim();
        if (!trimmed.matches("[0-9+\\-\\s()]+")) {
            throw new BankException(400, "INVALID_PHONE",
                    "Номер телефона содержит недопустимые символы");
        }
        String digitsOnly = trimmed.replaceAll("\\D", "");
        if (digitsOnly.length() < 10 || digitsOnly.length() > 15) {
            throw new BankException(400, "INVALID_PHONE",
                    "Номер телефона должен содержать от 10 до 15 цифр (например, +7 777 123 45 67)");
        }
        return trimmed;
    }

    private static void validateAccountsForTransfer(Account fromAccount,
                                                    Account toAccount,
                                                    BigDecimal amount,
                                                    BigDecimal fee) {
        fromAccount.ensureActive();
        toAccount.ensureActive();
        if (!fromAccount.getCurrency().equalsIgnoreCase(toAccount.getCurrency())) {
            throw new BankException(
                    400,
                    "CURRENCY_MISMATCH",
                    "Валюты счетов не совпадают (" + fromAccount.getCurrency()
                            + " → " + toAccount.getCurrency() + ")"
            );
        }
        fromAccount.validateDebit(amount, fee);
    }

    private static BigDecimal normalizeSafeAmount(BigDecimal amount) {
        return amount == null ? zero() : amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static TransferPreview invalidPreview(String fromId,
                                                  String toId,
                                                  String recipientPhone,
                                                  BigDecimal amount,
                                                  String message) {
        BigDecimal zero = zero();
        BigDecimal safeAmount = normalizeSafeAmount(amount);
        return new TransferPreview(
                fromId, toId, recipientPhone, safeAmount, zero, zero, zero, zero, zero, zero,
                DEFAULT_CURRENCY, "", false, message
        );
    }
}
