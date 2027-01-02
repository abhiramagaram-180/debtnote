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

	record Guest(String name) {
	}

	// Everything the group screen shows.
	record GroupPage(Group group, List<String> members, List<String> guests, List<Expense> expenses, Map<String, Long> balances,
			List<SettleUp.Payment> payments) {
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
		List<String> members = store.members(id);
		List<String> guests = members.stream().filter(name -> name.endsWith(GroupStore.GUEST)).toList();
		return new GroupPage(group, members, guests, expenses, balances, SettleUp.payments(balances));
	}

	// Adds a friend who has not signed up yet.
	@PostMapping("/api/groups/{id}/guests")
	@ResponseStatus(HttpStatus.CREATED)
	public void addGuest(@PathVariable long id, @RequestBody Guest guest, Principal user) {
		findMine(id, user);
		// Letters in any language, numbers, spaces and a few marks.
		if (guest.name() == null || !guest.name().strip().matches("[\\p{L}\\p{M}\\p{N}_ .'-]{1,30}")) {
			throw badRequest("A friend's name needs 1 to 30 letters or numbers.");
		}
		if (!store.addGuest(id, guest.name().strip())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The group already has a guest with that name.");
		}
	}

	@PostMapping("/api/groups/{id}/guests/remove")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void removeGuest(@PathVariable long id, @RequestBody Guest guest, Principal user) {
		findMine(id, user);
		if (!store.removeGuest(id, guest.name())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT,
					guest.name() + " is in an expense. Take them out of it first.");
		}
	}

	// "This is me": the logged-in user takes over a guest's expenses.
	@PostMapping("/api/groups/{id}/guests/claim")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void claimGuest(@PathVariable long id, @RequestBody Guest guest, Principal user) {
		findMine(id, user);
		store.claimGuest(id, guest.name(), user.getName()).ifPresent(description -> {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "You and " + guest.name() + " are both in \""
					+ description + "\". Edit that expense to remove one of you first.");
		});
	}

	@PostMapping("/api/groups/{id}/expenses")
	@ResponseStatus(HttpStatus.CREATED)
	public void addExpense(@PathVariable long id, @RequestBody Expense expense, Principal user) {
		findMine(id, user);
		store.addExpense(id, checkExpense(id, expense));
	}

	// Anyone in the group can fix or delete any of its expenses.
	@PutMapping("/api/groups/{id}/expenses/{expenseId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void editExpense(@PathVariable long id, @PathVariable long expenseId, @RequestBody Expense expense,
			Principal user) {
		findMine(id, user);
		if (!store.updateExpense(id, expenseId, checkExpense(id, expense))) {
			throw expenseGone();
		}
	}

	@DeleteMapping("/api/groups/{id}/expenses/{expenseId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteExpense(@PathVariable long id, @PathVariable long expenseId, Principal user) {
		findMine(id, user);
		if (!store.deleteExpense(id, expenseId)) {
			throw expenseGone();
		}
	}

	private Expense checkExpense(long groupId, Expense expense) {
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
		return new Expense(null, description, expense.amountPaise(), expense.paidBy(), List.copyOf(people));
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

	private static ResponseStatusException badRequest(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

}
