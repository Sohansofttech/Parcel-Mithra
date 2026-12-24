# Contributing to PARCEL MITHRA

Thank you for contributing to **PARCEL MITHRA** — Smart Logistics & Delivery Platform (*Move Smarter. Deliver Better.*).

## Ground Rules

1. **Java 21 + Spring Boot is the only backend.** Do not add Node.js/Express backend code.
2. **Never commit secrets or `.env` files.** Keep `.env.example` updated whenever a new environment variable is introduced.
3. **Never run migrations against shared or production Supabase databases automatically.** All schema changes go through versioned SQL files under `database/migrations/` and require explicit review and approval.
4. **No business logic in controllers.** Controllers validate input, delegate to services, and wrap responses in `ApiResponse<T>`.
5. **Follow module boundaries.** Keep backend code grouped by domain (`auth`, `customer`, `driver`, `vehicle`, `booking`, `pricing`, `tracking`, `payment`, `notification`, `admin`) and frontend code grouped under `src/modules/`.
6. **Honest placeholders.** Never stub fake payments, fake tracking coordinates, or fake booking persistence pretending to be production logic.

## Branch & Commit Conventions

- Branch names: `feat/<scope>`, `fix/<scope>`, `docs/<scope>`, `chore/<scope>`
- Conventional Commits: `feat(booking): add fare estimate validation`, `docs(api): document driver availability endpoint`

## Local Verification Before Opening a PR

Frontend:
```bash
cd frontend/web-app
npm install
npm run build
```

Backend:
```bash
cd backend/logistics-api
mvn clean test
```
