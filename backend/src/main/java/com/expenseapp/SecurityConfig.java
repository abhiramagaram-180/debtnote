package com.expenseapp;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

// Login rules. Spring Security checks every request against these before our code runs.
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain security(HttpSecurity http) throws Exception {
		return http
				.authorizeHttpRequests(requests -> requests
						.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
						.requestMatchers("/api/signup").permitAll()
						.requestMatchers("/api/**").authenticated()
						.anyRequest().permitAll())
				// The page sends a token with every change, so other websites cannot act for a logged-in user.
				.csrf(csrf -> csrf.spa())
				// Answer with status codes, because React shows the login form itself.
				.formLogin(login -> login
						.loginProcessingUrl("/api/login")
						.successHandler((request, response, user) -> response.setStatus(204))
						.failureHandler((request, response, error) -> response.setStatus(401)))
				.logout(logout -> logout
						.logoutUrl("/api/logout")
						.logoutSuccessHandler((request, response, user) -> response.setStatus(204)))
				.exceptionHandling(errors -> errors
						.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
				.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	// Tells Spring Security how to find a user when they log in.
	@Bean
	UserDetailsService users(JdbcClient db) {
		return typedName -> db.sql("select username, password_hash from users where lower(username) = lower(?)")
				.param(typedName.strip())
				.query((row, number) -> User.withUsername(row.getString("username"))
						.password(row.getString("password_hash")).build())
				.optional()
				.orElseThrow(() -> new UsernameNotFoundException("No such user"));
	}

}
