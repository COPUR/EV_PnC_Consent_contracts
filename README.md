# EV_PnC_Consent_contracts

Single source of every interface: OpenAPI, AsyncAPI, JSON Schema; generated SDKs; consumer-driven contract tests.

Part of the **EV Owners Roaming Consent** project: a central, neutral consent registry and decision point for EV owners' roaming data (which hub may receive which data, for which purpose, under which KVKK safeguard). Repo family plan: `repo-plan/consent/README.md` in the project files.

## Scope

- OpenAPI: grant API, decision API (PDP), DPO API, rights API
- AsyncAPI: RoamingGrantActive, RoamingGrantRevoked, SafeguardChanged
- JSON Schema: consent receipt (ISO/IEC TS 27560 fields), decision, audit record
- Generated clients: Kotlin (fail-closed PDP client with cache), TypeScript, Swift
- Pact-style contract tests consumed by EV_PNC_ocpi-emsp and EV_PNC_roaming-hubs

## Requirements

RC-GATE-001, RC-GATE-003, RC-REV-001, RC-REC-001 (see `EV_PnC_Consent_docs`, specs from `roaming-consent/spec.md`)

## Tech stack

OpenAPI 3.1, AsyncAPI 3, JSON Schema, Gradle publishing

## Infrastructure (BOM)

-

## Scaling

Versioned with semver; breaking change = new major, two majors live

## Ownership

Tech lead · Visibility: public · Wave 1: now (Phase 0–1, Nov 2026 – Feb 2027)

## Status

Workstream 1 contracts implemented (`RC-GATE-001`, `RC-GATE-003`, `RC-REV-001`, `RC-REC-001`). Generated SDKs (Kotlin, TypeScript, Swift) and Pact-style consumer-driven contract suites are planned for subsequent workstreams.

### Implemented contracts

- [`openapi/consent-v1.yaml`](openapi/consent-v1.yaml): OpenAPI 3.1.0 specification covering Grant API (`/v1/grants`, `/v1/grants/{grantId}`, `/v1/grants/{grantId}/revoke`, `/v1/grants/{grantId}/receipt`), Decision PDP API (`/v1/decisions/evaluate`), DPO Safeguards API (`/v1/safeguards`, `/v1/safeguards/{safeguardId}`), and Data-Subject Rights API (`/v1/rights-requests`, `/v1/rights-requests/{requestId}`) with strict RFC 9457 problem details (`ProblemDetails`), mandatory `X-Tenant-Id` and `Idempotency-Key` headers, and OAuth2 / JWT / mTLS security schemes.
- [`asyncapi/roaming-consent-events-v1.yaml`](asyncapi/roaming-consent-events-v1.yaml): AsyncAPI 3.0.0 specification defining `RoamingGrantActive`, `RoamingGrantRevoked`, `SafeguardChanged`, `NoticePublished`, `RightsRequestChanged`, `RevocationPropagationStatusChanged`, `GrantEventLogged`, and `DecisionLogged` events on Kafka topics `ev.consent.grant-changed.v1`, `ev.consent.safeguard-changed.v1`, `ev.consent.notice-published.v1`, `ev.consent.rights-request-changed.v1`, `ev.consent.revocation-propagation.v1`, `ev.consent.grant-event-logged.v1`, and `ev.consent.decision-logged.v1` with Kafka topic/message bindings, CloudEvents header envelope (`ce_id`, `ce_specversion`, `ce_type`, `ce_source`, `ce_time`, `ce_subject`, `traceparent`, `correlationid`, `dataclass`, `tenant_id`), and JSON envelope schemas.
- [`schemas/consent-receipt.schema.json`](schemas/consent-receipt.schema.json): JSON Schema Draft 2020-12 for ISO/IEC TS 27560:2023 consent receipts with JWS signature metadata.
- [`schemas/decision.schema.json`](schemas/decision.schema.json): JSON Schema Draft 2020-12 for fail-closed `PERMIT` / `DENY` PDP decisions, reason codes, and TTL bounds.
- [`schemas/audit-record.schema.json`](schemas/audit-record.schema.json): JSON Schema Draft 2020-12 for tamper-evident SHA-256 hash-chained audit records with WORM anchor metadata.
- [`scripts/validate-contracts.py`](scripts/validate-contracts.py) and [`tests/test_contracts.py`](tests/test_contracts.py): Zero-dependency Python 3 stdlib validator and unit test suite verifying OpenAPI/AsyncAPI/JSON Schema integrity, cross-contract alignment, hash-chain verification, and positive/negative payload samples.

### Validation

Run the full contract test suite (Python 3 stdlib only, zero external dependencies):

```bash
python3 -m unittest discover -s tests -v
```

You can also run the standalone contract validator directly:

```bash
python3 scripts/validate-contracts.py
```

## License

Apache-2.0 (proposed)
