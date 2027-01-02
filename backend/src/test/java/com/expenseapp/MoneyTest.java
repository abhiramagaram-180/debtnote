package com.expenseapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.expenseapp.SettleUp.Payment;

// Checks the money rules. These need no database.
class MoneyTest {

	@Test
	void leftoverPaiseAreSharedOutExactly() {
		Expense tea = new Expense(null, "Tea", 100, "Ravi", List.of("Asha", "Meera", "Ravi"), false);
		assertEquals(Map.of("Asha", -34L, "Meera", -33L, "Ravi", 67L), BalanceCalculator.calculate(List.of(tea)));
	}

	@Test
	void debtsShowBothWhatYouOweAndWhatYouAreOwed() {
		List<Expense> bills = new ArrayList<>(List.of(
				new Expense(1L, "Tickets", 60000, "Asha", List.of("Asha", "Ravi"), false),
				new Expense(2L, "Petrol", 20000, "Meera", List.of("Asha", "Meera"), false),
				new Expense(3L, "Tea", 2000, "Ravi", List.of("Asha", "Ravi"), false)));
		assertEquals(List.of(new Payment("Asha", "Meera", 10000), new Payment("Ravi", "Asha", 29000)),
				BalanceCalculator.debts(bills));

		// Ravi settles for everyone by the shortcut: 19000 to Asha and 10000 to Meera.
		bills.add(new Expense(4L, "", 19000, "Ravi", List.of("Asha"), true));
		bills.add(new Expense(5L, "", 10000, "Ravi", List.of("Meera"), true));
		assertEquals(List.of(), BalanceCalculator.debts(bills));

		// The old circle of debts must not come back with the next bill.
		bills.add(new Expense(6L, "Snacks", 500, "Kiran", List.of("Dev"), false));
		assertEquals(List.of(new Payment("Dev", "Kiran", 500)), BalanceCalculator.debts(bills));
	}

	@Test
	void debtsAlwaysAddUpToTheBalances() {
		Random random = new Random(3);
		List<String> names = List.of("Asha", "Dev", "Kiran", "Meera", "Ravi");
		for (int round = 0; round < 1000; round++) {
			List<Expense> bills = new ArrayList<>();
			for (int i = 0; i < 1 + random.nextInt(8); i++) {
				List<String> people = new ArrayList<>(names);
				Collections.shuffle(people, random);
				bills.add(new Expense(null, "x", 1 + random.nextInt(50), names.get(random.nextInt(5)),
						List.copyOf(people.subList(0, 1 + random.nextInt(5))), false));
			}
			Map<String, Long> fromDebts = new HashMap<>();
			for (Payment debt : BalanceCalculator.debts(bills)) {
				assertTrue(debt.amountPaise() > 0);
				fromDebts.merge(debt.from(), -debt.amountPaise(), Long::sum);
				fromDebts.merge(debt.to(), debt.amountPaise(), Long::sum);
			}
			BalanceCalculator.calculate(bills).forEach(
					(name, paise) -> assertEquals(paise, fromDebts.getOrDefault(name, 0L), bills.toString()));
		}
	}

	@Test
	void nobodyPaysWhenSettled() {
		assertEquals(List.of(), SettleUp.payments(Map.of()));
		assertEquals(List.of(), SettleUp.payments(Map.of("Asha", 0L)));
	}

	@Test
	void findsPairsThatSimpleMatchingMisses() {
		// Matching in order needs 4 payments here. Pairing E with A, and D and F with B, needs 3.
		Map<String, Long> balances = new TreeMap<>(Map.of("A", 300L, "B", 500L, "D", -200L, "E", -300L, "F", -300L));
		assertEquals(3, SettleUp.payments(balances).size());
	}

	@Test
	void alwaysSettlesEveryoneWithTheFewestPayments() {
		Random random = new Random(1);
		for (int round = 0; round < 2000; round++) {
			Map<String, Long> balances = randomBalances(random, 2 + random.nextInt(6), 5);
			List<Payment> payments = SettleUp.payments(balances);
			assertSettles(balances, payments);
			long[] amounts = balances.values().stream().mapToLong(Long::longValue).toArray();
			assertEquals(fewestByTryingEverything(amounts, 0), payments.size(), balances.toString());
		}
	}

	@Test
	void stillSettlesBigGroups() {
		Map<String, Long> balances = randomBalances(new Random(2), 40, 100_000);
		assertSettles(balances, SettleUp.payments(balances));
	}

	private static Map<String, Long> randomBalances(Random random, int people, int max) {
		Map<String, Long> balances = new TreeMap<>();
		long total = 0;
		for (int i = 1; i < people; i++) {
			long paise = random.nextInt(-max, max + 1);
			balances.put("person" + i, paise);
			total += paise;
		}
		balances.put("person0", -total);
		return balances;
	}

	private static void assertSettles(Map<String, Long> balances, List<Payment> payments) {
		Map<String, Long> after = new HashMap<>(balances);
		for (Payment payment : payments) {
			assertTrue(payment.amountPaise() > 0);
			after.merge(payment.from(), payment.amountPaise(), Long::sum);
			after.merge(payment.to(), -payment.amountPaise(), Long::sum);
		}
		assertTrue(after.values().stream().allMatch(paise -> paise == 0), balances + " " + payments);
	}

	// A slow but obviously correct way to find the answer, to compare with.
	private static int fewestByTryingEverything(long[] amounts, int i) {
		while (i < amounts.length && amounts[i] == 0) {
			i++;
		}
		if (i == amounts.length) {
			return 0;
		}
		int best = Integer.MAX_VALUE;
		for (int j = i + 1; j < amounts.length; j++) {
			if (Long.signum(amounts[i]) == -Long.signum(amounts[j])) {
				amounts[j] += amounts[i];
				best = Math.min(best, 1 + fewestByTryingEverything(amounts, i + 1));
				amounts[j] -= amounts[i];
			}
		}
		return best;
	}

}
