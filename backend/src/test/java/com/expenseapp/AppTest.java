package com.expenseapp;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Sends requests to the whole app, using a throwaway database that never touches the real one.
@SpringBootTest
@AutoConfigureMockMvc
class AppTest {

	private static EmbeddedPostgres postgres;

	// This setting wins over backend/.env.
	@DynamicPropertySource
	static void useThrowawayDatabase(DynamicPropertyRegistry settings) throws IOException {
		postgres = EmbeddedPostgres.start();
		settings.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
	}

	@AfterAll
	static void stopDatabase() throws IOException {
		postgres.close();
	}

	@Autowired
	private MockMvc app;

	@Autowired
	private JdbcClient db;

	@Autowired
	private GroupStore store;

	private GroupStore.Group goa;

	// Before each test: Asha and Ravi share a group, and Eve is not in it.
	@BeforeEach
	void setUp() throws Exception {
		db.sql("truncate users, groups, group_members, expenses, expense_people").update();
		for (String name : new String[] { "Asha", "Ravi", "Eve" }) {
			signUp(name, "password1").andExpect(status().isCreated());
		}
		goa = store.create("Goa", "Asha");
		store.join(goa.id(), "Ravi");
	}

	@Test
	void loginNeedsTheRightPassword() throws Exception {
		app.perform(post("/api/login").with(csrf()).param("username", "asha").param("password", "password1"))
				.andExpect(status().isNoContent());
		app.perform(post("/api/login").with(csrf()).param("username", "Asha").param("password", "wrong"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void signUpRefusesBadDetails() throws Exception {
		signUp("ASHA", "password1").andExpect(status().isConflict());
		signUp("Bob", "short").andExpect(status().isBadRequest());
		signUp("a b", "password1").andExpect(status().isBadRequest());
	}

	@Test
	void everythingElseNeedsLogin() throws Exception {
		app.perform(get("/api/groups")).andExpect(status().isUnauthorized());
		app.perform(get("/api/groups/" + goa.id())).andExpect(status().isUnauthorized());
	}

	@Test
	void changesWithoutTheSecurityTokenAreRefused() throws Exception {
		app.perform(post("/api/join/" + goa.inviteCode()).with(user("Eve"))).andExpect(status().isForbidden());
	}

	@Test
	void outsidersCannotSeeOrChangeAGroup() throws Exception {
		app.perform(get("/api/groups/" + goa.id()).with(user("Eve"))).andExpect(status().isNotFound());
		addExpense("Eve", 100, "Asha", "\"Asha\"").andExpect(status().isNotFound());
		app.perform(get("/api/groups").with(user("Eve"))).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void inviteLinkLetsSomeoneIn() throws Exception {
		app.perform(post("/api/join/wrong").with(user("Eve")).with(csrf())).andExpect(status().isNotFound());
		app.perform(post("/api/join/" + goa.inviteCode()).with(user("Eve")).with(csrf())).andExpect(status().isOk());
		app.perform(get("/api/groups/" + goa.id()).with(user("Eve"))).andExpect(jsonPath("$.members", hasSize(3)));
	}

	@Test
	void payingBackSettlesTheGroup() throws Exception {
		addExpense("Asha", 10001, "Asha", "\"Asha\", \"Ravi\"").andExpect(status().isCreated());
		app.perform(get("/api/groups/" + goa.id()).with(user("Ravi")))
				.andExpect(jsonPath("$.balances.Asha").value(5000))
				.andExpect(jsonPath("$.balances.Ravi").value(-5000))
				.andExpect(jsonPath("$.payments", hasSize(1)))
				.andExpect(jsonPath("$.payments[0].from").value("Ravi"))
				.andExpect(jsonPath("$.payments[0].to").value("Asha"))
				.andExpect(jsonPath("$.payments[0].amountPaise").value(5000));

		payBack("Ravi", "Ravi", "Asha", 5000).andExpect(status().isCreated());
		app.perform(get("/api/groups/" + goa.id()).with(user("Ravi")))
				.andExpect(jsonPath("$.payments", hasSize(0)));
	}

	@Test
	void badExpensesAreRefused() throws Exception {
		addExpense("Asha", 0, "Asha", "\"Asha\"").andExpect(status().isBadRequest());
		addExpense("Asha", 100, "Asha", "").andExpect(status().isBadRequest());
		addExpense("Asha", 100, "Eve", "\"Asha\"").andExpect(status().isBadRequest());
		addExpense("Asha", 100, "Asha", "\"Eve\"").andExpect(status().isBadRequest());
	}

	@Test
	void expensesCanBeFixedAndDeleted() throws Exception {
		addExpense("Ravi", 100, "Ravi", "\"Asha\", \"Ravi\"").andExpect(status().isCreated());
		String url = "/api/groups/" + goa.id() + "/expenses/" + store.expenses(goa.id()).getFirst().id();
		String fixed = """
				{"description": "Lunch", "amountPaise": 900, "paidBy": "Ravi", "splitBetween": ["Asha"]}
				""";

		app.perform(put(url).with(user("Ravi")).with(csrf()).contentType("application/json").content(fixed))
				.andExpect(status().isNoContent());
		app.perform(get("/api/groups/" + goa.id()).with(user("Asha")))
				.andExpect(jsonPath("$.expenses", hasSize(1)))
				.andExpect(jsonPath("$.expenses[0].description").value("Lunch"))
				.andExpect(jsonPath("$.balances.Asha").value(-900))
				.andExpect(jsonPath("$.balances.Ravi").value(900));
		app.perform(put(url).with(user("Ravi")).with(csrf()).contentType("application/json")
				.content(fixed.replace("900", "0"))).andExpect(status().isBadRequest());

		app.perform(delete(url).with(user("Ravi")).with(csrf())).andExpect(status().isNoContent());
		app.perform(delete(url).with(user("Ravi")).with(csrf())).andExpect(status().isNotFound());
		app.perform(get("/api/groups/" + goa.id()).with(user("Asha"))).andExpect(jsonPath("$.expenses", hasSize(0)));
	}

	@Test
	void outsidersCannotChangeExpensesThroughTheirOwnGroup() throws Exception {
		addExpense("Asha", 100, "Asha", "\"Asha\"").andExpect(status().isCreated());
		long expenseId = store.expenses(goa.id()).getFirst().id();
		long evesGroup = store.create("Eve's group", "Eve").id();
		for (long groupId : new long[] { goa.id(), evesGroup }) {
			String url = "/api/groups/" + groupId + "/expenses/" + expenseId;
			app.perform(delete(url).with(user("Eve")).with(csrf())).andExpect(status().isNotFound());
			app.perform(put(url).with(user("Eve")).with(csrf()).contentType("application/json").content("""
					{"description": "x", "amountPaise": 1, "paidBy": "Eve", "splitBetween": ["Eve"]}
					""")).andExpect(status().isNotFound());
		}
	}

	@Test
	void onlyThePayerCanEditOrDelete() throws Exception {
		addExpense("Asha", 100, "Asha", "\"Asha\", \"Ravi\"").andExpect(status().isCreated());
		String url = "/api/groups/" + goa.id() + "/expenses/" + store.expenses(goa.id()).getFirst().id();
		app.perform(delete(url).with(user("Ravi")).with(csrf())).andExpect(status().isForbidden());
		app.perform(put(url).with(user("Ravi")).with(csrf()).contentType("application/json").content("""
				{"description": "x", "amountPaise": 1, "paidBy": "Asha", "splitBetween": ["Asha"]}
				""")).andExpect(status().isForbidden());
		assertEquals(100, store.expenses(goa.id()).getFirst().amountPaise());
	}

	@Test
	void someoneWhoJoinsLateCanAddThemselvesToAnOldBill() throws Exception {
		// Petrol is split between two people and already paid back before Eve joins.
		addExpense("Asha", 30000, "Asha", "\"Asha\", \"Ravi\"").andExpect(status().isCreated());
		long petrol = store.expenses(goa.id()).getFirst().id();
		payBack("Asha", "Ravi", "Asha", 15000).andExpect(status().isCreated());
		long payment = store.expenses(goa.id()).getFirst().id();

		join("Eve", petrol).andExpect(status().isNotFound());
		store.join(goa.id(), "Eve");
		join("Eve", petrol).andExpect(status().isNoContent());
		join("Eve", petrol).andExpect(status().isNoContent());
		join("Eve", payment).andExpect(status().isBadRequest());

		// Each share is now 10000. Ravi already paid 15000, so Eve owes Asha and Ravi 5000 each.
		app.perform(get("/api/groups/" + goa.id()).with(user("Eve")))
				.andExpect(jsonPath("$.balances.Asha").value(5000))
				.andExpect(jsonPath("$.balances.Ravi").value(5000))
				.andExpect(jsonPath("$.balances.Eve").value(-10000))
				.andExpect(jsonPath("$.payments", hasSize(2)));
	}

	@Test
	void eitherPersonCanDeleteAPaymentBetweenThem() throws Exception {
		payBack("Asha", "Ravi", "Ravi", 100).andExpect(status().isBadRequest());
		payBack("Eve", "Ravi", "Asha", 100).andExpect(status().isNotFound());
		payBack("Asha", "Ravi", "Asha", 100).andExpect(status().isCreated());
		store.join(goa.id(), "Eve");
		String url = "/api/groups/" + goa.id() + "/expenses/" + store.expenses(goa.id()).getFirst().id();
		app.perform(delete(url).with(user("Eve")).with(csrf())).andExpect(status().isForbidden());
		app.perform(delete(url).with(user("Asha")).with(csrf())).andExpect(status().isNoContent());
	}

	private ResultActions join(String sender, long expenseId) throws Exception {
		return app.perform(post("/api/groups/" + goa.id() + "/expenses/" + expenseId + "/join")
				.with(user(sender)).with(csrf()));
	}

	private ResultActions payBack(String sender, String from, String to, long paise) throws Exception {
		return app.perform(post("/api/groups/" + goa.id() + "/payments").with(user(sender)).with(csrf())
				.contentType("application/json").content("""
						{"from": "%s", "to": "%s", "amountPaise": %d}
						""".formatted(from, to, paise)));
	}

	private ResultActions signUp(String username, String password) throws Exception {
		return app.perform(post("/api/signup").with(csrf()).contentType("application/json")
				.content("{\"username\": \"%s\", \"password\": \"%s\"}".formatted(username, password)));
	}

	private ResultActions addExpense(String sender, long paise, String paidBy, String people) throws Exception {
		return app.perform(post("/api/groups/" + goa.id() + "/expenses").with(user(sender)).with(csrf())
				.contentType("application/json").content("""
						{"description": "Dinner", "amountPaise": %d, "paidBy": "%s", "splitBetween": [%s]}
						""".formatted(paise, paidBy, people)));
	}

}
