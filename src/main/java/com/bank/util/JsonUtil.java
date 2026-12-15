package com.bank.util;

import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.CheckingAccount;
import com.bank.model.CreditAccount;
import com.bank.model.SavingsAccount;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Централизованная конфигурация Gson с явными адаптерами для java.time
 * и полиморфной иерархии Account (совместимо с Java 17–26 без рефлексии JDK).
 */
public final class JsonUtil {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    private static final Gson GSON = createGson();

    private JsonUtil() {
    }

    public static Gson gson() {
        return GSON;
    }

    private static Gson createGson() {
        return new GsonBuilder()
                .setPrettyPrinting()
                .serializeNulls()
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
                .registerTypeAdapter(LocalDate.class, new LocalDateAdapter())
                .registerTypeAdapter(Account.class, new AccountJsonAdapter())
                .create();
    }

    private static final class LocalDateTimeAdapter
            implements JsonSerializer<LocalDateTime>, JsonDeserializer<LocalDateTime> {
        @Override
        public JsonElement serialize(LocalDateTime src, Type typeOfSrc, JsonSerializationContext context) {
            return new JsonPrimitive(DATE_TIME_FMT.format(src));
        }

        @Override
        public LocalDateTime deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            return LocalDateTime.parse(json.getAsString(), DATE_TIME_FMT);
        }
    }

    private static final class LocalDateAdapter
            implements JsonSerializer<LocalDate>, JsonDeserializer<LocalDate> {
        @Override
        public JsonElement serialize(LocalDate src, Type typeOfSrc, JsonSerializationContext context) {
            return new JsonPrimitive(DATE_FMT.format(src));
        }

        @Override
        public LocalDate deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            return LocalDate.parse(json.getAsString(), DATE_FMT);
        }
    }

    /**
     * Ручной полиморфный адаптер для сохранения и восстановления наследников Account
     * (CheckingAccount, SavingsAccount, CreditAccount) без рекурсии и потери полей.
     */
    private static final class AccountJsonAdapter
            implements JsonSerializer<Account>, JsonDeserializer<Account> {

        @Override
        public JsonElement serialize(Account src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", src.getId());
            obj.addProperty("ownerName", src.getOwnerName());
            obj.addProperty("iban", src.getIban());
            obj.addProperty("balance", src.getBalance());
            obj.addProperty("currency", src.getCurrency());
            obj.addProperty("status", src.getStatus().name());
            obj.addProperty("type", src.getType().name());
            obj.addProperty("createdAt", DATE_TIME_FMT.format(src.getCreatedAt()));

            if (src instanceof SavingsAccount savings) {
                obj.addProperty("interestRate", savings.getInterestRate());
                obj.addProperty("withdrawalLimit", savings.getWithdrawalLimit());
            } else if (src instanceof CreditAccount credit) {
                obj.addProperty("creditLimit", credit.getCreditLimit());
            }
            return obj;
        }

        @Override
        public Account deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            JsonObject obj = json.getAsJsonObject();
            String id = obj.get("id").getAsString();
            String ownerName = obj.get("ownerName").getAsString();
            String iban = obj.get("iban").getAsString();
            BigDecimal balance = obj.get("balance").getAsBigDecimal();
            String currency = obj.get("currency").getAsString();
            AccountStatus status = AccountStatus.valueOf(obj.get("status").getAsString());
            AccountType type = AccountType.valueOf(obj.get("type").getAsString());
            LocalDateTime createdAt = LocalDateTime.parse(obj.get("createdAt").getAsString(), DATE_TIME_FMT);

            return switch (type) {
                case CHECKING -> new CheckingAccount(id, ownerName, iban, balance, currency, status, createdAt);
                case SAVINGS -> {
                    BigDecimal interestRate = obj.has("interestRate") && !obj.get("interestRate").isJsonNull()
                            ? obj.get("interestRate").getAsBigDecimal()
                            : new BigDecimal("6.50");
                    BigDecimal withdrawalLimit = obj.has("withdrawalLimit") && !obj.get("withdrawalLimit").isJsonNull()
                            ? obj.get("withdrawalLimit").getAsBigDecimal()
                            : new BigDecimal("1500.00");
                    yield new SavingsAccount(
                            id, ownerName, iban, balance, currency, status, createdAt, interestRate, withdrawalLimit
                    );
                }
                case CREDIT -> {
                    BigDecimal creditLimit = obj.has("creditLimit") && !obj.get("creditLimit").isJsonNull()
                            ? obj.get("creditLimit").getAsBigDecimal()
                            : new BigDecimal("5000.00");
                    yield new CreditAccount(id, ownerName, iban, balance, currency, status, createdAt, creditLimit);
                }
            };
        }
    }
}
