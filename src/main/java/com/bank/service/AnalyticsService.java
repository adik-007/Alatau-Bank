package com.bank.service;

import com.bank.exception.AccountNotFoundException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AnalyticsSummary;
import com.bank.model.BalancePoint;
import com.bank.model.Category;
import com.bank.model.CategoryBreakdown;
import com.bank.model.Transaction;
import com.bank.repository.AccountRepository;
import com.bank.repository.TransactionRepository;
import com.bank.util.CsvUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Сервис расчёта финансовой аналитики (баланс, доходы/расходы, норма сбережений,
 * разбивка по категориям через Stream API groupingBy, ежедневная динамика и экспорт CSV).
 */
public class AnalyticsService {

    private static final String DEFAULT_CURRENCY = "KZT";
    private static final DateTimeFormatter LABEL_DATE_FMT = DateTimeFormatter.ofPattern("dd.MM");
    private static final DateTimeFormatter CSV_DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    private record ExpenseEntry(Category category, BigDecimal amount) {
    }

    public AnalyticsService(AccountRepository accountRepository,
                            TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Формирует полную финансовую сводку за период (в днях) для всех счетов или выбранного счёта.
     */
    public AnalyticsSummary getAnalytics(int requestedDays, String accountId) {
        int periodDays = Math.max(1, Math.min(365, requestedDays <= 0 ? 30 : requestedDays));
        boolean singleAccountScope = accountId != null && !accountId.isBlank();

        List<Account> allAccounts = accountRepository.findAll();
        List<Account> scopedAccounts;
        if (singleAccountScope) {
            Account target = accountRepository.findById(accountId)
                    .orElseThrow(() -> new AccountNotFoundException(accountId));
            scopedAccounts = List.of(target);
        } else {
            scopedAccounts = allAccounts;
        }

        BigDecimal totalBalance = zero();
        BigDecimal totalAvailable = zero();
        int activeCount = 0;
        for (Account acc : scopedAccounts) {
            totalBalance = totalBalance.add(acc.getBalance());
            totalAvailable = totalAvailable.add(acc.getAvailableBalance());
            if (acc.getStatus() == AccountStatus.ACTIVE) {
                activeCount++;
            }
        }
        String currency = scopedAccounts.isEmpty() ? DEFAULT_CURRENCY : scopedAccounts.get(0).getCurrency();

        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(periodDays - 1L);
        LocalDateTime periodStart = startDate.atStartOfDay();

        Map<LocalDate, BigDecimal> dailyIncome = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> dailyExpense = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> dailyNetDelta = new LinkedHashMap<>();
        for (int i = 0; i < periodDays; i++) {
            LocalDate day = startDate.plusDays(i);
            dailyIncome.put(day, zero());
            dailyExpense.put(day, zero());
            dailyNetDelta.put(day, zero());
        }

        // 1. Отбор завершённых транзакций за период через Stream API
        List<Transaction> periodTransactions = transactionRepository.findAll().stream()
                .filter(tx -> "COMPLETED".equalsIgnoreCase(tx.getStatus()))
                .filter(tx -> !tx.getTimestamp().isBefore(periodStart))
                .filter(tx -> !singleAccountScope
                        || accountId.equals(tx.getFromAccountId())
                        || accountId.equals(tx.getToAccountId()))
                .toList();

        // 2. Преобразование расходных операций в записи для группировки по категориям
        List<ExpenseEntry> expenseEntries = periodTransactions.stream()
                .map(tx -> toExpenseEntry(tx, singleAccountScope, accountId))
                .filter(Objects::nonNull)
                .toList();

        // 3. Группировка сумм и количества операций по категориям через Collectors.groupingBy
        Map<Category, BigDecimal> expenseByCategory = expenseEntries.stream()
                .collect(Collectors.groupingBy(
                        ExpenseEntry::category,
                        () -> new EnumMap<>(Category.class),
                        Collectors.reducing(zero(), ExpenseEntry::amount, BigDecimal::add)
                ));

        Map<Category, Long> countByCategory = expenseEntries.stream()
                .collect(Collectors.groupingBy(
                        ExpenseEntry::category,
                        () -> new EnumMap<>(Category.class),
                        Collectors.counting()
                ));

        BigDecimal totalIncome = zero();
        BigDecimal totalExpenses = zero();
        BigDecimal totalFees = zero();

        for (Transaction tx : periodTransactions) {
            LocalDate txDay = tx.getTimestamp().toLocalDate();
            BigDecimal amount = tx.getAmount();
            BigDecimal fee = tx.getFee();
            BigDecimal txIncome = zero();
            BigDecimal txExpense = zero();

            if (!singleAccountScope) {
                switch (tx.getType()) {
                    case DEPOSIT -> txIncome = amount;
                    case WITHDRAWAL -> {
                        txExpense = amount.add(fee);
                        totalFees = totalFees.add(fee);
                    }
                    case TRANSFER -> {
                        if (fee.compareTo(BigDecimal.ZERO) > 0) {
                            txExpense = fee;
                            totalFees = totalFees.add(fee);
                        }
                    }
                    case EXTERNAL_TRANSFER -> {
                        txExpense = amount.add(fee);
                        totalFees = totalFees.add(fee);
                    }
                }
            } else {
                switch (tx.getType()) {
                    case DEPOSIT -> txIncome = amount;
                    case WITHDRAWAL -> {
                        txExpense = amount.add(fee);
                        totalFees = totalFees.add(fee);
                    }
                    case TRANSFER -> {
                        if (accountId.equals(tx.getFromAccountId())) {
                            txExpense = txExpense.add(amount.add(fee));
                            totalFees = totalFees.add(fee);
                        }
                        if (accountId.equals(tx.getToAccountId())) {
                            txIncome = txIncome.add(amount);
                        }
                    }
                    case EXTERNAL_TRANSFER -> {
                        if (accountId.equals(tx.getFromAccountId())) {
                            txExpense = amount.add(fee);
                            totalFees = totalFees.add(fee);
                        }
                    }
                }
            }

            totalIncome = totalIncome.add(txIncome);
            totalExpenses = totalExpenses.add(txExpense);

            if (dailyIncome.containsKey(txDay)) {
                dailyIncome.put(txDay, dailyIncome.get(txDay).add(txIncome));
                dailyExpense.put(txDay, dailyExpense.get(txDay).add(txExpense));
                dailyNetDelta.put(txDay, dailyNetDelta.get(txDay).add(txIncome.subtract(txExpense)));
            }
        }

        BigDecimal netCashFlow = totalIncome.subtract(totalExpenses).setScale(2, RoundingMode.HALF_UP);
        BigDecimal savingsRate = calculateSavingsRate(totalIncome, netCashFlow);

        List<CategoryBreakdown> breakdown = buildCategoryBreakdown(expenseByCategory, countByCategory);
        List<BalancePoint> balanceHistory = buildBalanceHistory(
                startDate, periodDays, totalBalance, dailyIncome, dailyExpense, dailyNetDelta);

        return new AnalyticsSummary(
                scale2(totalBalance),
                scale2(totalAvailable),
                scale2(totalIncome),
                scale2(totalExpenses),
                scale2(totalFees),
                netCashFlow,
                savingsRate,
                periodDays,
                activeCount,
                scopedAccounts.size(),
                periodTransactions.size(),
                currency,
                breakdown,
                balanceHistory
        );
    }

    /**
     * Формирует структурированный CSV-отчёт аналитики (UTF-8 BOM) из трёх секций:
     * сводные показатели, разбивка по категориям и динамика по дням.
     */
    public String exportAnalyticsCsv(int requestedDays, String accountId) {
        AnalyticsSummary summary = getAnalytics(requestedDays, accountId);

        String scopeLabel = "Все счета";
        if (accountId != null && !accountId.isBlank()) {
            scopeLabel = accountRepository.findById(accountId)
                    .map(acc -> acc.getType().getDisplayName() + " (" + acc.getIban() + ")")
                    .orElse(accountId);
        }

        StringBuilder csv = new StringBuilder("\uFEFF");

        // Секция 1: Сводные показатели за период
        csv.append("Сводные показатели за период\r\n");
        csv.append("Показатель,Значение\r\n");
        appendSummaryRow(csv, "Период (дней)", String.valueOf(summary.getPeriodDays()));
        appendSummaryRow(csv, "Счёт", scopeLabel);
        appendSummaryRow(csv, "Валюта", summary.getCurrency());
        appendSummaryRow(csv, "Текущий баланс", summary.getTotalBalance().toPlainString());
        appendSummaryRow(csv, "Доступно с учётом лимитов", summary.getTotalAvailableFunds().toPlainString());
        appendSummaryRow(csv, "Доходы за период", summary.getTotalIncome().toPlainString());
        appendSummaryRow(csv, "Расходы за период", summary.getTotalExpenses().toPlainString());
        appendSummaryRow(csv, "Удержано комиссий", summary.getTotalFees().toPlainString());
        appendSummaryRow(csv, "Чистый денежный поток", summary.getNetCashFlow().toPlainString());
        appendSummaryRow(csv, "Норма сбережений (%)", summary.getSavingsRate().toPlainString());
        appendSummaryRow(csv, "Операций за период", String.valueOf(summary.getTransactionsCount()));
        csv.append("\r\n");

        // Секция 2: Разбивка расходов по категориям
        csv.append("Разбивка расходов по категориям\r\n");
        csv.append("Категория,Сумма,Доля (%),Количество операций\r\n");
        if (summary.getCategoryBreakdown().isEmpty()) {
            csv.append("Нет расходов,0.00,0.0,0\r\n");
        } else {
            for (CategoryBreakdown item : summary.getCategoryBreakdown()) {
                csv.append(CsvUtil.escape(item.getLabel())).append(',')
                        .append(CsvUtil.escape(item.getAmount().toPlainString())).append(',')
                        .append(CsvUtil.escape(item.getPercentage().toPlainString())).append(',')
                        .append(CsvUtil.escape(String.valueOf(item.getTransactionCount())))
                        .append("\r\n");
            }
        }
        csv.append("\r\n");

        // Секция 3: Динамика по дням
        csv.append("Динамика по дням\r\n");
        csv.append("Дата,Доходы,Расходы,Баланс на конец дня\r\n");
        for (BalancePoint pt : summary.getBalanceHistory()) {
            csv.append(CsvUtil.escape(CSV_DATE_FMT.format(pt.getDate()))).append(',')
                    .append(CsvUtil.escape(pt.getIncome().toPlainString())).append(',')
                    .append(CsvUtil.escape(pt.getExpense().toPlainString())).append(',')
                    .append(CsvUtil.escape(pt.getBalance().toPlainString()))
                    .append("\r\n");
        }

        return csv.toString();
    }

    private static ExpenseEntry toExpenseEntry(Transaction tx, boolean singleAccountScope, String accountId) {
        BigDecimal amount = tx.getAmount();
        BigDecimal fee = tx.getFee();
        Category category = tx.getCategory() != null ? tx.getCategory() : Category.OTHER;

        if (!singleAccountScope) {
            return switch (tx.getType()) {
                case DEPOSIT -> null;
                case WITHDRAWAL -> new ExpenseEntry(category, amount.add(fee));
                case TRANSFER -> fee.compareTo(BigDecimal.ZERO) > 0
                        ? new ExpenseEntry(Category.TRANSFER, fee)
                        : null;
                case EXTERNAL_TRANSFER -> new ExpenseEntry(Category.TRANSFER, amount.add(fee));
            };
        }

        return switch (tx.getType()) {
            case DEPOSIT -> null;
            case WITHDRAWAL -> new ExpenseEntry(category, amount.add(fee));
            case TRANSFER, EXTERNAL_TRANSFER -> accountId.equals(tx.getFromAccountId())
                    ? new ExpenseEntry(Category.TRANSFER, amount.add(fee))
                    : null;
        };
    }

    private static void appendSummaryRow(StringBuilder csv, String name, String value) {
        csv.append(CsvUtil.escape(name)).append(',')
                .append(CsvUtil.escape(value))
                .append("\r\n");
    }

    private static BigDecimal calculateSavingsRate(BigDecimal totalIncome, BigDecimal netCashFlow) {
        if (totalIncome.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return netCashFlow.multiply(HUNDRED)
                .divide(totalIncome, 1, RoundingMode.HALF_UP);
    }

    private static List<CategoryBreakdown> buildCategoryBreakdown(Map<Category, BigDecimal> expenseByCategory,
                                                                  Map<Category, Long> countByCategory) {
        BigDecimal categoryTotal = expenseByCategory.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return expenseByCategory.entrySet().stream()
                .map(entry -> {
                    BigDecimal amount = scale2(entry.getValue());
                    BigDecimal percentage = categoryTotal.compareTo(BigDecimal.ZERO) > 0
                            ? amount.multiply(HUNDRED).divide(categoryTotal, 1, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
                    int txCount = countByCategory.getOrDefault(entry.getKey(), 0L).intValue();
                    return new CategoryBreakdown(
                            entry.getKey(),
                            entry.getKey().getDisplayName(),
                            amount,
                            percentage,
                            txCount
                    );
                })
                .sorted(Comparator.comparing(CategoryBreakdown::getAmount).reversed())
                .toList();
    }

    /**
     * Восстанавливает баланс на конец каждого дня периода от текущего баланса назад,
     * чтобы последняя точка точно совпадала с текущим остатком счетов.
     */
    private static List<BalancePoint> buildBalanceHistory(LocalDate startDate,
                                                          int periodDays,
                                                          BigDecimal currentTotalBalance,
                                                          Map<LocalDate, BigDecimal> dailyIncome,
                                                          Map<LocalDate, BigDecimal> dailyExpense,
                                                          Map<LocalDate, BigDecimal> dailyNetDelta) {
        BalancePoint[] points = new BalancePoint[periodDays];
        BigDecimal runningEndOfDayBalance = scale2(currentTotalBalance);

        for (int i = periodDays - 1; i >= 0; i--) {
            LocalDate day = startDate.plusDays(i);
            BigDecimal inc = scale2(dailyIncome.get(day));
            BigDecimal exp = scale2(dailyExpense.get(day));
            points[i] = new BalancePoint(
                    day,
                    LABEL_DATE_FMT.format(day),
                    runningEndOfDayBalance,
                    inc,
                    exp
            );
            runningEndOfDayBalance = scale2(runningEndOfDayBalance.subtract(dailyNetDelta.get(day)));
        }

        return List.of(points);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
