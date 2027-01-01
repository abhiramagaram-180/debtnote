package com.expenseapp;

import java.util.List;

// One expense. amountPaise is whole paise, so 300 rupees is 30000.
public record Expense(String description, long amountPaise, String paidBy, List<String> splitBetween) {
}
