# EV_PnC_Consent_contracts

Single source of every interface for EV Owners Roaming Consent: OpenAPI 3.1.0, AsyncAPI 3.0.0, Apache Avro (`BACKWARD_TRANSITIVE`), Pact V4, and JSON Schema Draft 2020-12 contracts with Java 26 consumer-driven validators (`RC-01`).

## 1. Point of View and value pitch

- **Point of view:** Owned by the `CON Consent` squad as the canonical **Published Language** between consent authority services (`EV_PnC_Consent_registry`, `EV_PnC_Consent_decision`) and every roaming consumer (`EV_PNC_ocpi-emsp`, `EV_PNC_hub-gateway`, Plug&Charge pool sync, WORM audit).
- **Business value:** Prevents silent consent bypasses, schema drift, and KVKK cross-border compliance regressions across squads by locking fail-closed PDP decisions, tamper-evident receipts, and 15-minute revocation SLAs into machine-validated contracts before runtime code ships.
- **Product value:** Gives producer and consumer engineering teams a single verified source of OpenAPI 3.1 REST endpoints, AsyncAPI/Avro event envelopes, Java 26 generated event DTOs, Pact V4 consumer contract fixtures, RFC 9457 error shapes, and ISO/IEC TS 27560 receipt schemas with deterministic Java 26 CI compatibility gates (`ADR-0010`, `ADR-0021`).

## 2. Exposed services and contracts

> **Automation notice:** `EV_PnC_Consent_contracts` is the designated `PLT-76` two-repo contracts pilot repository; automated manifest drift validation (`PLT-71` / `PLT-75`) and shard synchronization to `COPUR/Api-Souq-Plus` (`PLT-76`) are pending rollout. The table below reflects the verified contracts on `main`.

| Service | Interface (REST / event / MCP) | Version | Exposure (public / partner / internal) | Spec (Swagger / OpenAPI / AsyncAPI / MCP) | ASP catalog |
|---|---|---|---|---|---|
| `consent-registry-api` (Grants, Receipts, PDP Decisions, Safeguards, Rights, Notices, Propagation) | REST (OpenAPI 3.1.0) | `1.0.0` | partner / internal | [`openapi/consent-v1.yaml`](openapi/consent-v1.yaml) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (static pilot note — automated shard pending `PLT-76`) |
| `roaming-consent-events` (`ev.consent.grant-changed.v1`, `ev.consent.safeguard-changed.v1`, `ev.consent.notice-published.v1`, `ev.consent.rights-request-changed.v1`, `ev.consent.revocation-propagation.v1`, `ev.consent.grant-event-logged.v1`, `ev.consent.decision-logged.v1`, `ev.consent.guest-adhoc-changed.v1`, `ev.consent.eudi-pid-changed.v1`, `ev.consent.data-act-share-changed.v1`) | event (AsyncAPI 3.0.0) | `1.0.0` | internal | [`asyncapi/roaming-consent-events-v1.yaml`](asyncapi/roaming-consent-events-v1.yaml) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (static pilot note — automated shard pending `PLT-76`) |
| `consent-avro-events` (`ConsentGrantChangedV1`, `ConsentGrantEventLoggedV1`, `ConsentDecisionLoggedV1`, `GuestAdHocChangedV1`, `EudiPidChangedV1`, `DataActShareChangedV1`) | event (Apache Avro, `BACKWARD_TRANSITIVE`) | `1.0.0` | internal | [`avro/ev.consent.grant-changed.v1.avsc`](avro/ev.consent.grant-changed.v1.avsc), [`avro/ev.consent.grant-event-logged.v1.avsc`](avro/ev.consent.grant-event-logged.v1.avsc), [`avro/ev.consent.decision-logged.v1.avsc`](avro/ev.consent.decision-logged.v1.avsc), [`avro/ev.consent.guest-adhoc-changed.v1.avsc`](avro/ev.consent.guest-adhoc-changed.v1.avsc), [`avro/ev.consent.eudi-pid-changed.v1.avsc`](avro/ev.consent.eudi-pid-changed.v1.avsc), [`avro/ev.consent.data-act-share-changed.v1.avsc`](avro/ev.consent.data-act-share-changed.v1.avsc), [`avro/apicurio-registry-manifest.json`](avro/apicurio-registry-manifest.json) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (pending `PLT-76`) |
| `consent-json-schemas` (`ConsentReceipt`, `Decision`, `AuditRecord`) | schema (JSON Schema Draft 2020-12) | `1.0.0` | partner / internal | [`schemas/consent-receipt.schema.json`](schemas/consent-receipt.schema.json), [`schemas/decision.schema.json`](schemas/decision.schema.json), [`schemas/audit-record.schema.json`](schemas/audit-record.schema.json) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (pending `PLT-76`) |
| `consent-pact-contracts` (`ocpi-emsp` & `hub-gateway` Pact V4 fixtures) | contract (Pact V4) | `1.0.0` | partner / internal | [`pacts/`](pacts/) | `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json` (pending `PLT-76`) |

## 3. ASP registration (Api-Souq-Plus)

- **Manifest:** open — see `PLT-70` (`EV_PnC_Consent_contracts` is a `PLT-76` two-repo pilot target; manifest filename `api-manifest.yaml` vs `.api-manifest.yaml` and Draft 2020-12 schema pending `PLT-70`).
- **Last registered:** static placeholder — `![ASP](https://img.shields.io/badge/ASP-pilot--pending--PLT--76-lightgrey)` `1.0.0` at `de3297d` (static inventory entry in `COPUR/Api-Souq-Plus` `catalog/products/ev-pnc-consent.json`; automated badge/version updates activate with `PLT-76`).
- **How it stays current:** on every push to `main` and on every **release tag**, a GitHub App scoped to the `COPUR/Api-Souq-Plus` registry repo (no cross-repo write PATs) opens or updates an idempotent per-service shard PR under `sources/<owner>/<repo>/` (OpenAPI 3.x stored as 3.1; AsyncAPI/Avro validated for `BACKWARD_TRANSITIVE` compatibility per `PLT-71`) and updates the README badge and last-registered version/SHA in that registry or release PR.

## 4. Architecture Vision (BDAT)

- **Vision last reviewed:** `2026-12-12 Europe/Istanbul` — Business: `CON-35` BDAT review; Data: `data-architect` reviewed `CON-23` / `CON-24` / `CON-35`; Application: `CON-23` / `CON-24` landed on `main`; Technology & CI/CD: workflows pinned to `d7c0ab4a` (`#10`). Next review due on `PLT-76` pilot completion / Wave 2 TypeScript & Swift SDK generation.
- **ADRs and diagrams:** [`EV_PnC_Consent_docs` ADR-0001](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/adr/0001-central-neutral-consent-authority.md), [`ADR-0002`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/adr/0002-cqrs-fail-closed-pdp.md), [`ADR-0003`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/adr/0003-worm-signed-receipts-and-revocation-sla.md), [`consent-boundary-review.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/architecture/consent-boundary-review.md), [`consent-c4-containers.puml`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/architecture/diagrams/consent-c4-containers.puml), [`revocation-sequence.puml`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/architecture/diagrams/revocation-sequence.puml); [`EV_PNC_docs` ADR-0010](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0010-event-contracts-and-topic-conventions.md), [`ADR-0012`](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0012-runtime-and-frameworks.md), [`ADR-0013`](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0013-personal-data-on-the-log.md), [`ADR-0021`](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/adr/0021-zero-python-enterprise-stack-guardrail.md).

```mermaid
flowchart LR
    CONTRACTS["EV_PnC_Consent_contracts (Published Language)"] --> REG["EV_PnC_Consent_registry (Open Host Producer)"]
    CONTRACTS --> PDP["EV_PnC_Consent_decision (Fail-Closed PDP)"]
    CONTRACTS --> CONSUMERS["EV_PNC_ocpi-emsp & EV_PNC_hub-gateway (Consumers)"]
    CONTRACTS --> ASP["COPUR/Api-Souq-Plus (PLT-76 Catalog Pilot)"]
```

### 4.1 Business (owner: business-architect)

- **Current state:** Serves as the canonical Published Language (`DOM-10`, `RC-01`) defining the 15-path OpenAPI 3.1 Consent API (`openapi/consent-v1.yaml`), 10 AsyncAPI 3.0 event channels (`asyncapi/roaming-consent-events-v1.yaml`, including EV-J1/J3/J4 `eudi-pid-changed`, `guest-adhoc-changed`, `data-act-share-changed`, and optional `mandateid` CloudEvents header), 6 Avro schemas with Apicurio manifest & deterministic Java bindings (`CON-23`, `CON-36`, `CON-39`), 3 JSON Schemas, and Pact V4 consumer fixtures (`CON-24`), aligned with the domain brief and KVKK matrix in `EV_PnC_Consent_docs`.
- **Target vision:** Full `5 / 5` Consent domain certification paired with `EV_PnC_Consent_docs`, serving as the `PLT-76` reference contracts pilot feeding `COPUR/Api-Souq-Plus` across every roaming and Plug&Charge integration.
- **Gaps:** Needs `PLT-76` ASP manifest/CI sync pilot (`CON-35` / `PLT-76`) and remaining `CON-35` Consent family repo reviews (`EV_PnC_Consent_docs`, `_registry`, `_decision`, `_testkit`, `_infra`).

### 4.2 Data (owner: data-architect)

- **Current state:** Enforces `ADR-0013` pseudonymity (`drv_*`, `veh_*`, `public` vs `pseudonymous` data classification) across all schemas, `RFC8785_JCS` + JWS receipt structure (`consent-receipt.schema.json`), SHA-256 hash-chained WORM audit records (`audit-record.schema.json`), `BACKWARD_TRANSITIVE` Avro schemas (`avro/*.avsc`) validated by `AvroCompatibilityValidator`, Apicurio registry compatibility checks (`ApicurioCompatibilityChecker` + `avro/apicurio-registry-manifest.json`), and deterministic Java 26 DTO records (`AvroJava26Codegen`).
- **Target vision:** Live Apicurio Schema Registry compatibility enforcement against staging on all 7 `ev.consent.*` topics (`ADR-0010`) with zero PII drift across compacted state topics and 30-day delete audit topics.
- **Gaps:** Live `APICURIO_REGISTRY_URL` staging CI wiring (`TODO.md`) and `.avsc` schemas for the remaining 4 `ev.consent.*` notification/propagation topics remain open.

### 4.3 Application (owner: application-architect)

- **Current state:** Pure contract-and-validator library/CLI (`ContractValidator`, `AvroCompatibilityValidator`, `ApicurioCompatibilityChecker`, `AvroJava26Codegen`, `PactContractValidator`, `ValidateContractsCli`) validating structural invariants (`X-Tenant-Id`, `Idempotency-Key`, strict RFC 9457 `ProblemDetails`, CloudEvents headers, fail-closed decision rules), Avro DTO codegen freshness (`events/v1/`), and Pact V4 fixtures (`pacts/`) with JUnit 5 suites (`ContractAndAvroValidatorTest`, `AvroCodegenAndApicurioTest`, `PactContractValidatorTest`, `WalkingSkeletonSmokeTest`).
- **Target vision:** Multi-language contract SDK publishing (Java 26, TypeScript, Swift — zero Kotlin per `ADR-0012`) and bidirectional schema/manifest drift checks (`PLT-71`, `PLT-76`).
- **Gaps:** TypeScript and Swift SDK generators and `api-manifest.yaml` pilot generation (`PLT-70` / `PLT-76`) remain open.

### 4.4 Technology (owner: technology-architect; cicd-devsecops for the pipeline)

- **Current state:** Java 25 LTS build & CI (`validate contracts (Java 25)`, `options.release.set(25)` in `build.gradle`, configurable `vars.CI_RUNNER_LABELS` runner), Gradle `9.8.2`, Jackson `2.19.2` (`jackson-databind`, `jackson-dataformat-yaml`), Apache Avro `1.12.0`, JUnit `5.12.2`, Checkstyle `10.26.1` (`maxWarnings = 0`), JaCoCo `0.8.16` (`>= 85%` line coverage), `-Xlint:all -Werror`, zero Python (`ADR-0021`), and SHA-pinned workflows (`ci.yml`, `auditor.yml`, `review.yml` pinned to `EV_PNC_infra-modules@d7c0ab4a`, `forbid-python: true`, `ci-approver`, `RC-[0-9]+` PR title enforcement).
- **Target vision:** Automated `PLT-71` / `PLT-76` CI gate verifying README sections 2–3 against the service manifest, pushing idempotent shard updates to `COPUR/Api-Souq-Plus` via scoped GitHub App, and checking staging Apicurio schema evolution in CI.
- **Gaps:** `PLT-70` manifest file, `PLT-71` / `PLT-76` ASP sync workflow integration, and live staging Apicurio endpoint (`TODO.md`) are open.

## 5. Domain position, rules, KPIs and compliance

- **Domain position:** `Consent` / `Consent contracts` / `Published Language (OpenAPI, AsyncAPI, Avro & JSON Schema)` (core Consent domain, target depth `5` — see `DOM-10` and `EV_PnC_Consent_docs` [`consent-boundary-review.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/architecture/consent-boundary-review.md)). Neighbours: `EV_PnC_Consent_registry` & `EV_PnC_Consent_decision` (Open Host Service producers), `EV_PNC_ocpi-emsp` & `EV_PNC_hub-gateway` (downstream Customer-Supplier consumers), `EV_PnC_Consent_docs` (single-source domain brief, ADRs, STRIDE threat model, and KVKK matrix).
- **Key business rules:**
  1. `RC-GATE-001` / `RC-GATE-002` / `RC-GATE-003`: Fail-closed PDP behavior (`DENY` on missing, expired, revoked, or unverifiable grant/safeguard; requested categories must be a strict subset of consented categories; TTL bounded `<= 900` s).
  2. `RC-REV-001` / `RC-REV-002` / `RC-REV-003`: Immediate consent revocation increments grant `version >= 2` and emits `RoamingGrantRevoked` within the 15-minute downstream token-invalidation SLA.
  3. `RC-REC-001` (`RC-RCP-001`): Signed ISO/IEC TS 27560:2023 consent receipts with `RFC8785_JCS` canonicalization and HSM/KMS JWS metadata (`additionalProperties: false`).
  4. `RC-GRT-005` / `ADR-0010`: Single writer (`consent-registry`) on `ev.consent.*` compacted topics keyed by `grantId`/`safeguardId`, CloudEvents Kafka headers, and `BACKWARD_TRANSITIVE` Avro schema compatibility.
  5. `ADR-0013` / Pseudonymity Invariant: Only `pseudonymous` (`drv_*`, `veh_*`) or `public` classifications are allowed on contracts and Kafka events; raw PII (VIN, plate, TCKN, phone, email) is rejected by schemas and validators.
  6. `StrictProblemDetails`: All error responses enforce RFC 9457 `application/problem+json` (`ProblemDetails`, `additionalProperties: false`), `X-Tenant-Id` tenant scoping, and `Idempotency-Key` on mutating endpoints.
- **KPIs:** runtime SLIs (`RC-REV-003` `>= 99%` revocation propagation `<= 15` min, `RC-NFR-001` PDP `p95 <= 50` ms at `2,000 decisions/s`) are measured in `EV_PnC_Consent_registry` and `EV_PnC_Consent_decision`; this contracts repository tracks `100%` OpenAPI/AsyncAPI/JSON Schema/Avro/Pact validator pass rate, Checkstyle `maxWarnings = 0`, and `>= 85%` JaCoCo line coverage in CI.
- **Regulatory notes:** Contracts encode Turkish **KVKK** (Law No. 6698 Art. 5 explicit consent, Art. 9 cross-border transfer safeguards, Art. 11 data-subject rights), **GDPR** cross-border transparency, and **ISO/IEC TS 27560:2023** consent receipts; linked governance artifacts in `EV_PnC_Consent_docs`: [`kvkk-legal-basis-matrix.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/compliance/kvkk-legal-basis-matrix.md), [`tr-05-governance-signoff-record.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/compliance/tr-05-governance-signoff-record.md), and [`stride-threat-model.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/security/stride-threat-model.md).
  - **Open counsel / compliance questions (not invented):** Formal DPO/Counsel sign-off on KVKK Art. 9 Standard Contractual Clause filing timelines, e-Devlet MCS (`vehicle.ownership.verify`) regulatory scope, and statutory 10-year WORM audit retention interpretation (`RC-NFR-002`) remain tracked in `EV_PnC_Consent_docs/compliance/tr-05-governance-signoff-record.md` and `DEC`/`SEC`.
- **Requirements:** [`BACKLOG.md`](BACKLOG.md), [`TODO.md`](TODO.md), [`EV_PnC_Consent_docs` `specs/roaming-consent-spec.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/specs/roaming-consent-spec.md) (`RC-01`, `RC-GATE-001..003`, `RC-REV-001..003`, `RC-REC-001`, `RC-NFR-002`), Kaneo `CON-23`, `CON-24`, `CON-35`, `DOM-10`, `PRD-23`, `PLT-76`.
- **Business-depth rating:** `4` (`CON-23` Avro DTOs/Apicurio checks and `CON-24` Pact V4 fixtures landed on `main`; target `5` pending `PLT-76` ASP manifest pilot and remaining Consent family repos) — last reviewed `2026-12-12 Europe/Istanbul`. Next pass due on `PLT-76` pilot completion.

---

## Ownership, Tech Stack & Implemented Contracts

- **Owning squad:** `CON Consent` squad (Kaneo board `CON`, MCP port `7102`, Tech lead maintainer) · Visibility: `public` · Wave 1 (Nov 2026 – Feb 2027).
- **Tech stack:** OpenAPI `3.1.0`, AsyncAPI `3.0.0`, JSON Schema Draft `2020-12`, Apache Avro `1.12.0` (`BACKWARD_TRANSITIVE`), Pact V4, Java `26`, Gradle `9.8.2`, Jackson `2.19.2`, Checkstyle `10.26.1` (`maxWarnings = 0`), JaCoCo `0.8.16` (`>= 85%` line coverage), `ADR-0021` zero-Python compliant.
- **Implemented contracts:**
  - [`openapi/consent-v1.yaml`](openapi/consent-v1.yaml): Grant, Decision (PDP), Safeguards, Rights Requests, Notices, and Revocation Propagation APIs with RFC 9457 `ProblemDetails`.
  - [`asyncapi/roaming-consent-events-v1.yaml`](asyncapi/roaming-consent-events-v1.yaml): 7 Kafka topics (`ev.consent.*`) with CloudEvents headers (`ce_id`, `ce_specversion`, `ce_type`, `ce_source`, `ce_time`, `ce_subject`, `traceparent`, `correlationid`, `dataclass`, `tenant_id`).
  - [`avro/ev.consent.grant-changed.v1.avsc`](avro/ev.consent.grant-changed.v1.avsc), [`avro/ev.consent.grant-event-logged.v1.avsc`](avro/ev.consent.grant-event-logged.v1.avsc), [`avro/ev.consent.decision-logged.v1.avsc`](avro/ev.consent.decision-logged.v1.avsc), and [`avro/apicurio-registry-manifest.json`](avro/apicurio-registry-manifest.json): Apache Avro record schemas and Apicurio `BACKWARD_TRANSITIVE` ccompat v7 registry manifest (`ADR-0010`).
  - [`schemas/consent-receipt.schema.json`](schemas/consent-receipt.schema.json), [`schemas/decision.schema.json`](schemas/decision.schema.json), [`schemas/audit-record.schema.json`](schemas/audit-record.schema.json): JSON Schema Draft 2020-12 schemas.
  - [`pacts/`](pacts/): Pact V4 consumer-driven contract fixtures for `EV_PNC_ocpi-emsp` and `EV_PNC_hub-gateway` against `EV_PnC_Consent_decision` and `EV_PnC_Consent_registry`.
  - [`src/main/java/com/evpnc/consent/events/v1/`](src/main/java/com/evpnc/consent/events/v1/): Deterministic Java 26 DTO records and enums (`ConsentGrantChangedV1`, `ConsentGrantEventLoggedV1`, `ConsentDecisionLoggedV1`, `GrantStatus`, `DecisionVerdict`) generated by `AvroJava26Codegen`.
  - `src/main/java/com/evpnc/consent/contracts/` & `src/test/java/com/evpnc/consent/contracts/`: Java 26 validators (`ContractValidator`, `AvroCompatibilityValidator`, `ApicurioCompatibilityChecker`, `AvroJava26Codegen`, `PactContractValidator`, `ValidateContractsCli`, and JUnit 5 suites).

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
