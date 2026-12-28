# PARCEL MITHRA API Contracts (`v1`)

Base URL: `http://localhost:8080/api/v1`

## Standard Response Envelope

```json
{
  "success": true,
  "message": "OK",
  "data": {},
  "errors": null,
  "timestamp": "2026-12-24T07:30:00Z",
  "correlationId": "uuid"
}
```

## Implemented Endpoints

### Public
| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/v1/health` | Liveness, version, active profiles, and honest DB/JWT readiness. |

### Super Admin (`ROLE_SUPER_ADMIN` required)
Returns `401` if unauthenticated, `403` if wrong role, and `503 DATABASE_NOT_CONFIGURED` when running without Supabase PostgreSQL.

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/v1/admin/dashboard` | Real aggregated KPI metrics. |
| `GET` | `/api/v1/admin/customers` | Paginated customers (`search`, `status`, `page`, `size`). |
| `GET` | `/api/v1/admin/customers/{id}` | Customer profile + recent bookings. |
| `PATCH` | `/api/v1/admin/customers/{id}/status` | Audited status update (`ACTIVE`/`SUSPENDED`/`DEACTIVATED`). |
| `GET` | `/api/v1/admin/drivers` | Paginated drivers (`search`, `kycStatus`, `availability`, `page`, `size`). |
| `GET` | `/api/v1/admin/drivers/{id}` | Driver profile, documents, and recent trips. |
| `GET` | `/api/v1/admin/vehicles` | Paginated vehicles (`search`, `category`, `page`, `size`). |
| `GET` | `/api/v1/admin/bookings` | Paginated bookings (`search`, `status`, `page`, `size`). |
| `GET` | `/api/v1/admin/bookings/{id}` | Booking detail, stops, fare breakdown, and status history. |
| `GET` | `/api/v1/admin/kyc` | Paginated KYC document queue (`status`, `page`, `size`). |
| `POST` | `/api/v1/admin/kyc/{id}/approve` | Approve KYC document and write audit log. |
| `POST` | `/api/v1/admin/kyc/{id}/reject` | Reject KYC document (mandatory reason, min 5 chars) + audit log. |
| `GET` | `/api/v1/admin/service-zones` | List configured service zones. |
| `GET` | `/api/v1/admin/vehicle-categories` | List vehicle categories. |
| `GET` | `/api/v1/admin/support` | Paginated support tickets. |
| `GET` | `/api/v1/admin/disputes` | Paginated disputes. |
| `GET` | `/api/v1/admin/notifications` | Scoped admin notifications (`unreadOnly`, `page`, `size`). |
| `PATCH` | `/api/v1/admin/notifications/{id}/read` | Mark notification read. |
| `GET` | `/api/v1/admin/audit-logs` | Paginated immutable admin audit logs. |
| `GET` | `/api/v1/admin/settings` | Read-only `system_settings`. |

## Planned Endpoints (Other Team Members)
- **Member 4 (Identity/Customer/Driver/Fleet)**: `/auth/*`, `/customers/me`, `/drivers/me`, `/drivers/availability`, `/vehicles`.
- **Member 5 (Booking/Pricing/Dispatch/Tracking)**: `/bookings/estimate`, `/bookings`, `/bookings/{id}`, dispatch & tracking APIs.
- **Member 6 (Payments/Integrations)**: `/payments/orders`, `/payments/verify`, `/payments/webhooks/razorpay`.
