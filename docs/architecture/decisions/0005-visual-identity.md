# ADR 0005: Visual identity and design system

Status: Accepted (pending institutional brand approval) · Date: 2026-12-10

## Context

RAGIS needs a professional identity that reads as a Government of Rwanda service without
impersonating any institution. The Government of Rwanda websites guideline published by RISA
(<https://guidelines.risa.gov.rw/books/government-of-rwanda-websites-guideline>) defines the
typeface, colour families and logo proportions for government web services.

## Decision

**Typeface.** Inter for all text, as the RISA guideline recommends (it supports Kinyarwanda). It is
bundled from npm (`@fontsource-variable/inter`) and served from the application's own origin: no font
CDN at runtime, no internet access needed at build time, and the content security policy stays strict.

**Colour.** RISA assigns Primary Blue to the main government website, Primary Green to institutions
and Gold as secondary. RAGIS is an institutional system, so it uses the green family as primary, gold as
an accent and flag blue for information states. Tokens are derived from the national colours
(blue `#00A1DE`, yellow `#FAD201`, green `#20603D`) and tuned for WCAG AA contrast:

| Token | Value | Use |
|---|---|---|
| `brand-700` | `#20603D` | Primary actions, active navigation, logo tile |
| `brand-50` / `brand-800` | `#EEF7F1` / `#194D31` | Selected states |
| `gold-400` | `#FAD201` | Accents (sun disc, avatar ring, stat rule), never text on white |
| `sky-brand-500` | `#00A1DE` | Information alerts |
| `ink-900` / `ink-700` / `ink-500` | `#0F1B2D` / `#2D3748` / `#4A5568` | Display text / body / labels |

A 4 px rule in the flag's 2:1:1 proportion (blue, yellow, green) tops every page.

**Logo.** An original mark: a roofline and doorway (accommodation) under a gold sun disc on a green
tile, with a rule in the national colours. It does **not** reproduce the national emblem, the flag's
sun, or any RNP/RRA logo; using those requires official authorisation. The lockup follows the RISA
rules: symbol-to-text gap 1/3 of the symbol height, wordmark 1/2 of the symbol height, letter spacing
-2 %, clear space 1/3 of the symbol height. Files: `frontend/public/brand/` (symbol, logo, inverse logo),
`frontend/src/app/icon.svg` (favicon), `frontend/src/components/brand/Logo.tsx` (inline component).

**Layout.** White header with logo, portal badge and user block; card-style sidebar navigation with
line icons; content cards with soft shadows; a shared footer stating that the build uses synthetic data.
The public landing page uses the green-to-blue gradient that RISA reserves for hero and footer areas.

## Consequences

* The identity can be replaced by an officially approved one by swapping the brand files and tokens.
* The Keycloak sign-in page still uses Keycloak's default theme; a matching login theme is follow-up work.
* Exact RISA hex values and type scale sit in the guideline's attachments, which were not available as
  text; the values above are derived from the national colours and should be checked against them.
