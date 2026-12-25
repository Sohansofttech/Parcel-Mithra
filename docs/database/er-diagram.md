# PARCEL MITHRA — Database ER Diagram & Relationships

Target: **Supabase PostgreSQL 17** (`nhhfccgxdngwkgklyfhh`, `ap-south-1`).

```mermaid
erDiagram
    auth_users ||--|| profiles : "1:1"
    profiles ||--o{ user_roles : "has"
    profiles ||--o| customer_profiles : "optional"
    profiles ||--o| driver_profiles : "optional"
    profiles ||--o{ admin_audit_logs : "records"
    profiles ||--o{ notifications : "receives"
    profiles ||--o{ announcements : "creates"
    profiles ||--o{ support_tickets : "opens"

    customer_profiles ||--o{ customer_addresses : "saves"
    customer_profiles ||--o{ bookings : "places"
    customer_profiles ||--o{ price_quotes : "requests"
    customer_profiles ||--o{ payments : "pays"

    driver_profiles ||--o{ driver_documents : "uploads"
    driver_profiles ||--o{ driver_verifications : "audited_by"
    driver_profiles ||--o{ vehicles : "owns"
    driver_profiles ||--o{ driver_assignments : "receives"
    driver_profiles ||--o{ driver_earnings : "earns"
    driver_profiles ||--o{ bookings : "fulfills"

    customer_profiles ||--o{ reviews : "writes"
    driver_profiles ||--o{ reviews : "receives"
    bookings ||--o| reviews : "rated_by"
    bookings ||--o{ driver_earnings : "generates"

    vehicle_categories ||--o{ vehicles : "classifies"
    vehicle_categories ||--o{ service_zone_coverage : "enabled_in"
    vehicle_categories ||--o{ pricing_rules : "priced_by"
    vehicles ||--o{ vehicle_documents : "complies_with"

    service_zones ||--o{ service_zone_coverage : "covers"
    service_zones ||--o{ pricing_rules : "applies_to"
    service_zones ||--o{ bookings : "serves"

    bookings ||--o{ booking_stops : "has_stops"
    bookings ||--o{ booking_status_history : "transitions"
    bookings ||--o| fare_breakdowns : "priced_as"
    bookings ||--o{ driver_assignments : "dispatched_via"
    bookings ||--o{ dispatch_events : "logs"
    bookings ||--o{ trip_tracking_events : "tracks"
    bookings ||--o{ trip_locations : "samples"
    bookings ||--o{ payments : "settled_by"
    bookings ||--o{ disputes : "disputed_in"

    payments ||--o{ payment_refunds : "refunded_by"
    support_tickets ||--o{ support_messages : "contains"
```

## Key Design Decisions

- **Authoritative RBAC**: Roles live in `public.user_roles` (not client-editable `user_metadata`). `public.has_role()` runs `SECURITY DEFINER` with `SET search_path = public`.
- **Financial Precision**: All INR columns use `NUMERIC(12, 2)`. No raw card numbers or CVVs are stored — only Razorpay IDs and `signature_verified`.
- **Private Documents**: `driver_documents` and `vehicle_documents` store private Storage bucket paths, never public URLs.
- **Auditability**: Every KYC decision writes to both `driver_verifications` and `admin_audit_logs`; customer status updates write to `admin_audit_logs`.
- **Two-Wheeler-Only Fleet**: `vehicle_categories.code` is constrained via `CHECK` to `MOTORCYCLE`, `SCOOTER`, and `ELECTRIC_TWO_WHEELER`. Payload capacity (`vehicle_categories.max_payload_kg`, `vehicles.payload_capacity_kg`) and `bookings.estimated_weight_kg` are constrained to `> 0 AND <= 50.00 kg`.
- **No Uncontrolled Statuses**: Core lifecycle fields use PostgreSQL `ENUM`s or strict `CHECK` constraints.
