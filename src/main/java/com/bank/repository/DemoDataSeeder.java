package com.bank.repository;

import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.Category;
import com.bank.model.CheckingAccount;
import com.bank.model.CreditAccount;
import com.bank.model.SavingsAccount;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Генератор реалистичных демонстрационных данных при первом запуске системы.
 * Создаёт 3 счёта в KZT (IBAN формата KZ) и 20 транзакций за последние 30 дней,
 * включая внутренние и внешние переводы по номеру телефона.
 */
public final class DemoDataSeeder {

    private DemoDataSeeder() {
    }

    public static void seedIfEmpty(AccountRepository accountRepository,
                                   TransactionRepository transactionRepository) {
        if (!accountRepository.isEmpty() || !transactionRepository.isEmpty()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();

        CheckingAccount checking = new CheckingAccount(
                "acc-checking-01",
                "Демо Клиент",
                "KZ86125KZT5004100100",
                new BigDecimal("4820.50"),
                "KZT",
                AccountStatus.ACTIVE,
                now.minusDays(90)
        );

        SavingsAccount savings = new SavingsAccount(
                "acc-savings-01",
                "Демо Клиент",
                "KZ92601KZT7100234800",
                new BigDecimal("12450.00"),
                "KZT",
                AccountStatus.ACTIVE,
                now.minusDays(180),
                new BigDecimal("7.50"),
                new BigDecimal("1500.00")
        );

        CreditAccount credit = new CreditAccount(
                "acc-credit-01",
                "Демо Клиент",
                "KZ44965KZT3000891200",
                new BigDecimal("-640.00"),
                "KZT",
                AccountStatus.ACTIVE,
                now.minusDays(120),
                new BigDecimal("5000.00")
        );

        List<Account> demoAccounts = List.of(checking, savings, credit);
        accountRepository.saveAll(demoAccounts);

        BigDecimal checkingTransfer1 = new BigDecimal("1200.00");
        BigDecimal checkingTransfer2 = new BigDecimal("450.00");
        BigDecimal checkingTransfer3 = new BigDecimal("800.00");
        BigDecimal savingsTransfer = new BigDecimal("350.00");
        BigDecimal externalTransfer1 = new BigDecimal("320.00");
        BigDecimal externalTransfer2 = new BigDecimal("1250.00");

        List<Transaction> demoTransactions = List.of(
                tx("tx-demo-01", null, checking.getId(), "4200.00", "0.00",
                        TransactionType.DEPOSIT, Category.SALARY,
                        "Зарплата за первую половину месяца", now.minusDays(28).withHour(10).withMinute(15)),
                tx("tx-demo-02", checking.getId(), null, "1450.00", "0.00",
                        TransactionType.WITHDRAWAL, Category.HOUSING,
                        "Аренда апартаментов и коммунальные услуги", now.minusDays(27).withHour(14).withMinute(30)),
                tx("tx-demo-03", checking.getId(), null, "186.40", "0.00",
                        TransactionType.WITHDRAWAL, Category.FOOD,
                        "Супермаркет Magnum", now.minusDays(25).withHour(19).withMinute(10)),
                tx("tx-demo-04", checking.getId(), savings.getId(), checkingTransfer1.toPlainString(),
                        checking.calculateFee(checkingTransfer1).toPlainString(),
                        TransactionType.TRANSFER, Category.TRANSFER,
                        "Пополнение накопительного резерва", now.minusDays(24).withHour(11).withMinute(5)),
                tx("tx-demo-05", checking.getId(), null, "64.50", "0.00",
                        TransactionType.WITHDRAWAL, Category.TRANSPORT,
                        "Пополнение карты Оңай и такси", now.minusDays(22).withHour(8).withMinute(45)),
                tx("tx-demo-06", credit.getId(), null, "290.00", "0.00",
                        TransactionType.WITHDRAWAL, Category.ENTERTAINMENT,
                        "Билеты на концерт и подписки", now.minusDays(20).withHour(21).withMinute(0)),
                tx("tx-demo-07", checking.getId(), null, "92.80", "0.00",
                        TransactionType.WITHDRAWAL, Category.FOOD,
                        "Ужин в ресторане Sandyq", now.minusDays(18).withHour(20).withMinute(25)),
                tx("tx-demo-08", null, savings.getId(), "650.00", "0.00",
                        TransactionType.DEPOSIT, Category.OTHER,
                        "Кэшбэк и начисление процентов по вкладу", now.minusDays(16).withHour(9).withMinute(0)),
                tx("tx-demo-09", checking.getId(), credit.getId(), checkingTransfer2.toPlainString(),
                        checking.calculateFee(checkingTransfer2).toPlainString(),
                        TransactionType.TRANSFER, Category.TRANSFER,
                        "Частичное погашение кредитного лимита", now.minusDays(15).withHour(13).withMinute(40)),
                tx("tx-demo-10", null, checking.getId(), "4200.00", "0.00",
                        TransactionType.DEPOSIT, Category.SALARY,
                        "Зарплата за вторую половину месяца", now.minusDays(13).withHour(10).withMinute(20)),
                tx("tx-demo-11", checking.getId(), null, "245.30", "0.00",
                        TransactionType.WITHDRAWAL, Category.FOOD,
                        "Закупка продуктов на неделю", now.minusDays(11).withHour(18).withMinute(15)),
                tx("tx-demo-12", credit.getId(), null, "350.00", "0.00",
                        TransactionType.WITHDRAWAL, Category.OTHER,
                        "Покупка электроники и аксессуаров", now.minusDays(9).withHour(16).withMinute(50)),
                tx("tx-demo-13", checking.getId(), null, "128.00", "0.00",
                        TransactionType.WITHDRAWAL, Category.HOUSING,
                        "Интернет, мобильная связь и электроэнергия", now.minusDays(8).withHour(12).withMinute(10)),
                tx("tx-demo-14", checking.getId(), savings.getId(), checkingTransfer3.toPlainString(),
                        checking.calculateFee(checkingTransfer3).toPlainString(),
                        TransactionType.TRANSFER, Category.TRANSFER,
                        "Регулярный перевод на финансовую подушку", now.minusDays(6).withHour(15).withMinute(0)),
                tx("tx-demo-15", checking.getId(), null, "78.20", "0.00",
                        TransactionType.WITHDRAWAL, Category.TRANSPORT,
                        "Аренда автомобиля и парковка", now.minusDays(5).withHour(17).withMinute(35)),
                extTx("tx-demo-19", checking.getId(), externalTransfer1.toPlainString(),
                        checking.calculateFee(externalTransfer1).toPlainString(),
                        "Оплата репетитору по немецкому",
                        now.minusDays(4).withHour(16).withMinute(20),
                        "+7 777 451 28 90", "Данияр Нурланов"),
                tx("tx-demo-16", checking.getId(), null, "134.90", "0.00",
                        TransactionType.WITHDRAWAL, Category.ENTERTAINMENT,
                        "Кинотеатр Chaplin и кофейня", now.minusDays(3).withHour(19).withMinute(50)),
                tx("tx-demo-17", savings.getId(), checking.getId(), savingsTransfer.toPlainString(),
                        savings.calculateFee(savingsTransfer).toPlainString(),
                        TransactionType.TRANSFER, Category.TRANSFER,
                        "Перевод на повседневные расходы", now.minusDays(2).withHour(11).withMinute(25)),
                extTx("tx-demo-20", checking.getId(), externalTransfer2.toPlainString(),
                        checking.calculateFee(externalTransfer2).toPlainString(),
                        "Перевод за совместный ужин",
                        now.minusDays(1).withHour(18).withMinute(40),
                        "+7 701 889 14 32", "Аружан Сериккызы"),
                tx("tx-demo-18", checking.getId(), null, "112.60", "0.00",
                        TransactionType.WITHDRAWAL, Category.FOOD,
                        "Доставка обедов и кофейня", now.minusDays(1).withHour(13).withMinute(15))
        );

        transactionRepository.saveAll(demoTransactions);
    }

    private static Transaction tx(String id,
                                  String fromAccountId,
                                  String toAccountId,
                                  String amount,
                                  String fee,
                                  TransactionType type,
                                  Category category,
                                  String description,
                                  LocalDateTime timestamp) {
        return new Transaction(
                id,
                fromAccountId,
                toAccountId,
                new BigDecimal(amount),
                new BigDecimal(fee),
                type,
                category,
                description,
                timestamp,
                "COMPLETED"
        );
    }

    private static Transaction extTx(String id,
                                     String fromAccountId,
                                     String amount,
                                     String fee,
                                     String description,
                                     LocalDateTime timestamp,
                                     String recipientPhone,
                                     String recipientName) {
        return new Transaction(
                id,
                fromAccountId,
                null,
                new BigDecimal(amount),
                new BigDecimal(fee),
                TransactionType.EXTERNAL_TRANSFER,
                Category.TRANSFER,
                description,
                timestamp,
                "COMPLETED",
                recipientPhone,
                recipientName
        );
    }
}
