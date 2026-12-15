package com.bank.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Сводный DTO финансовой аналитики, полностью рассчитываемый на стороне Java.
 */
public class AnalyticsSummary {

    private final BigDecimal totalBalance;
    private final BigDecimal totalAvailableFunds;
    private final BigDecimal totalIncome;
    private final BigDecimal totalExpenses;
    private final BigDecimal totalFees;
    private final BigDecimal netCashFlow;
    private final BigDecimal savingsRate;
    private final int periodDays;
    private final int activeAccountsCount;
    private final int totalAccountsCount;
    private final int transactionsCount;
    private final String currency;
    private final List<CategoryBreakdown> categoryBreakdown;
    private final List<BalancePoint> balanceHistory;

    public AnalyticsSummary(BigDecimal totalBalance,
                            BigDecimal totalAvailableFunds,
                            BigDecimal totalIncome,
                            BigDecimal totalExpenses,
                            BigDecimal totalFees,
                            BigDecimal netCashFlow,
                            BigDecimal savingsRate,
                            int periodDays,
                            int activeAccountsCount,
                            int totalAccountsCount,
                            int transactionsCount,
                            String currency,
                            List<CategoryBreakdown> categoryBreakdown,
                            List<BalancePoint> balanceHistory) {
        this.totalBalance = totalBalance;
        this.totalAvailableFunds = totalAvailableFunds;
        this.totalIncome = totalIncome;
        this.totalExpenses = totalExpenses;
        this.totalFees = totalFees;
        this.netCashFlow = netCashFlow;
        this.savingsRate = savingsRate;
        this.periodDays = periodDays;
        this.activeAccountsCount = activeAccountsCount;
        this.totalAccountsCount = totalAccountsCount;
        this.transactionsCount = transactionsCount;
        this.currency = currency;
        this.categoryBreakdown = categoryBreakdown;
        this.balanceHistory = balanceHistory;
    }

    public BigDecimal getTotalBalance() {
        return totalBalance;
    }

    public BigDecimal getTotalAvailableFunds() {
        return totalAvailableFunds;
    }

    public BigDecimal getTotalIncome() {
        return totalIncome;
    }

    public BigDecimal getTotalExpenses() {
        return totalExpenses;
    }

    public BigDecimal getTotalFees() {
        return totalFees;
    }

    public BigDecimal getNetCashFlow() {
        return netCashFlow;
    }

    public BigDecimal getSavingsRate() {
        return savingsRate;
    }

    public int getPeriodDays() {
        return periodDays;
    }

    public int getActiveAccountsCount() {
        return activeAccountsCount;
    }

    public int getTotalAccountsCount() {
        return totalAccountsCount;
    }

    public int getTransactionsCount() {
        return transactionsCount;
    }

    public String getCurrency() {
        return currency;
    }

    public List<CategoryBreakdown> getCategoryBreakdown() {
        return categoryBreakdown;
    }

    public List<BalancePoint> getBalanceHistory() {
        return balanceHistory;
    }
}
