package com.bank.api;

import com.bank.model.AnalyticsSummary;
import com.bank.service.AnalyticsService;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.Map;

/**
 * REST-контроллер финансовой аналитики (/api/analytics и /api/analytics/export).
 */
public class AnalyticsHandler extends BaseApiHandler {

    private static final String BASE_PATH = "/api/analytics";

    private final AnalyticsService analyticsService;

    public AnalyticsHandler(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        if (!"GET".equals(method)) {
            throw methodNotAllowed(method, exchange.getRequestURI().getPath());
        }

        String subPath = extractSubPath(exchange, BASE_PATH);
        Map<String, String> query = parseQueryParams(exchange);

        int days = 30;
        String rawDays = query.get("days");
        if (rawDays != null && !rawDays.isBlank()) {
            days = Integer.parseInt(rawDays);
        }
        String accountId = query.get("accountId");

        if ("export".equals(subPath)) {
            String csv = analyticsService.exportAnalyticsCsv(days, accountId);
            sendCsv(exchange, "analytics-report.csv", csv);
            return;
        }

        if (subPath.isEmpty()) {
            AnalyticsSummary summary = analyticsService.getAnalytics(days, accountId);
            sendJson(exchange, 200, summary);
            return;
        }

        throw endpointNotFound(exchange.getRequestURI().getPath());
    }
}
