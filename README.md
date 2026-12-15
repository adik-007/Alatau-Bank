# Alatau Bank — учебный экзаменационный проект «Банковская система»

Клиент-серверное приложение на **чистой Java (Java 17+)** со встроенным HTTP-сервером `com.sun.net.httpserver.HttpServer` и тонким веб-клиентом в светлом корпоративном стиле.

---

## Требования и ключевой архитектурный принцип

- **Требуемый стек**: **Java 17+** (JDK), **Apache Maven 3.8+**.
- **100% бизнес-логики, валидации, расчётов комиссий, фильтрации, экспорта CSV и финансовой аналитики** реализовано на стороне Java (`BigDecimal` с банковским округлением `HALF_UP`, `Stream API` с `Collectors.groupingBy` и `Comparator`).
- **Фронтенд (`HTML`, `CSS`, `Vanilla JS + Chart.js CDN`)** не содержит бизнес-формул и выступает исключительно как тонкий клиент: отправляет REST-запросы и отображает JSON-ответы сервера.
- **Зависимости**: `com.google.code.gson:gson:2.11.0` (единственная runtime-зависимость) и `org.junit.jupiter:junit-jupiter:5.10.2` (`scope=test`). Базовая валюта счетов — **KZT (₸)**.

---

## Структура проекта

```text
src/
├── main/
│   ├── java/com/bank/
│   │   ├── Main.java                       # Точка входа (запуск сервера на порту 8080)
│   │   ├── model/                          # Доменная модель, Enum-ы и DTO аналитики
│   │   │   ├── Account.java                # Абстрактный класс банковского счёта (min/max комиссии)
│   │   │   ├── CheckingAccount.java        # Текущий счёт (0.5%, мин. 5.00 ₸, макс. 50.00 ₸)
│   │   │   ├── SavingsAccount.java         # Накопительный счёт (1.5%, 10–100 ₸, лимит с комиссией)
│   │   │   ├── CreditAccount.java          # Кредитный счёт (2.5%, 15–200 ₸, овердрафт)
│   │   │   ├── Transaction.java            # Модель транзакции (включая recipientPhone/recipientName)
│   │   │   ├── AccountType.java / AccountStatus.java / TransactionType.java / Category.java
│   │   │   └── AnalyticsSummary.java / CategoryBreakdown.java / BalancePoint.java / TransferPreview.java
│   │   ├── exception/                      # Пользовательские исключения с HTTP-кодами
│   │   │   ├── BankException.java          # Базовое исключение (400 / 409)
│   │   │   ├── AccountNotFoundException.java   # 404
│   │   │   ├── InsufficientFundsException.java # 409
│   │   │   ├── AccountFrozenException.java     # 409
│   │   │   └── InvalidAmountException.java     # 400
│   │   ├── repository/                     # Слой хранения данных (JSON-файлы в data/)
│   │   │   ├── AccountRepository.java / FileAccountRepository.java
│   │   │   ├── TransactionRepository.java / FileTransactionRepository.java
│   │   │   ├── JsonFileStorage.java        # Потокобезопасная атомарная запись на диск
│   │   │   └── DemoDataSeeder.java         # Автосоздание 3 счетов (KZT) и 20 транзакций
│   │   ├── service/                        # Бизнес-логика
│   │   │   ├── AccountService.java         # Открытие, пополнение, снятие, заморозка, закрытие
│   │   │   ├── TransferService.java        # Внутренние и внешние переводы с откатом при ошибке
│   │   │   ├── TransactionService.java     # Фильтрация, поиск и экспорт CSV-выписки
│   │   │   └── AnalyticsService.java       # KPI, Stream API groupingBy, динамика и CSV-отчёт
│   │   ├── api/                            # REST-контроллеры и статика
│   │   │   ├── BankHttpServer.java         # Настройка HttpServer и пула потоков
│   │   │   ├── BaseApiHandler.java         # Разбор JSON/query, CORS, единый catch ошибок
│   │   │   ├── ApiExceptionHandler.java    # Маппинг исключений в HTTP 400/404/409/500
│   │   │   ├── AccountHandler.java         # /api/accounts
│   │   │   ├── TransferHandler.java        # /api/transfers и /api/transfers/external
│   │   │   ├── TransactionHandler.java     # /api/transactions и /api/transactions/export
│   │   │   ├── AnalyticsHandler.java       # /api/analytics и /api/analytics/export
│   │   │   ├── StaticFileHandler.java      # Отдача index.html, styles.css, app.js
│   │   │   └── dto/                        # AccountResponse, TransactionResponse, ErrorResponse
│   │   └── util/
│   │       ├── JsonUtil.java               # Gson-адаптеры LocalDateTime/LocalDate и Account
│   │       └── CsvUtil.java                # Общее RFC-4180 экранирование для CSV
│   └── resources/static/                   # Тонкий клиент
│       ├── index.html
│       ├── styles.css
│       └── app.js
└── test/
    └── java/com/bank/
        └── BankSystemTest.java             # Модульные тесты JUnit 5 (изолированы через @TempDir)
```

---

## Принципы ООП и тарифная полиморфная модель

1. **Абстракция**: `Account` определяет единый контракт счетов (`calculateFee`, `getMinFee`, `getMaxFee`, `validateDebit`, `getAvailableBalance`, `getConditionsSummary`).
2. **Полиморфизм**:
   - `CheckingAccount`: комиссия `0.5%`, ограничена диапазоном `[5.00 ₸, 50.00 ₸]`, овердрафт запрещён.
   - `SavingsAccount`: комиссия `1.5%`, диапазон `[10.00 ₸, 100.00 ₸]`, ставка `7.5%` годовых, разовый лимит списания проверяется по **полной сумме с комиссией** (`amount + fee <= withdrawalLimit`).
   - `CreditAccount`: комиссия `2.5%`, диапазон `[15.00 ₸, 200.00 ₸]`, разрешён овердрафт в пределах `creditLimit`.
3. **Инкапсуляция и атомарность**: изменение `balance` происходит только через контролируемые методы `credit()`, `debit()`, `restoreBalance()` под общей блокировкой `ReentrantLock` с откатом балансов при сбое.

---

## REST API эндпоинты

| Метод | Маршрут | Назначение | Коды ответа |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/accounts` | Список всех счетов (с `minFee`, `maxFee`) | `200` |
| `GET` | `/api/accounts/{id}` | Детали счёта | `200`, `404` |
| `POST` | `/api/accounts` | Открытие нового счёта (по умолчанию `KZT`) | `201`, `400` |
| `POST` | `/api/accounts/{id}/deposit` | Пополнение счёта (категория необязательна) | `200`, `400`, `404`, `409` |
| `POST` | `/api/accounts/{id}/withdraw` | Снятие средств с категорией расхода | `200`, `400`, `404`, `409` |
| `POST` | `/api/accounts/{id}/freeze` | Заморозка счёта | `200`, `404` |
| `POST` | `/api/accounts/{id}/unfreeze` | Разморозка счёта | `200`, `404` |
| `DELETE` | `/api/accounts/{id}` | Закрытие счёта с нулевым балансом | `200`, `404`, `409` |
| `POST` | `/api/transfers/preview` | Предпросмотр внутреннего перевода | `200` |
| `POST` | `/api/transfers` | Атомарный перевод между своими счетами | `201`, `400`, `404`, `409` |
| `POST` | `/api/transfers/external/preview` | Предпросмотр перевода по номеру телефона | `200` |
| `POST` | `/api/transfers/external` | Внешний перевод по номеру телефона (`EXTERNAL_TRANSFER`) | `201`, `400`, `404`, `409` |
| `GET` | `/api/transactions` | История операций (`accountId`, `type`, `category`, `search`, `limit`) | `200`, `400` |
| `GET` | `/api/transactions/export` | Скачивание выписки в CSV (UTF-8 BOM) | `200`, `400` |
| `GET` | `/api/analytics` | Финансовая аналитика (`days`, `accountId`) | `200`, `404` |
| `GET` | `/api/analytics/export` | Экспорт 3-секционного аналитического отчёта `analytics-report.csv` | `200`, `404` |

---

## Сборка, тестирование и запуск (Java 17+)

### Сборка проекта
```powershell
mvn compile
```

### Запуск модульных тестов (JUnit 5)
Тесты изолированы через `@TempDir` и не затрагивают реальную папку `data/`:
```powershell
mvn test
# или с полной пересборкой:
mvn clean test
```

### Запуск сервера
1. **В IntelliJ IDEA**: откройте `src/main/java/com/bank/Main.java` и нажмите **Run 'Main.main()'**.
2. **Из командной строки**:
   ```powershell
   mvn compile
   mvn dependency:copy-dependencies -DoutputDirectory=target/lib
   java -cp "target/classes;target/lib/*" com.bank.Main
   ```
3. Откройте в браузере **http://localhost:8080**.
