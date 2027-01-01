package com.expenseapp;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// CrossOrigin lets the React page, which runs on port 5173, call this app on port 8080.
@CrossOrigin(origins = "http://localhost:5173")
@RestController
public class ExpenseController {

	private final ExpenseStore expenses;

	public ExpenseController(ExpenseStore expenses) {
		this.expenses = expenses;
	}

	@PostMapping("/expenses")
	public Expense addExpense(@RequestBody Expense expense) {
		// Refuse an expense we could not split. "throw" is Python's "raise".
		if (expense.amountPaise() <= 0 || isBlank(expense.description()) || isBlank(expense.paidBy())
				|| expense.splitBetween() == null || expense.splitBetween().isEmpty()
				|| expense.splitBetween().stream().anyMatch(ExpenseController::isBlank)
				|| new HashSet<>(expense.splitBetween()).size() != expense.splitBetween().size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"An expense needs a description, an amount above zero, who paid, and different people to split between");
		}
		expenses.add(expense);
		return expense;
	}

	@GetMapping("/expenses")
	public List<Expense> listExpenses() {
		return expenses.list();
	}

	@GetMapping("/balances")
	public Map<String, Long> getBalances() {
		return BalanceCalculator.calculate(expenses.list());
	}

	private static boolean isBlank(String text) {
		return text == null || text.isBlank();
	}

}
