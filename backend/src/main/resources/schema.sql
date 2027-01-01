create table if not exists expenses (
	id bigint generated always as identity primary key,
	description text not null,
	amount_paise bigint not null check (amount_paise > 0),
	paid_by text not null
);

-- One row for each person who shares an expense.
create table if not exists expense_people (
	expense_id bigint not null references expenses (id),
	person text not null,
	primary key (expense_id, person)
);
