# Debtnote

Expense splitting for groups of friends. Make a group, share its invite link, add expenses, see who owes whom, and settle up with the fewest payments.

Built with Java 25, Spring Boot, PostgreSQL, React and Docker.

## Run it with Docker

`docker compose up --build`, then open http://localhost:8080. This includes its own database.

## Run it for development

You need Java 25, Node and a PostgreSQL database.

1. Copy `backend/.env.example` to `backend/.env` and fill in your database details. The tables are created on first start.
2. Start the backend: `cd backend && ./mvnw spring-boot:run`
3. In another terminal, start the page: `cd frontend && npm install && npm run dev`
4. Open http://localhost:5173

## Test it

`cd backend && ./mvnw test`. The tests start their own temporary PostgreSQL.
