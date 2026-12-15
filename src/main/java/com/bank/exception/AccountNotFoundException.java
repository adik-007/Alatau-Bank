package com.bank.exception;

/**
 * Исключение, выбрасываемое при обращении к несуществующему счёту (HTTP 404).
 */
public class AccountNotFoundException extends BankException {

    public AccountNotFoundException(String accountId) {
        super(404, "ACCOUNT_NOT_FOUND", "Счёт не найден: " + accountId);
    }
}
