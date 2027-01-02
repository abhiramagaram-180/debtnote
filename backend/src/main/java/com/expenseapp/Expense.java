package com.expenseapp;

import java.util.List;

// One expense. amountPaise is whole paise, so 300 rupees is 30000.
// The database picks the id, so it is null until the expense is saved.
// payback is true when one person pays another back, and not a shared expense.
public record Expense(Long id, String description, long amountPaise, String paidBy, List<String> splitBetween,
		boolean payback) {
}
