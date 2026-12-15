package com.bank.api;

import com.bank.service.AccountService;
import com.bank.service.AnalyticsService;
import com.bank.service.TransactionService;
import com.bank.service.TransferService;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Конфигурация и жизненный цикл встроенного HTTP-сервера com.sun.net.httpserver.HttpServer.
 */
public class BankHttpServer {

    private final int port;
    private final HttpServer server;
    private final ExecutorService executor;

    public BankHttpServer(int port,
                          AccountService accountService,
                          TransferService transferService,
                          TransactionService transactionService,
                          AnalyticsService analyticsService) throws IOException {
        this.port = port;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.executor = Executors.newFixedThreadPool(8);

        server.createContext("/api/accounts", new AccountHandler(accountService, transactionService));
        server.createContext("/api/transfers", new TransferHandler(transferService, transactionService));
        server.createContext("/api/transactions", new TransactionHandler(transactionService));
        server.createContext("/api/analytics", new AnalyticsHandler(analyticsService));
        server.createContext("/", new StaticFileHandler());

        server.setExecutor(executor);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(1);
        executor.shutdownNow();
    }

    public int getPort() {
        return port;
    }
}
