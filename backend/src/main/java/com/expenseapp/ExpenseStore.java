package com.expenseapp;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

// All the SQL for expenses.
@Repository
public class ExpenseStore {

	private final JdbcClient db;

	public ExpenseStore(JdbcClient db) {
		this.db = db;
	}

	// Transactional: either every row is saved, or none are.
	@Transactional
	public void add(Expense expense) {
		long id = db.sql("insert into expenses (description, amount_paise, paid_by) values (?, ?, ?) returning id")
				.params(expense.description(), expense.amountPaise(), expense.paidBy())
				.query(Long.class).single();
		for (String person : expense.splitBetween()) {
			db.sql("insert into expense_people (expense_id, person) values (?, ?)").params(id, person).update();
		}
	}

	public List<Expense> list() {
		return db.sql("""
				select e.description, e.amount_paise, e.paid_by, array_agg(p.person order by p.person) as people
				from expenses e join expense_people p on p.expense_id = e.id
				group by e.id order by e.id
				""")
				.query((row, number) -> new Expense(row.getString("description"), row.getLong("amount_paise"),
						row.getString("paid_by"), List.of((String[]) row.getArray("people").getArray())))
				.list();
	}

}
