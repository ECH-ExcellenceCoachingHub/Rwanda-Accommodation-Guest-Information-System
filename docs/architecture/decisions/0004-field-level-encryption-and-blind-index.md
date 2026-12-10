# ADR 0004 — Field-level encryption and blind indexes for guest identifiers

**Status:** accepted (2026-12-07)

**Context.** Identity document numbers and contact details are the most sensitive guest data.
Disk or backup encryption does not protect them from anyone who can query the database or reads a
dump. Duplicate detection still needs exact-match lookups on the document number.

**Decision.**

* The application encrypts document numbers, phone numbers and emails with AES-256-GCM
  (`PersonalDataProtector`). Each value is bound to its table, column and row id as additional
  authenticated data, so ciphertext copied elsewhere fails to decrypt. The stored form carries a key
  id (`k1:…`); several keys can be configured for rotation, and records are re-encrypted with the
  active key when they are next written.
* Exact-match lookup uses a blind index: HMAC-SHA-256 under a separate key over
  `type|country|normalized number`. Unlike a plain hash, it cannot be reversed by enumerating the
  (small, structured) space of national ID numbers without the key.
* Keys come only from the environment (secrets manager / KMS in deployment); the application
  refuses to start if a key is missing, not 256 bits, or reused for both purposes. Tests generate
  random keys per run; no key material is in the repository.
* Only the last four characters are stored in clear, for masked display. APIs never return full
  document numbers.

**Consequences.** Losing the encryption key makes encrypted data unrecoverable: key backup and
escrow belong to the KMS design (D-06). Rotating the blind-index key requires recomputing every
index (a planned maintenance job). Names and dates of birth are not encrypted (assumption A-09)
and rely on access control and audit.
