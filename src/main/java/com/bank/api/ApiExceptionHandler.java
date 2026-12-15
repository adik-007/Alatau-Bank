package com.bank.api;

import com.bank.api.dto.ErrorResponse;
import com.bank.exception.BankException;
import com.google.gson.JsonParseException;

/**
 * Единый преобразователь исключений в структурированный HTTP-ответ с понятным статусом.
 */
public final class ApiExceptionHandler {

    private ApiExceptionHandler() {
    }

    public static ErrorResponse toErrorResponse(Throwable throwable) {
        if (throwable instanceof BankException bankEx) {
            return new ErrorResponse(bankEx.getHttpStatus(), bankEx.getErrorCode(), bankEx.getMessage());
        }
        if (throwable instanceof JsonParseException) {
            return new ErrorResponse(400, "INVALID_JSON", "Некорректный формат JSON в теле запроса");
        }
        if (throwable instanceof NumberFormatException || throwable instanceof IllegalArgumentException) {
            String msg = throwable.getMessage() != null && !throwable.getMessage().isBlank()
                    ? throwable.getMessage()
                    : "Некорректный формат параметров запроса";
            return new ErrorResponse(400, "BAD_REQUEST", msg);
        }

        throwable.printStackTrace(System.err);
        return new ErrorResponse(500, "INTERNAL_ERROR", "Внутренняя ошибка сервера");
    }
}
