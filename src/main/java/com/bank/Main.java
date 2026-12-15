package com.bank;

import com.bank.api.BankHttpServer;
import com.bank.repository.AccountRepository;
import com.bank.repository.DemoDataSeeder;
import com.bank.repository.FileAccountRepository;
import com.bank.repository.FileTransactionRepository;
import com.bank.repository.TransactionRepository;
import com.bank.service.AccountService;
import com.bank.service.AnalyticsService;
import com.bank.service.TransactionService;
import com.bank.service.TransferService;

import java.nio.file.Path;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Точка входа в учебный проект «Банковская система».
 * Инициализирует файловые репозитории, сервисы бизнес-логики и запускает HTTP-сервер на порту 8080.
 */
public class Main {

    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) throws Exception {
        int port = resolvePort();

        // Инициализация файловых репозиториев в папке data/
        Path dataDir = Path.of("data");
        AccountRepository accountRepository = new FileAccountRepository(dataDir.resolve("accounts.json"));
        TransactionRepository transactionRepository = new FileTransactionRepository(dataDir.resolve("transactions.json"));

        // При первом запуске автоматически создаём демонстрационные счета и транзакции
        DemoDataSeeder.seedIfEmpty(accountRepository, transactionRepository);

        // Общая блокировка гарантирует потокобезопасность балансов при параллельных HTTP-запросах
        ReentrantLock bankLock = new ReentrantLock();

        AccountService accountService = new AccountService(accountRepository, transactionRepository, bankLock);
        TransferService transferService = new TransferService(accountRepository, transactionRepository, bankLock);
        TransactionService transactionService = new TransactionService(transactionRepository, accountRepository);
        AnalyticsService analyticsService = new AnalyticsService(accountRepository, transactionRepository);

        BankHttpServer httpServer = new BankHttpServer(
                port,
                accountService,
                transferService,
                transactionService,
                analyticsService
        );

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Остановка сервера банковской системы...");
            httpServer.stop();
        }));

        httpServer.start();

        System.out.println("====================================================");
        System.out.println("  Alatau Bank :: Банковская система запущена");
        System.out.println("  Веб-интерфейс: http://localhost:" + port);
        System.out.println("  REST API:      http://localhost:" + port + "/api/accounts");
        System.out.println("  Хранилище:     " + dataDir.toAbsolutePath());
        System.out.println("====================================================");
    }

    private static int resolvePort() {
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            try {
                return Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {
                return DEFAULT_PORT;
            }
        }
        return DEFAULT_PORT;
    }
}
