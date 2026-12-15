package com.bank.api;

import com.bank.api.dto.AccountResponse;
import com.bank.api.dto.TransactionResponse;
import com.bank.model.Account;
import com.bank.model.TransferPreview;
import com.bank.service.TransactionService;
import com.bank.service.TransferService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Map;

/**
 * REST-контроллер переводов (внутренних и внешних по номеру телефона):
 * /api/transfers, /api/transfers/preview, /api/transfers/external, /api/transfers/external/preview.
 */
public class TransferHandler extends BaseApiHandler {

    private static final String BASE_PATH = "/api/transfers";

    private final TransferService transferService;
    private final TransactionService transactionService;

    public TransferHandler(TransferService transferService, TransactionService transactionService) {
        this.transferService = transferService;
        this.transactionService = transactionService;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String subPath = extractSubPath(exchange, BASE_PATH);

        if ("preview".equals(subPath)) {
            TransferRequest params = readPreviewParams(exchange, method);
            TransferPreview preview = transferService.previewTransfer(
                    params.fromAccountId, params.toAccountId, params.amount);
            sendJson(exchange, 200, preview);
            return;
        }

        if ("external/preview".equals(subPath)) {
            TransferRequest params = readPreviewParams(exchange, method);
            TransferPreview preview = transferService.previewExternalTransfer(
                    params.fromAccountId, params.recipientPhone, params.amount);
            sendJson(exchange, 200, preview);
            return;
        }

        if ("external".equals(subPath)) {
            if (!"POST".equals(method)) {
                throw methodNotAllowed(method, exchange.getRequestURI().getPath());
            }
            TransferRequest req = readJson(exchange, TransferRequest.class);
            TransferService.ExternalTransferResult result = transferService.transferExternal(
                    req.fromAccountId,
                    req.recipientPhone,
                    req.recipientName,
                    req.amount,
                    req.description
            );
            Map<String, Account> accountMap = transactionService.buildAccountMap();
            sendJson(exchange, 201, Map.of(
                    "transaction", TransactionResponse.from(result.transaction(), accountMap),
                    "fromAccount", AccountResponse.from(result.fromAccount())
            ));
            return;
        }

        if (subPath.isEmpty()) {
            if (!"POST".equals(method)) {
                throw methodNotAllowed(method, BASE_PATH);
            }
            TransferRequest req = readJson(exchange, TransferRequest.class);
            TransferService.TransferResult result = transferService.transfer(
                    req.fromAccountId,
                    req.toAccountId,
                    req.amount,
                    req.description
            );
            Map<String, Account> accountMap = transactionService.buildAccountMap();
            sendJson(exchange, 201, Map.of(
                    "transaction", TransactionResponse.from(result.transaction(), accountMap),
                    "fromAccount", AccountResponse.from(result.fromAccount()),
                    "toAccount", AccountResponse.from(result.toAccount())
            ));
            return;
        }

        throw endpointNotFound(exchange.getRequestURI().getPath());
    }

    private TransferRequest readPreviewParams(HttpExchange exchange, String method) throws IOException {
        if ("POST".equals(method)) {
            return readJson(exchange, TransferRequest.class);
        }
        if ("GET".equals(method)) {
            Map<String, String> query = parseQueryParams(exchange);
            TransferRequest req = new TransferRequest();
            req.fromAccountId = query.get("fromAccountId");
            req.toAccountId = query.get("toAccountId");
            req.recipientPhone = query.get("recipientPhone");
            String rawAmount = query.get("amount");
            req.amount = (rawAmount == null || rawAmount.isBlank()) ? null : new BigDecimal(rawAmount);
            return req;
        }
        throw methodNotAllowed(method, exchange.getRequestURI().getPath());
    }

    private static final class TransferRequest {
        String fromAccountId;
        String toAccountId;
        String recipientPhone;
        String recipientName;
        BigDecimal amount;
        String description;
    }
}
