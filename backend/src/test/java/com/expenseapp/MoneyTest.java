package com.expenseapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
