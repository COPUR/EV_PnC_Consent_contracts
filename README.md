# EV_PnC_Consent_contracts

Single source of every interface for EV Owners Roaming Consent: OpenAPI 3.1.0, AsyncAPI 3.0.0, Apache Avro (`BACKWARD_TRANSITIVE`), and JSON Schema Draft 2020-12 contracts with Java 26 consumer-driven validators.

## 1. Point of View and value pitch

- **Point of view:** Owned by the `CON Consent` squad as the canonical **Published Language** between consent authority services (`EV_PnC_Consent_registry`, `EV_PnC_Consent_decision`) and every roaming consumer (`EV_PNC_ocpi-emsp`, `EV_PNC_hub-gateway`, `plugcharge`, WORM audit).
- **Business value:** Prevents silent consent bypasses, schema drift, and KVKK cross-border compliance regressions across squads by locking fail-closed PDP decisions, tamper-evident receipts, and 15-minute revocation SLAs into machine-validated contracts before runtime code ships.
- **Product value:** Gives producer and consumer engineering teams a single verified source of OpenAPI REST endpoints, AsyncAPI/Avro event envelopes, RFC 9457 error shapes, and ISO/IEC TS 27560 receipt schemas with deterministic Java 26 CI compatibility gates (`ADR-0010`, `ADR-0021`).

## 2. Exposed services and contracts

> **Automation notice:** `EV_PnC_Consent_contracts` is the designated `PLT-76` contracts pilot repository; automated manifest validation (`PLT-71`) and shard synchronization to `COPUR/Api-Souq-Plus` (`PLT-76`) are pending rollout. The table below maps the committed contract artifacts on `main`.

| Service | Interface (REST / event / MCP) | Version | Exposure (public / partner / internal) | Spec (Swagger / OpenAPI / AsyncAPI / MCP) | ASP catalog |
|---|---|---|---|---|---|
| `consent-registry-api` (Grants, Receipts, PDP Decisions, Safeguards, Rights, Notices, Propagation) | REST (OpenAPI 3.1.0) | `1.0.0` | partner / internal | [`openapi/consent-v1.yaml`](openapi/consent-v1.yaml) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (static pilot note — automated shard pending `PLT-76`) |
| `roaming-consent-events` (`ev.consent.grant-changed.v1`, `ev.consent.safeguard-changed.v1`, `ev.consent.notice-published.v1`, `ev.consent.rights-request-changed.v1`, `ev.consent.revocation-propagation.v1`, `ev.consent.grant-event-logged.v1`, `ev.consent.decision-logged.v1`) | event (AsyncAPI 3.0.0) | `1.0.0` | internal | [`asyncapi/roaming-consent-events-v1.yaml`](asyncapi/roaming-consent-events-v1.yaml) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (static pilot note — automated shard pending `PLT-76`) |
| `consent-avro-events` (`ConsentGrantChangedV1`, `ConsentGrantEventLoggedV1`, `ConsentDecisionLoggedV1`) | event (Apache Avro, `BACKWARD_TRANSITIVE`) | `1.0.0` | internal | [`avro/ev.consent.grant-changed.v1.avsc`](avro/ev.consent.grant-changed.v1.avsc), [`avro/ev.consent.grant-event-logged.v1.avsc`](avro/ev.consent.grant-event-logged.v1.avsc), [`avro/ev.consent.decision-logged.v1.avsc`](avro/ev.consent.decision-logged.v1.avsc) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (pending `PLT-76`) |
| `consent-json-schemas` (`ConsentReceipt`, `Decision`, `AuditRecord`) | schema (JSON Schema Draft 2020-12) | `1.0.0` | partner / internal | [`schemas/consent-receipt.schema.json`](schemas/consent-receipt.schema.json), [`schemas/decision.schema.json`](schemas/decision.schema.json), [`schemas/audit-record.schema.json`](schemas/audit-record.schema.json) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (pending `PLT-76`) |

## 3. ASP registration (Api-Souq-Plus)

- **Manifest:** open — see `PLT-70` (`EV_PnC_Consent_contracts` is a `PLT-76` two-repo pilot target; manifest path `api-manifest.yaml` vs `.api-manifest.yaml` and Draft 2020-12 schema pending `PLT-70`).
- **Last registered:** static placeholder — automated ASP registration not yet active (`PLT-71` / `PLT-76` pilot pending); static inventory entry present in `COPUR/Api-Souq-Plus` (`catalog/products/ev-pnc-consent.json`, scan @ `de3297d`).
- **How it stays current:** on every push to `main` and on every **release tag**, a GitHub App scoped to the `COPUR/Api-Souq-Plus` registry repo (no cross-repo write PATs) opens or updates an idempotent per-service shard PR under `sources/<owner>/<repo>/` (OpenAPI 3.x stored as 3.1; AsyncAPI/Avro validated for `BACKWARD_TRANSITIVE` compatibility per `PLT-71`) and updates the README badge and last-registered version/SHA in that registry or release PR.

## 4. Domain position, rules, KPIs and compliance

- **Domain position:** `Consent` / `Consent contracts` / `Published Language (OpenAPI, AsyncAPI, Avro & JSON Schema)` (`supporting` domain per `DOM-10` and `EV_PnC_Consent_docs` [`architecture/consent-boundary-review.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/architecture/consent-boundary-review.md)). Neighbours: `EV_PnC_Consent_registry` & `EV_PnC_Consent_decision` (Open Host Service producers), `EV_PNC_ocpi-emsp` & `EV_PNC_hub-gateway` (downstream customer-supplier consumers), `EV_PnC_Consent_docs` (upstream specs, ADRs, STRIDE threat model, and KVKK matrix).
- **Key business rules:**
  1. `RC-GATE-001` / `RC-GATE-002` / `RC-GATE-003`: Fail-closed PDP behavior (`DENY` on missing, expired, revoked, or unverifiable grant/safeguard; requested categories must be a strict subset of consented categories; TTL bounded `<= 900` s).
  2. `RC-REV-001` / `RC-REV-002` / `RC-REV-003`: Immediate consent revocation increments grant `version >= 2` and emits `RoamingGrantRevoked` within the 15-minute downstream token-invalidation SLA.
  3. `RC-REC-001` (`RC-RCP-001`): Signed ISO/IEC TS 27560:2023 consent receipts with `RFC8785_JCS` canonicalization and HSM/KMS JWS metadata (`additionalProperties: false`).
  4. `RC-GRT-005` / `ADR-0010`: Single writer (`consent-registry`) on `ev.consent.*` compacted topics keyed by `grantId`/`safeguardId`, CloudEvents Kafka headers, and `BACKWARD_TRANSITIVE` Avro schema compatibility.
  5. `ADR-0013` / Pseudonymity Invariant: Only `pseudonymous` (`drv_*`, `veh_*`) or `public` classifications are allowed on contracts/events; raw PII (VIN, plate, TCKN, phone, email) is rejected by schemas and validators.
  6. `StrictProblemDetails`: All error responses enforce RFC 9457 `application/problem+json` (`ProblemDetails`, `additionalProperties: false`), `X-Tenant-Id` tenant scoping, and `Idempotency-Key` on mutating endpoints.
- **KPIs:** runtime SLIs (`RC-REV-003` >= 99% propagation <= 15 min, `RC-NFR-001` PDP `p95 <= 50 ms` at `2,000 decisions/s`) are measured in `EV_PnC_Consent_registry` and `EV_PnC_Consent_decision`; this contracts repository tracks 100% OpenAPI/AsyncAPI/JSON Schema/Avro validator pass rate, Checkstyle `maxWarnings = 0`, and `>= 85%` JaCoCo line coverage in CI.
- **Regulatory notes:** Contracts encode Turkish **KVKK** (Law No. 6698 Art. 5 explicit consent, Art. 9 cross-border transfer safeguards, Art. 11 data-subject rights), **GDPR** cross-border transparency, and **ISO/IEC TS 27560:2023** consent receipts; linked governance artifacts in `EV_PnC_Consent_docs`: [`compliance/kvkk-legal-basis-matrix.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/compliance/kvkk-legal-basis-matrix.md), [`compliance/tr-05-governance-signoff-record.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/compliance/tr-05-governance-signoff-record.md), [`security/stride-threat-model.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/security/stride-threat-model.md), and ADRs [`0001`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/adr/0001-central-neutral-consent-authority.md)–[`0003`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/adr/0003-worm-signed-receipts-and-revocation-sla.md).
- **Requirements:** [`BACKLOG.md`](BACKLOG.md), [`TODO.md`](TODO.md), [`EV_PnC_Consent_docs` `specs/roaming-consent-spec.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/specs/roaming-consent-spec.md) (`RC-01`, `RC-GATE-001..003`, `RC-REV-001..003`, `RC-REC-001`, `RC-NFR-002`), Kaneo `CON-35`, `DOM-10`, `PRD-23`.
- **Business-depth rating:** `3` (contracts-first pack; awaiting `PLT-76` ASP manifest pilot and Wave 2 consumer-driven contract suites `CON-5` / `CON-6`) — last reviewed `2026-12-04 Europe/Istanbul` by `CON Consent squad` (pending `business-architect` review on `CON-35`). Next pass due on `PLT-76` pilot completion / Wave 2 SDK generation.

---

## Scope

- OpenAPI 3.1.0: Grant API, Decision API (PDP), DPO Safeguards API, Data-Subject Rights API, Notices API, Revocation Propagation API
- AsyncAPI 3.0.0: `RoamingGrantActive`, `RoamingGrantRevoked`, `SafeguardChanged`, `NoticePublished`, `RightsRequestChanged`, `RevocationPropagationStatusChanged`, `GrantEventLogged`, `DecisionLogged`
- Apache Avro (`avro/*.avsc`): `ev.consent.grant-changed.v1`, `ev.consent.grant-event-logged.v1`, `ev.consent.decision-logged.v1` (`ADR-0010` Apicurio `BACKWARD_TRANSITIVE` compatibility)
- JSON Schema Draft 2020-12: consent receipt (ISO/IEC TS 27560 fields), decision, hash-chained audit record
- Planned Wave 2 generated clients: **Java 26**, TypeScript, Swift (zero Kotlin per `ADR-0012 rev 0.4`)
- Consumer-driven contract alignment with `EV_PNC_ocpi-emsp` and `EV_PNC_hub-gateway`

## Tech stack

OpenAPI 3.1.0, AsyncAPI 3.0.0, JSON Schema Draft 2020-12, Apache Avro (`BACKWARD_TRANSITIVE`), Java 26 + Gradle `9.8.2` + Checkstyle (`maxWarnings = 0`) + JaCoCo (`>= 85%` line coverage) validators using Jackson and Apache Avro (`ADR-0021` Zero-Python compliant).

## Scaling

Versioned with semver; breaking change = new major / `.v2` topic dual-schema window (`ADR-0010`).

## Ownership

- **Owning squad:** `CON Consent` squad (Kaneo board `CON`, MCP port `7102`, Tech lead maintainer)
- **Visibility:** public · Wave 1 (Phase 0–1, Nov 2026 – Feb 2027)

## Status

Wave 1 contracts, Avro `BACKWARD_TRANSITIVE` schemas, and Java 26 contract/compatibility validators implemented (`RC-01`, `RC-GATE-001`, `RC-GATE-003`, `RC-REV-001`, `RC-REC-001`). Generated SDKs (Java 26, TypeScript, Swift — zero Kotlin per `ADR-0012 rev 0.4`) and Pact-style consumer-driven contract suites are planned for Wave 2 (`CON-5`, `CON-6`).

### Implemented contracts

- [`openapi/consent-v1.yaml`](openapi/consent-v1.yaml): OpenAPI 3.1.0 specification covering Grant API (`/v1/grants`, `/v1/grants/{grantId}`, `/v1/grants/{grantId}/revoke`, `/v1/grants/{grantId}/receipt`), Decision PDP API (`/v1/decisions/evaluate`), DPO Safeguards API (`/v1/safeguards`, `/v1/safeguards/{safeguardId}`), Data-Subject Rights API (`/v1/rights-requests`, `/v1/rights-requests/{requestId}`, `/v1/rights-requests/{requestId}/resolve`), Notices API (`/v1/notices`, `/v1/notices/{noticeId}`), and Revocation Propagation API (`/v1/propagation/tasks`, `/v1/propagation/dispatch`, `/v1/propagation/tasks/{taskId}/ack`) with strict RFC 9457 problem details (`ProblemDetails`), mandatory `X-Tenant-Id` and `Idempotency-Key` headers, and OAuth2 / JWT / mTLS security schemes.
- [`asyncapi/roaming-consent-events-v1.yaml`](asyncapi/roaming-consent-events-v1.yaml): AsyncAPI 3.0.0 specification defining `RoamingGrantActive`, `RoamingGrantRevoked`, `SafeguardChanged`, `NoticePublished`, `RightsRequestChanged`, `RevocationPropagationStatusChanged`, `GrantEventLogged`, and `DecisionLogged` events on Kafka topics `ev.consent.grant-changed.v1`, `ev.consent.safeguard-changed.v1`, `ev.consent.notice-published.v1`, `ev.consent.rights-request-changed.v1`, `ev.consent.revocation-propagation.v1`, `ev.consent.grant-event-logged.v1`, and `ev.consent.decision-logged.v1` with Kafka topic/message bindings, CloudEvents header envelope (`ce_id`, `ce_specversion`, `ce_type`, `ce_source`, `ce_time`, `ce_subject`, `traceparent`, `correlationid`, `dataclass`, `tenant_id`), and JSON envelope schemas.
- [`avro/ev.consent.grant-changed.v1.avsc`](avro/ev.consent.grant-changed.v1.avsc), [`avro/ev.consent.grant-event-logged.v1.avsc`](avro/ev.consent.grant-event-logged.v1.avsc), [`avro/ev.consent.decision-logged.v1.avsc`](avro/ev.consent.decision-logged.v1.avsc), and [`avro/apicurio-registry-manifest.json`](avro/apicurio-registry-manifest.json): Apache Avro record schemas and Apicurio `BACKWARD_TRANSITIVE` ccompat v7 registry manifest (`ADR-0010`).
- [`schemas/consent-receipt.schema.json`](schemas/consent-receipt.schema.json): JSON Schema Draft 2020-12 for ISO/IEC TS 27560:2023 consent receipts with JWS signature metadata.
- [`schemas/decision.schema.json`](schemas/decision.schema.json): JSON Schema Draft 2020-12 for fail-closed `PERMIT` / `DENY` PDP decisions, reason codes, and TTL bounds.
- [`schemas/audit-record.schema.json`](schemas/audit-record.schema.json): JSON Schema Draft 2020-12 for tamper-evident SHA-256 hash-chained audit records with WORM anchor metadata.
- [`pacts/`](pacts/): Pact V4 consumer-driven contract fixtures for `EV_PNC_ocpi-emsp` and `EV_PNC_hub-gateway` against `EV_PnC_Consent_decision` (`/v1/decisions/evaluate` HTTP `PERMIT`, fail-closed `DENY`, RFC 9457 `ProblemDetails`) and `EV_PnC_Consent_registry` (`RoamingGrantActive`, `RoamingGrantRevoked`, `SafeguardChanged` CloudEvents/Kafka & Avro projections).
- [`src/main/java/com/evpnc/consent/events/v1/`](src/main/java/com/evpnc/consent/events/v1/): Deterministic Java 26 DTO records and enums (`ConsentGrantChangedV1`, `ConsentGrantEventLoggedV1`, `ConsentDecisionLoggedV1`, `GrantStatus`, `DecisionVerdict`) generated by `AvroJava26Codegen`.
- `src/main/java/com/evpnc/consent/contracts/` & `src/test/java/com/evpnc/consent/contracts/`: Java 26 contract, Apache Avro `BACKWARD_TRANSITIVE`, Apicurio Schema Registry compatibility (`ApicurioCompatibilityChecker`, optional `APICURIO_REGISTRY_URL` env hook), Java 26 codegen freshness (`AvroJava26Codegen`), and Pact V4 consumer-driven validators (`ContractValidator`, `AvroCompatibilityValidator`, `PactContractValidator`, `ValidateContractsCli`, and JUnit 5 tests).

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
