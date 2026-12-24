# PARCEL MITHRA API Contracts (`v1`)

Base URL: `http://localhost:8080/api/v1`

## Response Envelope

All endpoints return:

```json
{
  "success": true,
  "message": "Service is healthy",
  "data": {},
  "errors": null,
  "timestamp": "2026-12-24T05:30:00Z",
  "correlationId": "uuid"
}
```

## Implemented in Foundation Phase

| Method | Endpoint | Auth | Status | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/v1/health` | Public | **Implemented** | Returns API liveness, version, active profiles, and honest DB/JWT readiness (`NOT_CONFIGURED`, `CONNECTED`, or `UNAVAILABLE`). |

OpenAPI / Swagger UI (available in non-prod profiles): `/swagger-ui.html` and `/v3/api-docs`.

## Planned Endpoints (NOT Yet Implemented)

> Do not call these endpoints expecting live data until their corresponding module phase is delivered.

### Authentication
- `POST /api/v1/auth/register` — Register profile linked to Supabase Auth user
- `POST /api/v1/auth/login` — Exchange/verify session token contract
- `POST /api/v1/auth/logout` — Revoke/audit sign-out

### Customer (`CUSTOMER` or `SUPER_ADMIN`)
- `GET /api/v1/customers/me` — Get authenticated customer profile
- `PUT /api/v1/customers/me` — Update customer profile / GST details

### Driver (`DRIVER` or `SUPER_ADMIN`)
- `GET /api/v1/drivers/me` — Get authenticated driver profile & KYC state
- `PUT /api/v1/drivers/availability` — Toggle `OFFLINE` / `ONLINE` availability

### Vehicles
- `GET /api/v1/vehicles` — List eligible vehicle categories or driver vehicles
- `POST /api/v1/vehicles` — Register a vehicle (owner or admin)

### Bookings
- `POST /api/v1/bookings/estimate` — Calculate fare estimate using `fare_rules` + validated distance
- `POST /api/v1/bookings` — Create booking with `idempotency_key`
- `GET /api/v1/bookings` — List bookings scoped to authenticated user/role
- `GET /api/v1/bookings/{id}` — Retrieve booking details (ownership enforced)

### Admin (`SUPER_ADMIN` only)
- `GET /api/v1/admin/dashboard` — Operational summary metrics
- `GET /api/v1/admin/bookings` — Filterable bookings oversight list
- `GET /api/v1/admin/drivers` — Driver KYC queue and active fleet list
