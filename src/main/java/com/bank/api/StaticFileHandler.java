package com.bank.api;

import com.bank.api.dto.ErrorResponse;
import com.bank.util.JsonUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Обработчик статических ресурсов фронтенда из classpath:/static/.
 * Также возвращает JSON 404 для неизвестных путей /api/...
 */
public class StaticFileHandler implements HttpHandler {

    private static final String STATIC_ROOT = "/static";
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            ".html", "text/html; charset=UTF-8",
            ".css", "text/css; charset=UTF-8",
            ".js", "application/javascript; charset=UTF-8",
            ".svg", "image/svg+xml",
            ".png", "image/png",
            ".json", "application/json; charset=UTF-8"
    );

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String requestPath = exchange.getRequestURI().getPath();
            if (requestPath.startsWith("/api/")) {
                ErrorResponse err = new ErrorResponse(404, "ENDPOINT_NOT_FOUND",
                        "Маршрут API не найден: " + requestPath);
                byte[] bytes = JsonUtil.gson().toJson(err).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                exchange.sendResponseHeaders(404, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
                return;
            }

            if (requestPath.contains("..")) {
                sendText(exchange, 403, "Forbidden");
                return;
            }

            String normalized = "/".equals(requestPath) ? "/index.html" : requestPath;
            String resourcePath = STATIC_ROOT + normalized;

            try (InputStream is = StaticFileHandler.class.getResourceAsStream(resourcePath)) {
                if (is == null) {
                    sendText(exchange, 404, "404 Not Found");
                    return;
                }
                byte[] bytes = is.readAllBytes();
                exchange.getResponseHeaders().set("Content-Type", resolveContentType(normalized));
                exchange.getResponseHeaders().set("Cache-Control", "no-cache");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        } finally {
            exchange.close();
        }
    }

    private static String resolveContentType(String path) {
        int dotIdx = path.lastIndexOf('.');
        if (dotIdx >= 0) {
            String ext = path.substring(dotIdx).toLowerCase();
            if (CONTENT_TYPES.containsKey(ext)) {
                return CONTENT_TYPES.get(ext);
            }
        }
        return "application/octet-stream";
    }

    private static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
