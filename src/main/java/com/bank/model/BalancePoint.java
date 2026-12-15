package com.bank.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO точки временного ряда по дням (баланс на конец дня, доходы и расходы).
 */
public class BalancePoint {

    private final LocalDate date;
    private final String label;
    private final BigDecimal balance;
    private final BigDecimal income;
    private final BigDecimal expense;

    public BalancePoint(LocalDate date,
                        String label,
                        BigDecimal balance,
                        BigDecimal income,
                        BigDecimal expense) {
        this.date = date;
        this.label = label;
        this.balance = balance;
        this.income = income;
        this.expense = expense;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getLabel() {
        return label;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getIncome() {
        return income;
    }

    public BigDecimal getExpense() {
        return expense;
    }
}
