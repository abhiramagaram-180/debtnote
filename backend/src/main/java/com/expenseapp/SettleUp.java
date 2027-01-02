package com.expenseapp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Works out the fewest payments that bring every balance to zero.
public class SettleUp {

	public record Payment(String from, String to, long amountPaise) {
	}

	// Trying every combination doubles the work with each extra person, so stop at this many.
	private static final int MAX_EXACT = 16;

	// A set of k people whose balances add up to zero can settle among themselves in k - 1 payments.
	// So the more such sets we split everyone into, the fewer payments are needed overall.
	public static List<Payment> payments(Map<String, Long> balances) {
		List<String> people = new ArrayList<>();
		for (String name : balances.keySet()) {
			if (balances.get(name) != 0) {
				people.add(name);
			}
		}

		if (people.size() > MAX_EXACT) {
			// Still settles everyone, but may not be the very fewest.
			return settle(people, balances);
		}

		List<Payment> payments = new ArrayList<>();
		for (List<String> set : mostZeroSets(people, balances)) {
			payments.addAll(settle(set, balances));
		}
		return payments;
	}

	// Splits people into as many sets as possible that each add up to zero.
	// A "mask" is a number whose bits say who is included: 5 is binary 101, so persons 0 and 2.
	private static List<List<String>> mostZeroSets(List<String> people, Map<String, Long> balances) {
		int everyone = (1 << people.size()) - 1;
		long[] sum = new long[everyone + 1];
		int[] most = new int[everyone + 1]; // most zero sets that can be completed within this mask
		int[] last = new int[everyone + 1]; // the person to take out to get there

		for (int mask = 1; mask <= everyone; mask++) {
			int first = Integer.numberOfTrailingZeros(mask);
			sum[mask] = sum[mask & ~(1 << first)] + balances.get(people.get(first));
			most[mask] = -1;
			for (int i = 0; i < people.size(); i++) {
				if ((mask & (1 << i)) != 0 && most[mask & ~(1 << i)] > most[mask]) {
					most[mask] = most[mask & ~(1 << i)];
					last[mask] = i;
				}
			}
			if (sum[mask] == 0) {
				most[mask]++;
			}
		}

		// Walk back from everyone, starting a new set each time what is left adds up to zero.
		List<List<String>> sets = new ArrayList<>();
		for (int mask = everyone; mask != 0; mask &= ~(1 << last[mask])) {
			if (sum[mask] == 0) {
				sets.add(new ArrayList<>());
			}
			sets.getLast().add(people.get(last[mask]));
		}
		return sets;
	}

	// Matches people who owe with people who are owed. Each payment finishes off at least one person.
	private static List<Payment> settle(List<String> people, Map<String, Long> balances) {
		List<String> owing = people.stream().filter(name -> balances.get(name) < 0).toList();
		List<String> owed = people.stream().filter(name -> balances.get(name) > 0).toList();
		List<Payment> payments = new ArrayList<>();
		if (owing.isEmpty()) {
			return payments;
		}

		int from = 0;
		int to = 0;
		long toPay = -balances.get(owing.get(0));
		long toGet = balances.get(owed.get(0));
		while (true) {
			long amount = Math.min(toPay, toGet);
			payments.add(new Payment(owing.get(from), owed.get(to), amount));
			toPay -= amount;
			toGet -= amount;
			if (toPay == 0) {
				from++;
				if (from == owing.size()) {
					return payments;
				}
				toPay = -balances.get(owing.get(from));
			}
			if (toGet == 0) {
				to++;
				toGet = balances.get(owed.get(to));
			}
		}
	}

}
