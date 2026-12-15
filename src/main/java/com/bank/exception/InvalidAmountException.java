package com.bank.exception;

/**
 * Исключение при передаче некорректной суммы или параметров операции (HTTP 400).
 */
public class InvalidAmountException extends BankException {

    public InvalidAmountException(String message) {
        super(400, "INVALID_AMOUNT", message);
    }
}
