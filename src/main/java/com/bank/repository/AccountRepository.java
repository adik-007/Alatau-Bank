package com.bank.repository;

import com.bank.model.Account;

import java.util.List;
import java.util.Optional;

/**
 * Контракт хранилища банковских счетов (принцип инверсии зависимостей SOLID).
 */
public interface AccountRepository {

    List<Account> findAll();

    Optional<Account> findById(String id);

    Optional<Account> findByIban(String iban);

    Account save(Account account);

    void saveAll(List<Account> accounts);

    boolean deleteById(String id);

    boolean isEmpty();
}
