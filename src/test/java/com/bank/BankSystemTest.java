package com.bank;

import com.bank.exception.AccountFrozenException;
import com.bank.exception.BankException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.InvalidAmountException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.AnalyticsSummary;
import com.bank.model.Category;
import com.bank.model.CategoryBreakdown;
import com.bank.model.CheckingAccount;
import com.bank.model.CreditAccount;
import com.bank.model.SavingsAccount;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.repository.AccountRepository;
import com.bank.repository.FileAccountRepository;
import com.bank.repository.FileTransactionRepository;
import com.bank.repository.TransactionRepository;
import com.bank.service.AccountService;
import com.bank.service.AnalyticsService;
import com.bank.service.TransactionService;
import com.bank.service.TransferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Модульные тесты JUnit 5 для бизнес-логики банковской системы Alatau Bank.
 * Изолированы через @TempDir и не затрагивают рабочие файлы data/*.json.
 */
class BankSystemTest {

    @TempDir
    Path tempDir;

    private Path accountsFile;
    private Path transactionsFile;
    private AccountRepository accountRepository;
    private TransactionRepository transactionRepository;
    private AccountService accountService;
    private TransferService transferService;
    private TransactionService transactionService;
    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        accountsFile = tempDir.resolve("accounts.json");
        transactionsFile = tempDir.resolve("transactions.json");
        accountRepository = new FileAccountRepository(accountsFile);
        transactionRepository = new FileTransactionRepository(transactionsFile);

        ReentrantLock lock = new ReentrantLock();
        accountService = new AccountService(accountRepository, transactionRepository, lock);
        transferService = new TransferService(accountRepository, transactionRepository, lock);
        transactionService = new TransactionService(transactionRepository, accountRepository);
        analyticsService = new AnalyticsService(accountRepository, transactionRepository);
    }

    @Test
    @DisplayName("1. Полиморфный расчёт комиссий с учётом границ minFee и maxFee (clampFee)")
    void testPolymorphicFeeCalculationAndClamping() {
        LocalDateTime now = LocalDateTime.now();
        Account checking = new CheckingAccount(
                "acc-chk", "Демо Клиент", "KZ01125KZT0000000001",
                new BigDecimal("100000.00"), "KZT", AccountStatus.ACTIVE, now
        );
        Account savings = new SavingsAccount(
                "acc-sav", "Демо Клиент", "KZ02125KZT0000000002",
                new BigDecimal("100000.00"), "KZT", AccountStatus.ACTIVE, now,
                new BigDecimal("7.50"), new BigDecimal("1500.00")
        );
        Account credit = new CreditAccount(
                "acc-crd", "Демо Клиент", "KZ03125KZT0000000003",
                new BigDecimal("0.00"), "KZT", AccountStatus.ACTIVE, now,
                new BigDecimal("50000.00")
        );

        // Checking: 0.5%, мин. 5.00, макс. 50.00
        assertEquals(new BigDecimal("5.00"), checking.calculateFee(new BigDecimal("100.00")));
        assertEquals(new BigDecimal("10.00"), checking.calculateFee(new BigDecimal("2000.00")));
        assertEquals(new BigDecimal("50.00"), checking.calculateFee(new BigDecimal("50000.00")));

        // Savings: 1.5%, мин. 10.00, макс. 100.00
        assertEquals(new BigDecimal("10.00"), savings.calculateFee(new BigDecimal("100.00")));
        assertEquals(new BigDecimal("15.00"), savings.calculateFee(new BigDecimal("1000.00")));
        assertEquals(new BigDecimal("100.00"), savings.calculateFee(new BigDecimal("10000.00")));

        // Credit: 2.5%, мин. 15.00, макс. 200.00
        assertEquals(new BigDecimal("15.00"), credit.calculateFee(new BigDecimal("100.00")));
        assertEquals(new BigDecimal("25.00"), credit.calculateFee(new BigDecimal("1000.00")));
        assertEquals(new BigDecimal("200.00"), credit.calculateFee(new BigDecimal("20000.00")));
    }

    @Test
    @DisplayName("2. Внутренний перевод между счетами и сохранение состояния при перезагрузке репозитория")
    void testInternalTransferAndRepositoryPersistenceReload() {
        Account checking = accountService.createAccount(
                "Демо Клиент", AccountType.CHECKING, "KZT",
                new BigDecimal("5000.00"), null, null, null
        );
        Account savings = accountService.createAccount(
                "Демо Клиент", AccountType.SAVINGS, "KZT",
                new BigDecimal("1000.00"), new BigDecimal("7.50"), new BigDecimal("1500.00"), null
        );

        TransferService.TransferResult result = transferService.transfer(
                checking.getId(), savings.getId(), new BigDecimal("1000.00"), "Накопления"
        );

        assertEquals(new BigDecimal("5.00"), result.transaction().getFee());
        assertEquals(new BigDecimal("3995.00"), result.fromAccount().getBalance());
        assertEquals(new BigDecimal("2000.00"), result.toAccount().getBalance());

        // Имитация перезапуска: создаём новые файловые репозитории поверх тех же JSON-файлов
        AccountRepository reloadedAccounts = new FileAccountRepository(accountsFile);
        TransactionRepository reloadedTx = new FileTransactionRepository(transactionsFile);

        Account reloadedFrom = reloadedAccounts.findById(checking.getId()).orElseThrow();
        Account reloadedTo = reloadedAccounts.findById(savings.getId()).orElseThrow();

        assertInstanceOf(CheckingAccount.class, reloadedFrom);
        assertInstanceOf(SavingsAccount.class, reloadedTo);
        assertEquals(new BigDecimal("3995.00"), reloadedFrom.getBalance());
        assertEquals(new BigDecimal("2000.00"), reloadedTo.getBalance());
        assertTrue(reloadedTx.findById(result.transaction().getId()).isPresent());
    }

    @Test
    @DisplayName("3. Внешний перевод по номеру телефона и валидация некорректного номера")
    void testExternalTransferAndInvalidPhoneValidation() {
        Account checking = accountService.createAccount(
                "Демо Клиент", AccountType.CHECKING, "KZT",
                new BigDecimal("1000.00"), null, null, null
        );

        TransferService.ExternalTransferResult extResult = transferService.transferExternal(
                checking.getId(), "+7 777 123 45 67", "Данияр",
                new BigDecimal("200.00"), "Оплата услуг"
        );

        Transaction tx = extResult.transaction();
        assertEquals(TransactionType.EXTERNAL_TRANSFER, tx.getType());
        assertNull(tx.getToAccountId());
        assertEquals("+7 777 123 45 67", tx.getRecipientPhone());
        assertEquals("Данияр", tx.getRecipientName());
        assertEquals(new BigDecimal("5.00"), tx.getFee());
        assertEquals(new BigDecimal("795.00"), extResult.fromAccount().getBalance());

        BankException phoneError = assertThrows(BankException.class, () ->
                transferService.transferExternal(
                        checking.getId(), "123", "Тест", new BigDecimal("100.00"), "Ошибка"
                )
        );
        assertEquals(400, phoneError.getHttpStatus());
        assertEquals("INVALID_PHONE", phoneError.getErrorCode());
        assertEquals(new BigDecimal("795.00"), accountService.getAccountById(checking.getId()).getBalance());
    }

    @Test
    @DisplayName("4. Выброс InvalidAmountException при нулевой или отрицательной сумме операции")
    void testInvalidAmountExceptionOnZeroAndNegativeAmounts() {
        Account checking = accountService.createAccount(
                "Демо Клиент", AccountType.CHECKING, "KZT",
                new BigDecimal("1000.00"), null, null, null
        );
        Account savings = accountService.createAccount(
                "Демо Клиент", AccountType.SAVINGS, "KZT",
                new BigDecimal("500.00"), new BigDecimal("7.50"), new BigDecimal("1500.00"), null
        );

        assertThrows(InvalidAmountException.class, () ->
                accountService.deposit(checking.getId(), BigDecimal.ZERO, null, "Ноль")
        );
        assertThrows(InvalidAmountException.class, () ->
                accountService.withdraw(checking.getId(), new BigDecimal("-50.00"), Category.OTHER, "Минус")
        );
        assertThrows(InvalidAmountException.class, () ->
                transferService.transfer(checking.getId(), savings.getId(), new BigDecimal("-10.00"), "Минус")
        );
    }

    @Test
    @DisplayName("5. Выброс AccountFrozenException при попытке списания с замороженного счёта")
    void testAccountFrozenBlocksDebitAndTransfer() {
        Account checking = accountService.createAccount(
                "Демо Клиент", AccountType.CHECKING, "KZT",
                new BigDecimal("2000.00"), null, null, null
        );
        Account savings = accountService.createAccount(
                "Демо Клиент", AccountType.SAVINGS, "KZT",
                new BigDecimal("500.00"), new BigDecimal("7.50"), new BigDecimal("1500.00"), null
        );

        accountService.setAccountStatus(checking.getId(), AccountStatus.FROZEN);

        assertThrows(AccountFrozenException.class, () ->
                accountService.withdraw(checking.getId(), new BigDecimal("100.00"), Category.OTHER, "Попытка")
        );
        assertThrows(AccountFrozenException.class, () ->
                transferService.transfer(checking.getId(), savings.getId(), new BigDecimal("100.00"), "Попытка")
        );
        assertEquals(new BigDecimal("2000.00"), accountService.getAccountById(checking.getId()).getBalance());
    }

    @Test
    @DisplayName("6. Накопительный счёт: лимит разового списания проверяется вместе с комиссией")
    void testSavingsWithdrawalLimitIncludesCommission() {
        Account savings = accountService.createAccount(
                "Демо Клиент", AccountType.SAVINGS, "KZT",
                new BigDecimal("5000.00"), new BigDecimal("7.50"), new BigDecimal("1500.00"), null
        );
        Account checking = accountService.createAccount(
                "Демо Клиент", AccountType.CHECKING, "KZT",
                new BigDecimal("100.00"), null, null, null
        );

        // 1500.00 + 22.50 (1.5%) = 1522.50 > 1500.00 -> отказ без изменения баланса
        InvalidAmountException limitEx = assertThrows(InvalidAmountException.class, () ->
                transferService.transfer(savings.getId(), checking.getId(), new BigDecimal("1500.00"), "Сверх лимита")
        );
        assertTrue(limitEx.getMessage().contains("с учётом комиссии"));
        assertEquals(new BigDecimal("5000.00"), accountService.getAccountById(savings.getId()).getBalance());

        // 1470.00 + 22.05 (1.5%) = 1492.05 <= 1500.00 -> успешно
        TransferService.TransferResult ok = transferService.transfer(
                savings.getId(), checking.getId(), new BigDecimal("1470.00"), "В пределах лимита"
        );
        assertEquals(new BigDecimal("3507.95"), ok.fromAccount().getBalance());
    }

    @Test
    @DisplayName("7. Кредитный счёт: разрешённый овердрафт и выброс InsufficientFundsException при превышении")
    void testCreditAccountOverdraftAndLimitExceeded() {
        Account credit = accountService.createAccount(
                "Демо Клиент", AccountType.CREDIT, "KZT",
                new BigDecimal("200.00"), null, null, new BigDecimal("5000.00")
        );

        accountService.withdraw(credit.getId(), new BigDecimal("1200.00"), Category.OTHER, "Покупка в кредит");
        CreditAccount updated = (CreditAccount) accountService.getAccountById(credit.getId());
        assertEquals(new BigDecimal("-1000.00"), updated.getBalance());
        assertEquals(new BigDecimal("4000.00"), updated.getAvailableBalance());
        assertEquals(new BigDecimal("1000.00"), updated.getUsedCredit());

        assertThrows(InsufficientFundsException.class, () ->
                accountService.withdraw(credit.getId(), new BigDecimal("4500.00"), Category.OTHER, "Сверх лимита")
        );
        assertEquals(new BigDecimal("-1000.00"), accountService.getAccountById(credit.getId()).getBalance());
    }

    @Test
    @DisplayName("8. Аналитика Stream API (groupingBy + сортировка), фильтрация и экспорт CSV с UTF-8 BOM")
    void testAnalyticsStreamGroupingTransactionFilterAndCsvExport() {
        Account checking = accountService.createAccount(
                "Демо Клиент", AccountType.CHECKING, "KZT",
                BigDecimal.ZERO, null, null, null
        );

        accountService.deposit(checking.getId(), new BigDecimal("5000.00"), null, "Зарплата");
        accountService.withdraw(checking.getId(), new BigDecimal("1200.00"), Category.HOUSING, "Аренда");
        accountService.withdraw(checking.getId(), new BigDecimal("300.00"), Category.FOOD, "Продукты 1");
        accountService.withdraw(checking.getId(), new BigDecimal("200.00"), Category.FOOD, "Продукты 2");
        transferService.transferExternal(
                checking.getId(), "+7 701 555 44 33", "Получатель", new BigDecimal("100.00"), "Перевод"
        );

        AnalyticsSummary summary = analyticsService.getAnalytics(30, null);
        assertEquals(new BigDecimal("3195.00"), summary.getTotalBalance());
        assertEquals(new BigDecimal("5000.00"), summary.getTotalIncome());
        assertEquals(new BigDecimal("1805.00"), summary.getTotalExpenses());
        assertEquals(new BigDecimal("5.00"), summary.getTotalFees());
        assertEquals(new BigDecimal("63.9"), summary.getSavingsRate());

        List<CategoryBreakdown> breakdown = summary.getCategoryBreakdown();
        assertEquals(3, breakdown.size());
        assertEquals(Category.HOUSING, breakdown.get(0).getCategory());
        assertEquals(new BigDecimal("1200.00"), breakdown.get(0).getAmount());
        assertEquals(1, breakdown.get(0).getTransactionCount());
        assertEquals(Category.FOOD, breakdown.get(1).getCategory());
        assertEquals(new BigDecimal("500.00"), breakdown.get(1).getAmount());
        assertEquals(2, breakdown.get(1).getTransactionCount());
        assertEquals(Category.TRANSFER, breakdown.get(2).getCategory());
        assertEquals(new BigDecimal("105.00"), breakdown.get(2).getAmount());

        List<Transaction> foodWithdrawals = transactionService.getTransactions(
                checking.getId(), TransactionType.WITHDRAWAL, Category.FOOD, null, null
        );
        assertEquals(2, foodWithdrawals.size());

        String txCsv = transactionService.exportToCsv(checking.getId(), null, null, null);
        assertTrue(txCsv.startsWith("\uFEFF"));
        assertTrue(txCsv.contains("Аренда"));

        String analyticsCsv = analyticsService.exportAnalyticsCsv(30, null);
        assertTrue(analyticsCsv.startsWith("\uFEFF"));
        assertTrue(analyticsCsv.contains("Сводные показатели за период"));
        assertTrue(analyticsCsv.contains("Разбивка расходов по категориям"));
        assertTrue(analyticsCsv.contains("Динамика по дням"));
    }
}
