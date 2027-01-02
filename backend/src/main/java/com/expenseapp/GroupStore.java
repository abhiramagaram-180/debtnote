package com.expenseapp;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

// All the SQL for groups and their expenses.
@Repository
public class GroupStore {

	public record Group(long id, String name, String inviteCode) {
	}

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

	@Transactional
	public void addExpense(long groupId, Expense expense) {
		long id = db.sql("""
				insert into expenses (group_id, description, amount_paise, paid_by, payback)
				values (?, ?, ?, ?, ?) returning id
				""")
				.params(groupId, expense.description(), expense.amountPaise(), expense.paidBy(),
						expense.payback())
				.query(Long.class).single();
		addPeople(id, expense.splitBetween());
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
		addPeople(expenseId, expense.splitBetween());
		return true;
	}

	// Adds one person to a split and leaves everything else alone. Joining twice does nothing.
	// Returns false if the group has no such expense.
	@Transactional
	public boolean joinExpense(long groupId, long expenseId, String username) {
		if (!lockExpense(groupId, expenseId)) {
			return false;
		}
		db.sql("insert into expense_people (expense_id, username) values (?, ?) on conflict do nothing")
				.params(expenseId, username).update();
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

	private void addPeople(long expenseId, List<String> people) {
		for (String person : people) {
			db.sql("insert into expense_people (expense_id, username) values (?, ?)")
					.params(expenseId, person).update();
		}
	}

	public List<Expense> expenses(long groupId) {
		return db.sql("""
				select e.id, e.description, e.amount_paise, e.paid_by, e.payback, array_agg(p.username order by p.username) as people
				from expenses e join expense_people p on p.expense_id = e.id
				where e.group_id = ?
				group by e.id order by e.id desc
				""").param(groupId)
				.query((row, number) -> new Expense(row.getLong("id"), row.getString("description"),
						row.getLong("amount_paise"), row.getString("paid_by"),
						 List.of((String[]) row.getArray("people").getArray()), row.getBoolean("payback")))
				.list();
	}

}
