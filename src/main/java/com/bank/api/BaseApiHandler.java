package com.bank.api;

import com.bank.api.dto.ErrorResponse;
import com.bank.exception.BankException;
import com.bank.util.JsonUtil;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Базовый обработчик REST-эндпоинтов.
 * Инкапсулирует разбор JSON/query-параметров, отправку UTF-8 ответов и единую обработку ошибок.
 */
public abstract class BaseApiHandler implements HttpHandler {

    @Override
    public final void handle(HttpExchange exchange) throws IOException {
        addCommonHeaders(exchange.getResponseHeaders());
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        try {
            handleRequest(exchange);
        } catch (Throwable ex) {
            ErrorResponse error = ApiExceptionHandler.toErrorResponse(ex);
            sendJson(exchange, error.getStatus(), error);
        } finally {
            exchange.close();
        }
    }

    protected abstract void handleRequest(HttpExchange exchange) throws IOException;

    protected <T> T readJson(HttpExchange exchange, Class<T> clazz) throws IOException {
        byte[] raw = exchange.getRequestBody().readAllBytes();
        String body = new String(raw, StandardCharsets.UTF_8);
        if (body.isBlank()) {
            throw new BankException(400, "EMPTY_BODY", "Тело запроса не должно быть пустым");
        }
        T parsed = JsonUtil.gson().fromJson(body, clazz);
        if (parsed == null) {
            throw new BankException(400, "INVALID_JSON", "Пустой JSON в запросе");
        }
        return parsed;
    }

    protected void sendJson(HttpExchange exchange, int status, Object payload) throws IOException {
        String json = JsonUtil.gson().toJson(payload);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    protected void sendCsv(HttpExchange exchange, String filename, String csvContent) throws IOException {
        byte[] bytes = csvContent.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/csv; charset=UTF-8");
        headers.set("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    protected Map<String, String> parseQueryParams(HttpExchange exchange) {
        Map<String, String> params = new HashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isBlank()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                params.put(key, val);
            } else if (!pair.isBlank()) {
                String key = URLDecoder.decode(pair, StandardCharsets.UTF_8);
                params.put(key, "");
            }
        }
        return params;
    }

    protected static <E extends Enum<E>> E parseEnum(Class<E> enumClass, String rawValue, String fieldName) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(enumClass, rawValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BankException(400, "INVALID_ENUM",
                    "Некорректное значение параметра " + fieldName + ": " + rawValue);
        }
    }

    protected static String extractSubPath(HttpExchange exchange, String basePrefix) {
        String path = exchange.getRequestURI().getPath();
        if (path.length() <= basePrefix.length()) {
            return "";
        }
        String sub = path.substring(basePrefix.length());
        while (sub.startsWith("/")) {
            sub = sub.substring(1);
        }
        while (sub.endsWith("/")) {
            sub = sub.substring(0, sub.length() - 1);
        }
        return sub;
    }

    protected static BankException methodNotAllowed(String method, String path) {
        return new BankException(405, "METHOD_NOT_ALLOWED",
                "Метод " + method + " не поддерживается для " + path);
    }

    protected static BankException endpointNotFound(String path) {
        return new BankException(404, "ENDPOINT_NOT_FOUND", "Маршрут не найден: " + path);
    }

    private static void addCommonHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, PATCH, DELETE, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");
        headers.set("Cache-Control", "no-store");
    }
}
