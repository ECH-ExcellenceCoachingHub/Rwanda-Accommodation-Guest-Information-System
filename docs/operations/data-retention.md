# Data Retention (draft — subject to legal review under Law No. 058/2021)

No retention period has been approved yet. Until it is, **no data is deleted** by the application.

| Data | Proposed handling | Status |
|---|---|---|
| Audit logs, security events | Append-only. Archived by an approved DBA procedure (monthly partitions detached to WORM object storage), never by row deletion. | Procedure to be written |
| Guest identity data (`identity.guests`, `facility_guests`, `identity_verifications`) | Retention period to be defined by the institutions; deletion/anonymisation job (own database role, audited) to be implemented once approved. The application role has no DELETE grant. | Pending legal decision |
| Facility registry | Kept for the life of the facility plus a period to be defined; never silently deleted. | Pending |
| Integration logs | Operational; proposed 13 months. | Pending |
