# Database Design

PostgreSQL 17 + PostGIS 3.7. Migrations: [backend/src/main/resources/db/migration](../../backend/src/main/resources/db/migration).

## Roles
| Role | Used by | Privileges |
|---|---|---|
| `ragis_owner` | Flyway (migrations only) | Owns schemas and tables |
| `ragis_app` | Application runtime | USAGE on schemas; per-table SELECT/INSERT/UPDATE; **no DELETE**; audit/history tables SELECT/INSERT only |

## Schemas
`identity`, `accommodation`, `hotel_ops`, `institutional`, `reporting`, `integration`, `security`, `audit`
(created in V1; tables are added per module).

## Implemented tables (V1–V10)

```mermaid
erDiagram
  provinces ||--o{ districts : contains
  businesses ||--o{ accommodation_facilities : owns
  businesses ||--o{ business_representatives : "represented by"
  facility_categories ||--o{ accommodation_facilities : classifies
  districts ||--o{ accommodation_facilities : locates
  accommodation_facilities ||--o{ facility_licenses : "licensed by"
  accommodation_facilities ||--o{ facility_status_history : "lifecycle"
  accommodation_facilities ||--o{ facility_users : "staffed by"

  businesses {
    uuid id PK
    varchar tin UK "9 digits"
    varchar legal_name
    varchar tin_verification_status
    varchar registry_source "provenance, e.g. MOCK_RRA_SYNTHETIC"
    bigint version
  }
  accommodation_facilities {
    uuid id PK
    varchar facility_code UK "RAGIS Facility ID"
    uuid business_id FK
    varchar category_code FK
    varchar district_code FK
    numeric latitude
    numeric longitude
    geography location "generated, GiST index"
    int declared_room_count
    varchar status
    bigint version
  }
  facility_licenses {
    uuid id PK
    uuid facility_id FK
    varchar license_number
    date issued_on
    date expires_on
    varchar verification_status
  }
  facility_status_history {
    uuid id PK
    uuid facility_id FK
    varchar from_status
    varchar to_status
    varchar reason
    timestamptz changed_at "append-only"
  }
  facility_users {
    uuid id PK
    uuid facility_id FK
    varchar user_subject "OIDC sub"
    varchar facility_role
    boolean active "partial unique when active"
  }
```

### Guest identity (V4, schema `identity`)

```mermaid
erDiagram
  guests ||--o{ facility_guests : "registered at"
  accommodation_facilities ||--o{ facility_guests : registers
  guests ||--o{ identity_verifications : "verified by"

  guests {
    uuid id PK
    varchar document_type
    varchar issuing_country "ISO alpha-3"
    text document_number_enc "AES-256-GCM, bound to row"
    varchar document_number_last4 "masked display only"
    varchar document_blind_index UK "HMAC-SHA-256, separate key"
    varchar given_names
    varchar surname
    date date_of_birth
    varchar nationality
    text phone_enc
    text email_enc
    varchar verification_status
    varchar verification_source "provenance, e.g. MOCK_NIDA_SYNTHETIC"
    bigint version
  }
  facility_guests {
    uuid id PK
    uuid facility_id FK
    uuid guest_id FK
    timestamptz first_linked_at
    timestamptz last_linked_at
  }
  identity_verifications {
    uuid id PK
    uuid guest_id FK
    varchar provider "NIDA, DGIE, NONE"
    varchar outcome
    varchar source
    timestamptz requested_at "append-only"
  }
```

Encryption keys never reach the database; see ADR 0004.

### Rooms and stays (V5, schema `hotel_ops`)

```mermaid
erDiagram
  accommodation_facilities ||--o{ room_categories : defines
  room_categories ||--o{ rooms : groups
  guests ||--o{ stays : "stays as"
  accommodation_facilities ||--o{ stays : hosts
  stays ||--|{ room_assignments : "occupies"
  rooms ||--o{ room_assignments : "assigned in"

  room_categories {
    uuid id PK
    uuid facility_id FK
    varchar name "unique per facility, case-insensitive"
    int max_occupancy "1-20"
  }
  rooms {
    uuid id PK
    uuid facility_id FK
    uuid category_id FK
    varchar room_number "unique per facility, case-insensitive"
    int max_occupancy
    varchar status "AVAILABLE, OUT_OF_SERVICE, RETIRED"
    bigint version
  }
  stays {
    uuid id PK
    uuid facility_id FK
    uuid guest_id FK
    varchar status "IN_HOUSE, CHECKED_OUT, VOIDED"
    varchar purpose
    timestamptz checked_in_at
    timestamptz check_in_recorded_at
    boolean late_entry
    date expected_check_out_date
    timestamptz checked_out_at
    tstzrange period "generated; EXCLUDE overlap per facility+guest unless VOIDED"
    varchar void_reason
    bigint version
  }
  room_assignments {
    uuid id PK
    uuid stay_id FK
    uuid room_id FK
    timestamptz started_at
    timestamptz ended_at
    varchar change_reason
    boolean voided
    tstzrange period "generated; EXCLUDE overlap per stay unless voided"
  }
```

V6 adds `hotel_ops.stay_corrections` (append-only: previous and new check-in/check-out times,
reason, manager, time) and `updated_at`/`updated_by` on `room_categories`.

The `btree_gist` exclusion constraints make overlapping stays of the same guest at a facility, and
overlapping room assignments within a stay, impossible even under concurrent requests. Room
capacity is enforced in the application under a pessimistic lock on the room row. Check-in and
check-out are kept as columns of `stays` (who and when, plus the time it was recorded) rather than
separate event tables; every change is also in the audit log.

Cross-cutting (V2): `audit.audit_logs` (append-only, identity `seq`, per-row SHA-256 `entry_hash`),
`security.security_events` (append-only), `integration.integration_logs` (subject stored as SHA-256 only).

### QR self-registration (V7, schema `identity`)

* `registration_links`: one ACTIVE link per facility (partial unique index); revoked links are kept.
* `registration_sessions`: 30-minute sessions opened by a scan; only the SHA-256 of the device secret is stored.
* `self_registrations`: reference (`RG-XXXXXXXX`), status PENDING / ACCEPTED / REJECTED / EXPIRED, the
  submitted details as one encrypted payload (`payload_enc`, AES-256-GCM bound to the row). A CHECK
  constraint requires the payload to be cleared once the submission is closed.

### Daily reporting (V8, schema `reporting`)

* `daily_reports`: one row per facility and day (unique constraint prevents duplicate submissions),
  status SUBMITTED / AMENDED, current revision, late flag.
* `daily_report_revisions`: the ten figures of every submission and amendment, with note or reason;
  append-only (trigger + no UPDATE grant).

### Information exchange (V9, schema `institutional`)

* `information_requests`: reference (`IR-YYYY-XXXXXX`), category, requester and jurisdiction, purpose,
  legal basis, subject (encrypted document number with blind index, or facility), period, review
  deadline, decision, validity and the approved facility scope. A CHECK forbids the requester deciding.
* `information_request_decisions` and `information_access_log`: append-only.

### Tax intelligence (V10, schema `tax_intel`)

* `reviews`: snapshot of derived, reported and declared figures for a business-month, status
  OPEN / PROPOSED / CLOSED, proposed and confirmed outcome; the confirmer must differ from the proposer;
  one active review per business-month.
* `review_notes`: append-only notes, proposals and decisions.

## Planned tables (per module)
`reporting`: daily_submissions, report_amendments ·
`security`: institutional configuration and access permissions · `notifications`.

## Conventions
UUIDv7 primary keys generated by the application; `timestamptz` in UTC; optimistic locking via
`version`; CHECK constraints for enumerations; no physical deletes of business history.
