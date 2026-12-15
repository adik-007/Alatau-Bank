package com.bank.exception;

/**
 * Исключение при нехватке средств или превышении кредитного лимита (HTTP 409).
 */
public class InsufficientFundsException extends BankException {

    public InsufficientFundsException(String message) {
        super(409, "INSUFFICIENT_FUNDS", message);
    }
}
