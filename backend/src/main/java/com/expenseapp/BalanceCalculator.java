package com.expenseapp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.expenseapp.SettleUp.Payment;

public class BalanceCalculator {

	// How much each person is owed (positive) or owes (negative) overall, in paise.
	public static Map<String, Long> calculate(List<Expense> expenses) {
		// Like a Python dict, but kept sorted by name.
		Map<String, Long> balances = new TreeMap<>();
		for (Expense expense : expenses) {
			addToBalances(balances, expense);
		}
		return balances;
	}

	// Who owes whom, straight from the bills: everyone in a split owes their share to the person who paid.
	// What two people owe each other is cancelled out. Needs the oldest expense first.
	public static List<Payment> debts(List<Expense> oldestFirst) {
		// owes.get("Ravi").get("Asha") is what Ravi owes Asha, before cancelling out.
		Map<String, Map<String, Long>> owes = new TreeMap<>();
		Map<String, Long> balances = new TreeMap<>();

		for (Expense expense : oldestFirst) {
			List<String> people = expense.splitBetween();
			for (int i = 0; i < people.size(); i++) {
				add(owes.computeIfAbsent(people.get(i), name -> new TreeMap<>()), expense.paidBy(), share(expense, i));
			}

			// Settle up takes shortcuts, such as Ravi paying Meera what he owes Asha. That can leave a circle
			// of debts although everyone is settled, so start afresh whenever all the balances are zero.
			addToBalances(balances, expense);
			if (balances.values().stream().allMatch(paise -> paise == 0)) {
				owes.clear();
			}
		}

		List<Payment> debts = new ArrayList<>();
		for (String from : owes.keySet()) {
			for (String to : owes.get(from).keySet()) {
				long owedBack = owes.getOrDefault(to, Map.of()).getOrDefault(from, 0L);
				long paise = owes.get(from).get(to) - owedBack;
				if (paise > 0) {
					debts.add(new Payment(from, to, paise));
				}
			}
		}
		return debts;
	}

	// The payer is owed the full amount, and everyone in the split owes their share.
	private static void addToBalances(Map<String, Long> balances, Expense expense) {
		add(balances, expense.paidBy(), expense.amountPaise());
		for (int i = 0; i < expense.splitBetween().size(); i++) {
			add(balances, expense.splitBetween().get(i), -share(expense, i));
		}
	}

	// 100 paise between 3 people is 33 each with 1 left over, so the first person pays 34.
	// The shares always add up to the amount.
	private static long share(Expense expense, int place) {
		int people = expense.splitBetween().size();
		long leftover = expense.amountPaise() % people;
		return expense.amountPaise() / people + (place < leftover ? 1 : 0);
	}

	// Same as this Python: amounts[name] = amounts.get(name, 0) + paise
	private static void add(Map<String, Long> amounts, String name, long paise) {
		amounts.put(name, amounts.getOrDefault(name, 0L) + paise);
	}

}
