package com.bank.model;

import java.math.BigDecimal;

/**
 * DTO элемента разбивки расходов по категориям для аналитики.
 */
public class CategoryBreakdown {

    private final Category category;
    private final String label;
    private final BigDecimal amount;
    private final BigDecimal percentage;
    private final int transactionCount;

    public CategoryBreakdown(Category category,
                             String label,
                             BigDecimal amount,
                             BigDecimal percentage,
                             int transactionCount) {
        this.category = category;
        this.label = label;
        this.amount = amount;
        this.percentage = percentage;
        this.transactionCount = transactionCount;
    }

    public Category getCategory() {
        return category;
    }

    public String getLabel() {
        return label;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public int getTransactionCount() {
        return transactionCount;
    }
}
