package com.bank.repository;

import com.bank.model.Account;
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
 * Файловая реализация AccountRepository на базе data/accounts.json.
 * Использует кэш в памяти с ReentrantReadWriteLock и синхронную запись на диск.
 */
public class FileAccountRepository implements AccountRepository {

    private static final Type ACCOUNT_LIST_TYPE = new TypeToken<List<Account>>() {}.getType();

    private final Path filePath;
    private final Map<String, Account> store = new LinkedHashMap<>();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    public FileAccountRepository(Path filePath) {
        this.filePath = filePath;
        loadFromFile();
    }

    private void loadFromFile() {
        lock.writeLock().lock();
        try {
            List<Account> loaded = JsonFileStorage.readList(filePath, ACCOUNT_LIST_TYPE);
            store.clear();
            for (Account account : loaded) {
                store.put(account.getId(), account);
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void persistToFile() {
        JsonFileStorage.writeList(filePath, new ArrayList<>(store.values()), ACCOUNT_LIST_TYPE);
    }

    @Override
    public List<Account> findAll() {
        lock.readLock().lock();
        try {
            return new ArrayList<>(store.values());
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public Optional<Account> findById(String id) {
        lock.readLock().lock();
        try {
            return Optional.ofNullable(store.get(id));
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public Optional<Account> findByIban(String iban) {
        lock.readLock().lock();
        try {
            if (iban == null) {
                return Optional.empty();
            }
            return store.values().stream()
                    .filter(account -> iban.equalsIgnoreCase(account.getIban()))
                    .findFirst();
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public Account save(Account account) {
        lock.writeLock().lock();
        try {
            store.put(account.getId(), account);
            persistToFile();
            return account;
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public void saveAll(List<Account> accounts) {
        lock.writeLock().lock();
        try {
            for (Account account : accounts) {
                store.put(account.getId(), account);
            }
            persistToFile();
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public boolean deleteById(String id) {
        lock.writeLock().lock();
        try {
            Account removed = store.remove(id);
            if (removed != null) {
                persistToFile();
                return true;
            }
            return false;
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
