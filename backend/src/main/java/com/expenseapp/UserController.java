package com.expenseapp;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

// Signing up. Logging in and out is handled by Spring Security, see SecurityConfig.
@RestController
public class UserController {

	record SignUp(String username, String password) {
	}

	private final JdbcClient db;
	private final PasswordEncoder passwords;

	public UserController(JdbcClient db, PasswordEncoder passwords) {
		this.db = db;
		this.passwords = passwords;
	}

	@PostMapping("/api/signup")
	@ResponseStatus(HttpStatus.CREATED)
	public void signUp(@RequestBody SignUp form) {
		if (form.username() == null || !form.username().matches("[A-Za-z0-9_]{3,20}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"A username needs 3 to 20 letters, numbers or underscores.");
		}
		// The hashing method, bcrypt, accepts at most 72 bytes.
		if (form.password() == null || form.password().length() < 8
				|| form.password().getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A password needs 8 to 72 characters.");
		}
		try {
			db.sql("insert into users (username, password_hash) values (?, ?)")
					.params(form.username(), passwords.encode(form.password())).update();
		} catch (DuplicateKeyException e) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is taken.");
		}
	}

	// Principal is the logged-in user.
	@GetMapping("/api/me")
	public Map<String, String> me(Principal user) {
		return Map.of("username", user.getName());
	}

}
