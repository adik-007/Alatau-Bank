package com.bank.service;

import com.bank.model.Account;
import com.bank.model.Category;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.repository.AccountRepository;
import com.bank.repository.TransactionRepository;
import com.bank.util.CsvUtil;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Сервис работы с историей операций: фильтрация, поиск и экспорт CSV-выписки на Java.
 */
public class TransactionService {

    private static final DateTimeFormatter CSV_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;

    public TransactionService(TransactionRepository transactionRepository,
                              AccountRepository accountRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    /**
     * Фильтрует транзакции по счёту, типу, категории и текстовому поиску,
     * возвращая результат, отсортированный от новых к старым.
     */
    public List<Transaction> getTransactions(String accountId,
                                             TransactionType type,
                                             Category category,
                                             String search,
                                             Integer limit) {
        List<Transaction> filtered = filterTransactions(accountId, type, category, search);
        if (limit != null && limit > 0 && filtered.size() > limit) {
            return filtered.subList(0, limit);
        }
        return filtered;
    }

    /**
     * Считает общее число транзакций, подходящих под фильтр (до применения limit).
     */
    public int countFilteredTransactions(String accountId,
                                         TransactionType type,
                                         Category category,
                                         String search) {
        return filterTransactions(accountId, type, category, search).size();
    }

    /**
     * Формирует CSV-выписку с UTF-8 BOM (для корректного открытия кириллицы в Excel).
     */
    public String exportToCsv(String accountId,
                              TransactionType type,
                              Category category,
                              String search) {
        Map<String, Account> accountMap = buildAccountMap();
        List<Transaction> rows = filterTransactions(accountId, type, category, search);

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("ID,Дата и время,Тип,Категория,Счёт списания,Получатель / Счёт зачисления,Сумма,Комиссия,Статус,Описание\r\n");

        for (Transaction tx : rows) {
            csv.append(CsvUtil.escape(tx.getId())).append(',')
                    .append(CsvUtil.escape(CSV_DATE_FORMATTER.format(tx.getTimestamp()))).append(',')
                    .append(CsvUtil.escape(tx.getType().getDisplayName())).append(',')
                    .append(CsvUtil.escape(tx.getCategory().getDisplayName())).append(',')
                    .append(CsvUtil.escape(formatAccountCell(tx.getFromAccountId(), accountMap))).append(',')
                    .append(CsvUtil.escape(formatRecipientCell(tx, accountMap))).append(',')
                    .append(CsvUtil.escape(tx.getAmount().toPlainString())).append(',')
                    .append(CsvUtil.escape(tx.getFee().toPlainString())).append(',')
                    .append(CsvUtil.escape(tx.getStatus())).append(',')
                    .append(CsvUtil.escape(tx.getDescription()))
                    .append("\r\n");
        }
        return csv.toString();
    }

    public Map<String, Account> buildAccountMap() {
        return accountRepository.findAll().stream()
                .collect(Collectors.toMap(Account::getId, Function.identity(), (a, b) -> a));
    }

    private List<Transaction> filterTransactions(String accountId,
                                                 TransactionType type,
                                                 Category category,
                                                 String search) {
        Map<String, Account> accountMap = buildAccountMap();
        String query = (search == null || search.isBlank())
                ? null
                : search.trim().toLowerCase(Locale.ROOT);

        return transactionRepository.findAll().stream()
                .filter(tx -> accountId == null || accountId.isBlank()
                        || accountId.equals(tx.getFromAccountId())
                        || accountId.equals(tx.getToAccountId()))
                .filter(tx -> type == null || tx.getType() == type)
                .filter(tx -> category == null || tx.getCategory() == category)
                .filter(tx -> matchesSearch(tx, query, accountMap))
                .sorted(Comparator.comparing(Transaction::getTimestamp).reversed()
                        .thenComparing(Transaction::getId, Comparator.reverseOrder()))
                .collect(Collectors.toList());
    }

    private static boolean matchesSearch(Transaction tx, String query, Map<String, Account> accountMap) {
        if (query == null) {
            return true;
        }
        if (containsIgnoreCase(tx.getDescription(), query)
                || containsIgnoreCase(tx.getId(), query)
                || containsIgnoreCase(tx.getCategory().getDisplayName(), query)
                || containsIgnoreCase(tx.getType().getDisplayName(), query)
                || containsIgnoreCase(tx.getRecipientPhone(), query)
                || containsIgnoreCase(tx.getRecipientName(), query)) {
            return true;
        }
        return accountMatchesQuery(tx.getFromAccountId(), query, accountMap)
                || accountMatchesQuery(tx.getToAccountId(), query, accountMap);
    }

    private static boolean accountMatchesQuery(String accountId, String query, Map<String, Account> accountMap) {
        if (accountId == null) {
            return false;
        }
        if (containsIgnoreCase(accountId, query)) {
            return true;
        }
        Account acc = accountMap.get(accountId);
        return acc != null && (containsIgnoreCase(acc.getIban(), query)
                || containsIgnoreCase(acc.getOwnerName(), query)
                || containsIgnoreCase(acc.getType().getDisplayName(), query));
    }

    private static boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private static String formatAccountCell(String accountId, Map<String, Account> accountMap) {
        if (accountId == null || accountId.isBlank()) {
            return "—";
        }
        Account acc = accountMap.get(accountId);
        if (acc == null) {
            return accountId;
        }
        return acc.getType().getDisplayName() + " (" + acc.getIban() + ")";
    }

    private static String formatRecipientCell(Transaction tx, Map<String, Account> accountMap) {
        if (tx.getType() == TransactionType.EXTERNAL_TRANSFER) {
            String phone = tx.getRecipientPhone() != null ? tx.getRecipientPhone() : "Внешний получатель";
            if (tx.getRecipientName() != null && !tx.getRecipientName().isBlank()) {
                return tx.getRecipientName() + " (" + phone + ")";
            }
            return phone;
        }
        return formatAccountCell(tx.getToAccountId(), accountMap);
    }
}
