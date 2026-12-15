package com.bank.api;

import com.bank.api.dto.AccountResponse;
import com.bank.api.dto.TransactionResponse;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Category;
import com.bank.service.AccountService;
import com.bank.service.TransactionService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * REST-контроллер управления счетами: /api/accounts и вложенные действия.
 */
public class AccountHandler extends BaseApiHandler {

    private static final String BASE_PATH = "/api/accounts";

    private final AccountService accountService;
    private final TransactionService transactionService;

    public AccountHandler(AccountService accountService, TransactionService transactionService) {
        this.accountService = accountService;
        this.transactionService = transactionService;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String subPath = extractSubPath(exchange, BASE_PATH);

        if (subPath.isEmpty()) {
            switch (method) {
                case "GET" -> {
                    List<AccountResponse> result = accountService.getAllAccounts().stream()
                            .map(AccountResponse::from)
                            .toList();
                    sendJson(exchange, 200, result);
                }
                case "POST" -> {
                    CreateAccountRequest req = readJson(exchange, CreateAccountRequest.class);
                    AccountType type = parseEnum(AccountType.class, req.type, "type");
                    Account created = accountService.createAccount(
                            req.ownerName,
                            type,
                            req.currency,
                            req.initialDeposit,
                            req.interestRate,
                            req.withdrawalLimit,
                            req.creditLimit
                    );
                    sendJson(exchange, 201, AccountResponse.from(created));
                }
                default -> throw methodNotAllowed(method, BASE_PATH);
            }
            return;
        }

        String[] parts = subPath.split("/");
        String accountId = parts[0];

        if (parts.length == 1) {
            switch (method) {
                case "GET" -> sendJson(exchange, 200, AccountResponse.from(accountService.getAccountById(accountId)));
                case "DELETE" -> {
                    accountService.closeAccount(accountId);
                    sendJson(exchange, 200, Map.of("deleted", true, "id", accountId));
                }
                default -> throw methodNotAllowed(method, exchange.getRequestURI().getPath());
            }
            return;
        }

        if (parts.length == 2) {
            String action = parts[1];
            switch (action) {
                case "deposit" -> {
                    ensureMethod(method, "POST", exchange);
                    CashOperationRequest req = readJson(exchange, CashOperationRequest.class);
                    Category category = parseEnum(Category.class, req.category, "category");
                    AccountService.AccountOperationResult result =
                            accountService.deposit(accountId, req.amount, category, req.description);
                    sendOperationResponse(exchange, result);
                }
                case "withdraw" -> {
                    ensureMethod(method, "POST", exchange);
                    CashOperationRequest req = readJson(exchange, CashOperationRequest.class);
                    Category category = parseEnum(Category.class, req.category, "category");
                    AccountService.AccountOperationResult result =
                            accountService.withdraw(accountId, req.amount, category, req.description);
                    sendOperationResponse(exchange, result);
                }
                case "freeze" -> {
                    ensureMethod(method, "POST", exchange);
                    Account updated = accountService.setAccountStatus(accountId, AccountStatus.FROZEN);
                    sendJson(exchange, 200, AccountResponse.from(updated));
                }
                case "unfreeze" -> {
                    ensureMethod(method, "POST", exchange);
                    Account updated = accountService.setAccountStatus(accountId, AccountStatus.ACTIVE);
                    sendJson(exchange, 200, AccountResponse.from(updated));
                }
                case "status" -> {
                    if (!"PATCH".equals(method) && !"POST".equals(method)) {
                        throw methodNotAllowed(method, exchange.getRequestURI().getPath());
                    }
                    StatusUpdateRequest req = readJson(exchange, StatusUpdateRequest.class);
                    AccountStatus status = parseEnum(AccountStatus.class, req.status, "status");
                    Account updated = accountService.setAccountStatus(accountId, status);
                    sendJson(exchange, 200, AccountResponse.from(updated));
                }
                default -> throw endpointNotFound(exchange.getRequestURI().getPath());
            }
            return;
        }

        throw endpointNotFound(exchange.getRequestURI().getPath());
    }

    private void sendOperationResponse(HttpExchange exchange,
                                       AccountService.AccountOperationResult result) throws IOException {
        Map<String, Account> accountMap = transactionService.buildAccountMap();
        sendJson(exchange, 200, Map.of(
                "account", AccountResponse.from(result.account()),
                "transaction", TransactionResponse.from(result.transaction(), accountMap)
        ));
    }

    private static void ensureMethod(String actual, String expected, HttpExchange exchange) {
        if (!expected.equals(actual)) {
            throw methodNotAllowed(actual, exchange.getRequestURI().getPath());
        }
    }

    private static final class CreateAccountRequest {
        String ownerName;
        String type;
        String currency;
        BigDecimal initialDeposit;
        BigDecimal interestRate;
        BigDecimal withdrawalLimit;
        BigDecimal creditLimit;
    }

    private static final class CashOperationRequest {
        BigDecimal amount;
        String category;
        String description;
    }

    private static final class StatusUpdateRequest {
        String status;
    }
}
