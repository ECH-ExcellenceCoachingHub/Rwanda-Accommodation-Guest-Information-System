-- SYNTHETIC DEVELOPMENT DATA - loaded only by the `local` profile (never in test/staging/prod).
-- All names are fictional and marked as test data. User subjects match the fixed IDs of the
-- synthetic users in deploy/compose/keycloak/realm-ragis.json.

INSERT INTO accommodation.businesses (id, tin, legal_name, trading_name, tin_verification_status, registry_source,
    registry_taxpayer_status, registry_checked_at, contact_email, contact_phone, created_at, created_by, updated_at,
    updated_by, version)
VALUES ('0190c000-0000-7000-8000-000000000001', '999000001', 'SYNTHETIC Hospitality Holdings Ltd (TEST DATA)',
        'Synthetic Stays', 'REGISTRY_MATCHED', 'MOCK_RRA_SYNTHETIC', 'ACTIVE', now(), 'contact@example.test',
        '+250700000001', now(), 'dev-seed', now(), 'dev-seed', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO accommodation.business_representatives (id, business_id, user_subject, active, granted_at, granted_by)
VALUES ('0190c000-0000-7000-8000-000000000101', '0190c000-0000-7000-8000-000000000001',
        '00000000-0000-4000-8000-000000000001', true, now(), 'dev-seed')
ON CONFLICT (id) DO NOTHING;

INSERT INTO accommodation.accommodation_facilities (id, facility_code, business_id, category_code, name, district_code,
    sector, street_address, latitude, longitude, declared_room_count, declared_bed_capacity, manager_name,
    manager_phone, manager_email, status, created_at, created_by, updated_at, updated_by, version)
VALUES ('0190c000-0000-7000-8000-000000000201', 'RGF-DEV0001', '0190c000-0000-7000-8000-000000000001', 'HOTEL',
        'Synthetic Test Hotel Kigali', '12', 'Kimihurura', 'KG 000 St (fictional)', -1.950000, 30.090000, 40, 70,
        'Test Manager', '+250700000002', 'manager@example.test', 'ACTIVE', now(), 'dev-seed', now(), 'dev-seed', 0),
       ('0190c000-0000-7000-8000-000000000202', 'RGF-DEV0002', '0190c000-0000-7000-8000-000000000001', 'LODGE',
        'Synthetic Test Lodge Musanze', '43', 'Muhoza', NULL, -1.500000, 29.630000, 12, 24,
        'Test Manager', '+250700000002', 'manager@example.test', 'PENDING_VERIFICATION', now(), 'dev-seed', now(),
        'dev-seed', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO accommodation.facility_licenses (id, facility_id, license_type, license_number, issuing_authority, issued_on,
    expires_on, verification_status, verification_note, verified_by, verified_at, submitted_by, submitted_at, version)
VALUES ('0190c000-0000-7000-8000-000000000301', '0190c000-0000-7000-8000-000000000201', 'OPERATING_LICENSE',
        'DEV-LIC-0001', 'Synthetic Licensing Authority (TEST)', current_date - 365, current_date + 365, 'VERIFIED',
        'Synthetic development record', 'dev-seed', now(), 'dev-seed', now(), 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO accommodation.facility_status_history (id, facility_id, from_status, to_status, reason, changed_by,
    changed_by_institution, changed_at)
VALUES ('0190c000-0000-7000-8000-000000000401', '0190c000-0000-7000-8000-000000000201', NULL, 'PENDING_VERIFICATION',
        'Facility registered (dev seed)', 'dev-seed', NULL, now()),
       ('0190c000-0000-7000-8000-000000000402', '0190c000-0000-7000-8000-000000000201', 'PENDING_VERIFICATION', 'ACTIVE',
        'Activated (dev seed)', 'dev-seed', 'RNP', now()),
       ('0190c000-0000-7000-8000-000000000403', '0190c000-0000-7000-8000-000000000202', NULL, 'PENDING_VERIFICATION',
        'Facility registered (dev seed)', 'dev-seed', NULL, now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO accommodation.facility_users (id, facility_id, user_subject, display_name, facility_role, active,
    granted_by, granted_at, version)
VALUES ('0190c000-0000-7000-8000-000000000501', '0190c000-0000-7000-8000-000000000201',
        '00000000-0000-4000-8000-000000000001', 'hotel.manager', 'FACILITY_MANAGER', true, 'dev-seed', now(), 0),
       ('0190c000-0000-7000-8000-000000000502', '0190c000-0000-7000-8000-000000000202',
        '00000000-0000-4000-8000-000000000001', 'hotel.manager', 'FACILITY_MANAGER', true, 'dev-seed', now(), 0),
       ('0190c000-0000-7000-8000-000000000503', '0190c000-0000-7000-8000-000000000201',
        '00000000-0000-4000-8000-000000000002', 'hotel.receptionist', 'RECEPTIONIST', true, 'dev-seed', now(), 0)
ON CONFLICT (id) DO NOTHING;
