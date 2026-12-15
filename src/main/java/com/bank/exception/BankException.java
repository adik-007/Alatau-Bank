package com.bank.exception;

/**
 * Базовое пользовательское исключение банковской системы.
 * Хранит HTTP-код ответа и машиночитаемый код ошибки для REST API.
 */
public class BankException extends RuntimeException {

    private final int httpStatus;
    private final String errorCode;

    public BankException(String message) {
        this(400, "BANK_ERROR", message);
    }

    public BankException(int httpStatus, String errorCode, String message) {
        super(message);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
