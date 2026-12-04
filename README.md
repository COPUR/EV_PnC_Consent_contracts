# EV_PnC_Consent_contracts

Single source of every interface: OpenAPI, AsyncAPI, JSON Schema, and Apache Avro event schemas (`BACKWARD_TRANSITIVE`); consumer-driven contract validation.

Part of the **EV Owners Roaming Consent** project: a central, neutral consent registry and decision point for EV owners' roaming data (which hub may receive which data, for which purpose, under which KVKK safeguard). See `EV_PnC_Consent_docs` (`architecture/repo-plan.md`).

## Scope

- OpenAPI 3.1.0: Grant API, Decision API (PDP), DPO Safeguards API, Data-Subject Rights API
- AsyncAPI 3.0.0: `RoamingGrantActive`, `RoamingGrantRevoked`, `SafeguardChanged`, `NoticePublished`, `RightsRequestChanged`, `RevocationPropagationStatusChanged`, `GrantEventLogged`, `DecisionLogged`
- Apache Avro (`avro/*.avsc`): `ev.consent.grant-changed.v1`, `ev.consent.grant-event-logged.v1`, `ev.consent.decision-logged.v1` (`ADR-0010` Apicurio `BACKWARD_TRANSITIVE` compatibility)
- JSON Schema Draft 2020-12: consent receipt (ISO/IEC TS 27560 fields), decision, hash-chained audit record
- Planned Wave 2 generated clients: **Java 26**, TypeScript, Swift (zero Kotlin per `ADR-0012 rev 0.4`)
- Consumer-driven contract alignment with `EV_PNC_ocpi-emsp` and `EV_PNC_hub-gateway`

## Requirements

- `RC-01`: Walking-skeleton repository baseline and CI/CD traceability (`CON-2`; matches `review.yml` `RC-[0-9]+` PR title check for walking-skeleton and infrastructure-aligned contract PRs)
- `RC-GATE-001`, `RC-GATE-003`, `RC-REV-001`, `RC-REC-001` (see `EV_PnC_Consent_docs/specs/roaming-consent-spec.md`)

## Tech stack

OpenAPI 3.1.0, AsyncAPI 3.0.0, JSON Schema Draft 2020-12, Apache Avro (`BACKWARD_TRANSITIVE`), Java 26 + Gradle 9.8.2 + Checkstyle (`maxWarnings = 0`) + JaCoCo (`>= 85%` line coverage) validators using Jackson and Apache Avro (`ADR-0021` Zero-Python compliant)

## Scaling

Versioned with semver; breaking change = new major / `.v2` topic dual-schema window (`ADR-0010`)

## Ownership

- **Owning squad:** `CON Consent` squad (Kaneo board `CON`, MCP port `7102`, Tech lead maintainer)
- **Visibility:** public · Wave 1 (Phase 0–1, Nov 2026 – Feb 2027)

## Status

Wave 1 contracts, Avro `BACKWARD_TRANSITIVE` schemas, and stdlib contract/compatibility validators implemented (`RC-GATE-001`, `RC-GATE-003`, `RC-REV-001`, `RC-REC-001`). Generated SDKs (Java 26, TypeScript, Swift — zero Kotlin per `ADR-0012 rev 0.4`) and Pact-style consumer-driven contract suites are planned for Wave 2 (`CON-5`, `CON-6`).

### Implemented contracts

- [`openapi/consent-v1.yaml`](openapi/consent-v1.yaml): OpenAPI 3.1.0 specification covering Grant API (`/v1/grants`, `/v1/grants/{grantId}`, `/v1/grants/{grantId}/revoke`, `/v1/grants/{grantId}/receipt`), Decision PDP API (`/v1/decisions/evaluate`), DPO Safeguards API (`/v1/safeguards`, `/v1/safeguards/{safeguardId}`), and Data-Subject Rights API (`/v1/rights-requests`, `/v1/rights-requests/{requestId}`) with strict RFC 9457 problem details (`ProblemDetails`), mandatory `X-Tenant-Id` and `Idempotency-Key` headers, and OAuth2 / JWT / mTLS security schemes.
- [`asyncapi/roaming-consent-events-v1.yaml`](asyncapi/roaming-consent-events-v1.yaml): AsyncAPI 3.0.0 specification defining `RoamingGrantActive`, `RoamingGrantRevoked`, `SafeguardChanged`, `NoticePublished`, `RightsRequestChanged`, `RevocationPropagationStatusChanged`, `GrantEventLogged`, and `DecisionLogged` events on Kafka topics `ev.consent.grant-changed.v1`, `ev.consent.safeguard-changed.v1`, `ev.consent.notice-published.v1`, `ev.consent.rights-request-changed.v1`, `ev.consent.revocation-propagation.v1`, `ev.consent.grant-event-logged.v1`, and `ev.consent.decision-logged.v1` with Kafka topic/message bindings, CloudEvents header envelope (`ce_id`, `ce_specversion`, `ce_type`, `ce_source`, `ce_time`, `ce_subject`, `traceparent`, `correlationid`, `dataclass`, `tenant_id`), and JSON envelope schemas.
- [`avro/ev.consent.grant-changed.v1.avsc`](avro/ev.consent.grant-changed.v1.avsc), [`avro/ev.consent.grant-event-logged.v1.avsc`](avro/ev.consent.grant-event-logged.v1.avsc), and [`avro/ev.consent.decision-logged.v1.avsc`](avro/ev.consent.decision-logged.v1.avsc): Apache Avro record schemas enforcing nullable union defaults for Apicurio `BACKWARD_TRANSITIVE` schema evolution (`ADR-0010`).
- [`schemas/consent-receipt.schema.json`](schemas/consent-receipt.schema.json): JSON Schema Draft 2020-12 for ISO/IEC TS 27560:2023 consent receipts with JWS signature metadata.
- [`schemas/decision.schema.json`](schemas/decision.schema.json): JSON Schema Draft 2020-12 for fail-closed `PERMIT` / `DENY` PDP decisions, reason codes, and TTL bounds.
- [`schemas/audit-record.schema.json`](schemas/audit-record.schema.json): JSON Schema Draft 2020-12 for tamper-evident SHA-256 hash-chained audit records with WORM anchor metadata.
- `src/main/java/com/evpnc/consent/contracts/` & `src/test/java/com/evpnc/consent/contracts/`: Java 26 contract and Apache Avro `BACKWARD_TRANSITIVE` compatibility validators (`ContractValidator`, `AvroCompatibilityValidator`, `ValidateContractsCli`, and JUnit 5 tests).

## How to run

Run the contract validator CLI across OpenAPI 3.1.0, AsyncAPI 3.0.0, JSON Schema Draft 2020-12, and Apache Avro (`BACKWARD_TRANSITIVE`) schemas:

```bash
./gradlew run --no-daemon
```

## How to test

Run the full Gradle verification suite (JUnit 5 unit + E2E walking-skeleton smoke tests, Checkstyle `maxWarnings = 0`, and JaCoCo line-coverage verification) and secrets scan:

```bash
./gradlew clean check --no-daemon
gitleaks detect --source . --no-git --config .gitleaks.toml
```

## License

Apache-2.0
