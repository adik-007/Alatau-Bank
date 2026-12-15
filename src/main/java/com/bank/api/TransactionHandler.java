package com.bank.api;

import com.bank.api.dto.TransactionResponse;
import com.bank.model.Account;
import com.bank.model.Category;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.service.TransactionService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * REST-контроллер истории транзакций и экспорта CSV-выписки (/api/transactions).
 */
public class TransactionHandler extends BaseApiHandler {

    private static final String BASE_PATH = "/api/transactions";

    private final TransactionService transactionService;

    public TransactionHandler(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        if (!"GET".equals(method)) {
            throw methodNotAllowed(method, exchange.getRequestURI().getPath());
        }

        String subPath = extractSubPath(exchange, BASE_PATH);
        Map<String, String> query = parseQueryParams(exchange);

        String accountId = query.get("accountId");
        TransactionType type = parseEnum(TransactionType.class, query.get("type"), "type");
        Category category = parseEnum(Category.class, query.get("category"), "category");
        String search = query.get("search");

        if ("export".equals(subPath)) {
            String csv = transactionService.exportToCsv(accountId, type, category, search);
            sendCsv(exchange, "bank-statement.csv", csv);
            return;
        }

        if (subPath.isEmpty()) {
            Integer limit = null;
            String rawLimit = query.get("limit");
            if (rawLimit != null && !rawLimit.isBlank()) {
                limit = Integer.parseInt(rawLimit);
            }

            List<Transaction> list = transactionService.getTransactions(accountId, type, category, search, limit);
            int totalCount = transactionService.countFilteredTransactions(accountId, type, category, search);
            Map<String, Account> accountMap = transactionService.buildAccountMap();

            List<TransactionResponse> items = list.stream()
                    .map(tx -> TransactionResponse.from(tx, accountMap))
                    .toList();

            sendJson(exchange, 200, Map.of(
                    "transactions", items,
                    "totalCount", totalCount
            ));
            return;
        }

        throw endpointNotFound(exchange.getRequestURI().getPath());
    }
}
