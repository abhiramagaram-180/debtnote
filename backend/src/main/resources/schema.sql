create table if not exists users (
	username text primary key,
	password_hash text not null
);

-- "Asha" and "asha" cannot both sign up.
create unique index if not exists users_username_any_case on users (lower(username));

create table if not exists groups (
	id bigint generated always as identity primary key,
	name text not null,
	invite_code text not null unique
);

-- A friend who has not signed up is a "guest", with a name like "Meera (guest)".
-- Real usernames cannot contain spaces or brackets, so the two never clash.
create table if not exists group_members (
	group_id bigint not null references groups (id),
	username text not null,
	primary key (group_id, username)
);

create table if not exists expenses (
	id bigint generated always as identity primary key,
	group_id bigint not null references groups (id),
	description text not null,
	amount_paise bigint not null check (amount_paise > 0),
	paid_by text not null,
	foreign key (group_id, paid_by) references group_members (group_id, username)
);

create index if not exists expenses_group on expenses (group_id);

-- One row for each person who shares an expense.
create table if not exists expense_people (
	expense_id bigint not null references expenses (id),
	username text not null,
	primary key (expense_id, username)
);

-- Changes for databases made before guests existed. Running these again does nothing.
alter table group_members drop constraint if exists group_members_username_fkey;
alter table expense_people drop constraint if exists expense_people_username_fkey;

-- Leftover paise go to the first people in an expense. This keeps their order when a guest's name changes.
alter table expense_people add column if not exists position int not null default 0;
