# EV_PnC_Consent_contracts — Backlog

## Completed (Wave 1)
- [x] **CON-1 (`openapi/consent-v1.yaml`)**: OpenAPI 3.1.0 contract covering grants, receipts, PDP decisions, safeguards, notices, rights requests, and revocation propagation with RFC 9457 `ProblemDetails`.
- [x] **CON-2 (`asyncapi/roaming-consent-events-v1.yaml`)**: AsyncAPI 3.0.0 contract covering `ev.consent.grant-changed.v1`, `ev.consent.grant-event-logged.v1`, `ev.consent.decision-logged.v1`, `ev.consent.safeguard-changed.v1`, `ev.consent.notice-published.v1`, `ev.consent.rights-request-changed.v1`, and `ev.consent.revocation-propagation.v1` with CloudEvents headers (`ADR-0010`) and pseudonymous/public classification (`ADR-0013`).
- [x] **CON-3 (`schemas/*.schema.json`)**: JSON Schema Draft 2020-12 contracts for ISO/IEC TS 27560 consent receipts, fail-closed PDP decisions, and SHA-256 hash-chained audit records.
- [x] **CON-4 (`scripts/validate-contracts.py`, `tests/test_contracts.py`, `.github/workflows/ci.yml`)**: Zero-dependency stdlib validator, unit test suite, and SHA-pinned CI workflow.

## Next Waves (Wave 2–3)
- [x] **CON-5 (Apicurio Avro Codegen)**: Generate Java 26 DTOs/Avro bindings (`com.evpnc.consent.events.v1.*`) with `AvroJava26Codegen` and enforce Apicurio Schema Registry compatibility (`avro/apicurio-registry-manifest.json`, `ApicurioCompatibilityChecker`, optional `APICURIO_REGISTRY_URL` ccompat v7 CI gate).
- [x] **CON-6 (Consumer-Driven Contract Fixtures)**: Publish Pact V4 consumer-driven contract verification fixtures under `pacts/` for `EV_PNC_ocpi-emsp` and `EV_PNC_hub-gateway` backed by `PactContractValidator`.
