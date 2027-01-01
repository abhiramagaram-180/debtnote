package com.expenseapp;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Works out how much each person is owed (positive) or owes (negative), in paise.
public class BalanceCalculator {

	public static Map<String, Long> calculate(List<Expense> expenses) {
		// Like a Python dict, but kept sorted by name.
		Map<String, Long> balances = new TreeMap<>();

		for (Expense expense : expenses) {
			List<String> people = expense.splitBetween();

			// The payer is owed the full amount...
			add(balances, expense.paidBy(), expense.amountPaise());

			// ...and everyone in the split owes their share.
			// 100 paise between 3 people is 33 each with 1 left over,
			// so the first person pays 34. The shares always add up to the amount.
			long share = expense.amountPaise() / people.size();
			long leftover = expense.amountPaise() % people.size();

			for (int i = 0; i < people.size(); i++) {
				long extra = i < leftover ? 1 : 0;
				add(balances, people.get(i), -(share + extra));
			}
		}

		return balances;
	}

	// Same as this Python: balances[name] = balances.get(name, 0) + paise
	private static void add(Map<String, Long> balances, String name, long paise) {
		balances.put(name, balances.getOrDefault(name, 0L) + paise);
	}

}
