package com.expenseapp;

import java.security.Principal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.expenseapp.GroupStore.Group;

@RestController
public class GroupController {

	// Ten crore rupees. Stops typing mistakes from becoming absurd balances.
	private static final long MAX_PAISE = 10_000_000_000L;

	record NewGroup(String name) {
	}

	// What the page sends to add or edit an expense.
	record ExpenseForm(String description, long amountPaise, String paidBy, List<String> splitBetween) {
	}

	// Everything the group screen shows.
	record GroupPage(Group group, List<String> members, List<Expense> expenses, Map<String, Long> balances,
			List<SettleUp.Payment> debts, List<SettleUp.Payment> payments) {
	}

	private final GroupStore store;

	public GroupController(GroupStore store) {
		this.store = store;
	}

	@GetMapping("/api/groups")
	public List<Group> myGroups(Principal user) {
		return store.groupsOf(user.getName());
	}

	@PostMapping("/api/groups")
	@ResponseStatus(HttpStatus.CREATED)
	public Group createGroup(@RequestBody NewGroup form, Principal user) {
		return store.create(checkText(form.name(), "group name"), user.getName());
	}

	@PostMapping("/api/join/{inviteCode}")
	public Group join(@PathVariable String inviteCode, Principal user) {
		Group group = store.findByInvite(inviteCode).orElseThrow(
				() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "This invite link does not work."));
		store.join(group.id(), user.getName());
		return group;
	}

	@GetMapping("/api/groups/{id}")
	public GroupPage showGroup(@PathVariable long id, Principal user) {
		Group group = findMine(id, user);
		List<Expense> expenses = store.expenses(id);
		Map<String, Long> balances = BalanceCalculator.calculate(expenses);
		return new GroupPage(group, store.members(id), expenses, balances,
				BalanceCalculator.debts(expenses.reversed()), SettleUp.payments(balances));
	}

	@PostMapping("/api/groups/{id}/expenses")
	@ResponseStatus(HttpStatus.CREATED)
	public void addExpense(@PathVariable long id, @RequestBody ExpenseForm form, Principal user) {
		findMine(id, user);
		store.addExpense(id, checkExpense(id, form));
	}

	// Records that one person paid another back. It counts as an expense that only the other person shares.
	@PostMapping("/api/groups/{id}/payments")
	@ResponseStatus(HttpStatus.CREATED)
	public void addPayment(@PathVariable long id, @RequestBody SettleUp.Payment payment, Principal user) {
		findMine(id, user);
		if (payment.to() == null || payment.to().equals(payment.from())) {
			throw badRequest("A payment needs two different people.");
		}
		Expense expense = checkExpense(id, new ExpenseForm(payment.from() + " paid " + payment.to() + " back",
				payment.amountPaise(), payment.from(), List.of(payment.to())));
		store.addExpense(id, new Expense(null, expense.description(), expense.amountPaise(), expense.paidBy(),
				expense.splitBetween(), true));
	}

	// Only the person who paid can edit an expense.
	@PutMapping("/api/groups/{id}/expenses/{expenseId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void editExpense(@PathVariable long id, @PathVariable long expenseId, @RequestBody ExpenseForm form,
			Principal user) {
		Expense old = findExpense(id, expenseId, user);
		if (old.payback()) {
			throw badRequest("A payment cannot be edited. Delete it instead.");
		}
		if (!old.paidBy().equals(user.getName())) {
			throw forbidden("Only " + old.paidBy() + " can edit this, because they paid.");
		}
		if (!store.updateExpense(id, expenseId, checkExpense(id, form))) {
			throw expenseGone();
		}
	}

	// Anyone else in the group can only add themselves to the split.
	@PostMapping("/api/groups/{id}/expenses/{expenseId}/join")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void joinExpense(@PathVariable long id, @PathVariable long expenseId, Principal user) {
		if (findExpense(id, expenseId, user).payback()) {
			throw badRequest("This is a payment between two people, so it cannot be split.");
		}
		if (!store.joinExpense(id, expenseId, user.getName())) {
			throw expenseGone();
		}
	}

	// The person who paid can delete it. Either person can delete a payment between them.
	@DeleteMapping("/api/groups/{id}/expenses/{expenseId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteExpense(@PathVariable long id, @PathVariable long expenseId, Principal user) {
		Expense expense = findExpense(id, expenseId, user);
		boolean gotPaidBack = expense.payback() && expense.splitBetween().contains(user.getName());
		if (!expense.paidBy().equals(user.getName()) && !gotPaidBack) {
			throw forbidden("Only " + expense.paidBy() + " can delete this, because they paid.");
		}
		if (!store.deleteExpense(id, expenseId)) {
			throw expenseGone();
		}
	}

	private Expense findExpense(long groupId, long expenseId, Principal user) {
		findMine(groupId, user);
		return store.expenses(groupId).stream().filter(expense -> expense.id() == expenseId).findFirst()
				.orElseThrow(GroupController::expenseGone);
	}

	private Expense checkExpense(long groupId, ExpenseForm expense) {
		String description = checkText(expense.description(), "description");

		if (expense.amountPaise() <= 0 || expense.amountPaise() > MAX_PAISE) {
			throw badRequest("The amount must be above zero and at most 10 crore rupees.");
		}
		if (expense.splitBetween() == null || expense.splitBetween().isEmpty()) {
			throw badRequest("Choose at least one person to split between.");
		}

		Set<String> members = new HashSet<>(store.members(groupId));
		Set<String> people = new HashSet<>(expense.splitBetween());
		if (!members.contains(expense.paidBy()) || !members.containsAll(people)) {
			throw badRequest("Everyone in an expense must be in the group.");
		}
		return new Expense(null, description, expense.amountPaise(), expense.paidBy(), List.copyOf(people), false);
	}

	// Every group request goes through this, so people only reach groups they belong to.
	private Group findMine(long id, Principal user) {
		return store.find(id, user.getName()).orElseThrow(
				() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "You are not in this group."));
	}

	private static String checkText(String text, String what) {
		if (text == null || text.isBlank() || text.strip().length() > 100) {
			throw badRequest("The " + what + " needs 1 to 100 characters.");
		}
		return text.strip();
	}

	private static ResponseStatusException expenseGone() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "This expense was already deleted.");
	}

	private static ResponseStatusException forbidden(String message) {
		return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
	}

	private static ResponseStatusException badRequest(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

}
