package com.bank.repository;

import com.bank.model.Transaction;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Файловая реализация TransactionRepository на базе data/transactions.json.
 */
public class FileTransactionRepository implements TransactionRepository {

    private static final Type TRANSACTION_LIST_TYPE = new TypeToken<List<Transaction>>() {}.getType();

    private final Path filePath;
    private final Map<String, Transaction> store = new LinkedHashMap<>();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    public FileTransactionRepository(Path filePath) {
        this.filePath = filePath;
        loadFromFile();
    }

    private void loadFromFile() {
        lock.writeLock().lock();
        try {
            List<Transaction> loaded = JsonFileStorage.readList(filePath, TRANSACTION_LIST_TYPE);
            store.clear();
            for (Transaction tx : loaded) {
                store.put(tx.getId(), tx);
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void persistToFile() {
        JsonFileStorage.writeList(filePath, new ArrayList<>(store.values()), TRANSACTION_LIST_TYPE);
    }

    @Override
    public List<Transaction> findAll() {
        lock.readLock().lock();
        try {
            return new ArrayList<>(store.values());
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public Optional<Transaction> findById(String id) {
        lock.readLock().lock();
        try {
            return Optional.ofNullable(store.get(id));
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public Transaction save(Transaction transaction) {
        lock.writeLock().lock();
        try {
            store.put(transaction.getId(), transaction);
            persistToFile();
            return transaction;
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public void saveAll(List<Transaction> transactions) {
        lock.writeLock().lock();
        try {
            for (Transaction tx : transactions) {
                store.put(tx.getId(), tx);
            }
            persistToFile();
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public boolean isEmpty() {
        lock.readLock().lock();
        try {
            return store.isEmpty();
        } finally {
            lock.readLock().unlock();
        }
    }
}
