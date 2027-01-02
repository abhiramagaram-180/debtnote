package com.expenseapp;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

// All the SQL for groups and their expenses.
@Repository
public class GroupStore {

	public record Group(long id, String name, String inviteCode) {
	}

	// Ends the name of every friend who has not signed up.
	public static final String GUEST = " (guest)";

	private final JdbcClient db;

	public GroupStore(JdbcClient db) {
		this.db = db;
	}

	public List<Group> groupsOf(String username) {
		return db.sql("""
				select g.id, g.name, g.invite_code
				from groups g join group_members m on m.group_id = g.id
				where m.username = ? order by g.id desc
				""").param(username).query(Group.class).list();
	}

	// Empty if the group does not exist or the user is not in it.
	public Optional<Group> find(long groupId, String username) {
		return db.sql("""
				select g.id, g.name, g.invite_code
				from groups g join group_members m on m.group_id = g.id
				where g.id = ? and m.username = ?
				""").params(groupId, username).query(Group.class).optional();
	}

	public Optional<Group> findByInvite(String inviteCode) {
		return db.sql("select id, name, invite_code from groups where invite_code = ?")
				.param(inviteCode).query(Group.class).optional();
	}

	// Transactional: either every row is saved, or none are.
	@Transactional
	public Group create(String name, String username) {
		// A random UUID is long enough that nobody can guess it.
		Group group = db.sql("insert into groups (name, invite_code) values (?, ?) returning id, name, invite_code")
				.params(name, UUID.randomUUID().toString()).query(Group.class).single();
		join(group.id(), username);
		return group;
	}

	// Joining twice does nothing.
	public void join(long groupId, String username) {
		db.sql("insert into group_members (group_id, username) values (?, ?) on conflict do nothing")
				.params(groupId, username).update();
	}

	public List<String> members(long groupId) {
		return db.sql("select username from group_members where group_id = ? order by username")
				.param(groupId).query(String.class).list();
	}

	// Returns false if the group already has a guest with this name.
	public boolean addGuest(long groupId, String name) {
		return db.sql("""
				insert into group_members (group_id, username)
				select :group, :name
				where not exists (select 1 from group_members
					where group_id = :group and lower(username) = lower(:name))
				""").param("group", groupId).param("name", name + GUEST).update() == 1;
	}

	// Returns false if an expense still uses the guest.
	@Transactional
	public boolean removeGuest(long groupId, String guest) {
		lockGuest(groupId, guest);
		boolean used = db.sql("""
				select exists (select 1 from expenses e left join expense_people p on p.expense_id = e.id
					where e.group_id = ? and (e.paid_by = ? or p.username = ?))
				""").params(groupId, guest, guest).query(Boolean.class).single();
		if (!used) {
			db.sql("delete from group_members where group_id = ? and username = ?").params(groupId, guest).update();
		}
		return !used;
	}

	// Hands all of a guest's expenses to the real person, then removes the guest.
	// If both are in the same expense, changes nothing and returns that expense's description.
	@Transactional
	public Optional<String> claimGuest(long groupId, String guest, String username) {
		lockGuest(groupId, guest);
		Optional<String> clash = db.sql("""
				select e.description from expenses e
				join expense_people a on a.expense_id = e.id and a.username = ?
				join expense_people b on b.expense_id = e.id and b.username = ?
				where e.group_id = ? order by e.id limit 1
				""").params(guest, username, groupId).query(String.class).optional();
		if (clash.isPresent()) {
			return clash;
		}

		// Write down today's order first, so the new name cannot move a leftover paisa to someone else.
		db.sql("""
				update expense_people p set position = o.place
				from (select expense_id, username,
						row_number() over (partition by expense_id order by position, username) as place
					from expense_people
					where expense_id in (select expense_id from expense_people where username = :guest)
						and expense_id in (select id from expenses where group_id = :group)) o
				where p.expense_id = o.expense_id and p.username = o.username
				""").param("guest", guest).param("group", groupId).update();
		db.sql("""
				update expense_people set username = ?
				where username = ? and expense_id in (select id from expenses where group_id = ?)
				""").params(username, guest, groupId).update();
		db.sql("update expenses set paid_by = ? where paid_by = ? and group_id = ?")
				.params(username, guest, groupId).update();
		db.sql("delete from group_members where group_id = ? and username = ?").params(groupId, guest).update();
		return Optional.empty();
	}

	// Makes anyone saving an expense with this guest wait until we finish.
	private void lockGuest(long groupId, String guest) {
		if (guest == null || !guest.endsWith(GUEST) || !lockMember(groupId, guest, "for update")) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This guest is no longer in the group.");
		}
	}

	private boolean lockMember(long groupId, String name, String lock) {
		return db.sql("select username from group_members where group_id = ? and username = ? " + lock)
				.params(groupId, name).query(String.class).optional().isPresent();
	}

	@Transactional
	public void addExpense(long groupId, Expense expense) {
		long id = db.sql("""
				insert into expenses (group_id, description, amount_paise, paid_by)
				values (?, ?, ?, ?) returning id
				""")
				.params(groupId, expense.description(), expense.amountPaise(), expense.paidBy())
				.query(Long.class).single();
		addPeople(groupId, id, expense.splitBetween());
	}

	// Returns false if the group has no such expense.
	@Transactional
	public boolean updateExpense(long groupId, long expenseId, Expense expense) {
		if (!lockExpense(groupId, expenseId)) {
			return false;
		}
		db.sql("update expenses set description = ?, amount_paise = ?, paid_by = ? where id = ?")
				.params(expense.description(), expense.amountPaise(), expense.paidBy(), expenseId).update();
		db.sql("delete from expense_people where expense_id = ?").param(expenseId).update();
		addPeople(groupId, expenseId, expense.splitBetween());
		return true;
	}

	// Returns false if the group has no such expense.
	@Transactional
	public boolean deleteExpense(long groupId, long expenseId) {
		if (!lockExpense(groupId, expenseId)) {
			return false;
		}
		db.sql("delete from expense_people where expense_id = ?").param(expenseId).update();
		db.sql("delete from expenses where id = ?").param(expenseId).update();
		return true;
	}

	// "for update" makes anyone else changing this expense wait until we finish.
	private boolean lockExpense(long groupId, long expenseId) {
		return db.sql("select id from expenses where id = ? and group_id = ? for update")
				.params(expenseId, groupId).query(Long.class).optional().isPresent();
	}

	private void addPeople(long groupId, long expenseId, List<String> people) {
		for (String person : people) {
			// The lock stops a guest from being removed halfway through.
			if (!lockMember(groupId, person, "for key share")) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Everyone in an expense must be in the group.");
			}
			db.sql("insert into expense_people (expense_id, username) values (?, ?)")
					.params(expenseId, person).update();
		}
	}

	public List<Expense> expenses(long groupId) {
		return db.sql("""
				select e.id, e.description, e.amount_paise, e.paid_by, array_agg(p.username order by p.position, p.username) as people
				from expenses e join expense_people p on p.expense_id = e.id
				where e.group_id = ?
				group by e.id order by e.id desc
				""").param(groupId)
				.query((row, number) -> new Expense(row.getLong("id"), row.getString("description"),
						row.getLong("amount_paise"), row.getString("paid_by"),
						 List.of((String[]) row.getArray("people").getArray())))
				.list();
	}

}
