package com.bank.repository;

import com.bank.model.Transaction;

import java.util.List;
import java.util.Optional;

/**
 * Контракт хранилища финансовых транзакций.
 */
public interface TransactionRepository {

    List<Transaction> findAll();

    Optional<Transaction> findById(String id);

    Transaction save(Transaction transaction);

    void saveAll(List<Transaction> transactions);

    boolean isEmpty();
}
