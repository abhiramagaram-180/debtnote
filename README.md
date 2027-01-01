# Debtnote

Expense splitting for groups of friends. Make a group, share its invite link, add expenses, and see who owes whom.

Built with Java 25, Spring Boot, PostgreSQL and React.

## Run it

You need Java 25, Node and a PostgreSQL database.

1. Copy `backend/.env.example` to `backend/.env` and fill in your database details. The tables are created on first start.
2. Start the backend: `cd backend && ./mvnw spring-boot:run`
3. In another terminal, start the page: `cd frontend && npm install && npm run dev`
4. Open http://localhost:5173
