package com.bank.exception;

/**
 * Исключение при попытке провести операцию по замороженному счёту (HTTP 409).
 */
public class AccountFrozenException extends BankException {

    public AccountFrozenException(String accountId) {
        super(409, "ACCOUNT_FROZEN", "Операция отклонена: счёт " + accountId + " заморожен");
    }
}
