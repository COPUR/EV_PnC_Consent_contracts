"""Contract and JSON Schema test suite for EV_PnC_Consent_contracts (Python 3 stdlib only)."""

from __future__ import annotations

import copy
import hashlib
import importlib.util
import json
import subprocess
import sys
import unittest
from pathlib import Path
from typing import Any


REPO_ROOT = Path(__file__).resolve().parent.parent
VALIDATOR_PATH = REPO_ROOT / "scripts" / "validate-contracts.py"


def _load_validator_module():
    spec = importlib.util.spec_from_file_location("validate_contracts", VALIDATOR_PATH)
    assert spec is not None and spec.loader is not None
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


vc = _load_validator_module()


def _sha256_hex(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def _valid_consent_receipt() -> dict[str, Any]:
    core_for_digest = {
        "grantId": "22222222-2222-4222-8222-222222222222",
        "receiptId": "11111111-1111-4111-8111-111111111111",
        "version": 1,
    }
    payload_digest = _sha256_hex(json.dumps(core_for_digest, sort_keys=True, separators=(",", ":")))
    return {
        "schemaVersion": "ISO/IEC TS 27560:2023",
        "receiptId": "11111111-1111-4111-8111-111111111111",
        "grantId": "22222222-2222-4222-8222-222222222222",
        "tenantId": "tr-evpnc-emsp-01",
        "version": 1,
        "status": "ACTIVE",
        "language": "tr",
        "jurisdiction": "TR-KVKK",
        "collectionMethod": "LAYERED_CONSENT_SCREEN",
        "consentTimestamp": "2026-11-17T10:00:00Z",
        "issuedAt": "2026-11-17T10:00:01Z",
        "expiresAt": "2027-11-17T10:00:00Z",
        "revokedAt": None,
        "piiPrincipal": {
            "driverRef": "drv_test_driver_alpha_001",
            "channel": "MOBILE_APP",
            "authenticationContext": "OIDC_LOA3",
        },
        "piiControllers": [
            {
                "controllerId": "emsp-tr-01",
                "controllerName": "EV PnC Roaming eMSP A.S.",
                "role": "DATA_CONTROLLER",
                "countryCode": "TR",
                "contactUri": "https://privacy.evpnc.example/dpo",
                "privacyPolicyUri": "https://privacy.evpnc.example/policy",
            },
            {
                "controllerId": "hubject-de",
                "controllerName": "Intercharge Roaming Hub GmbH",
                "role": "CROSS_BORDER_RECIPIENT",
                "countryCode": "DE",
                "contactUri": "https://privacy.hub.example/contact",
            },
        ],
        "services": [
            {
                "serviceId": "svc-roaming-consent",
                "serviceName": "Cross-Border EV Roaming Authorization",
                "purposes": [
                    {
                        "purposeId": "purp-token-sync",
                        "purposeCode": "ROAMING_TOKEN_SYNC",
                        "purposeDescription": "Synchronize pseudonymous contract token identifiers to enabled roaming hubs.",
                        "lawfulBasis": "EXPLICIT_CONSENT",
                        "consentType": "EXPLICIT",
                        "noticeId": "notice-roaming-v1",
                        "noticeVersion": "1.0.0",
                        "noticeHashSha256": _sha256_hex("notice-roaming-tr-v1.0.0"),
                        "dataCategories": ["TOKEN_UID", "EMAID_CONTRACT_REF"],
                        "processingLocations": ["TR", "DE"],
                        "retentionPeriodDays": 365,
                        "withdrawalUri": "https://consent.evpnc.example/v1/grants/22222222-2222-4222-8222-222222222222/revoke",
                    }
                ],
            }
        ],
        "safeguard": {
            "safeguardId": "33333333-3333-4333-8333-333333333333",
            "hubId": "hubject",
            "mechanism": "KVKK_STANDARD_CONTRACT",
            "destinationCountry": "DE",
            "boardNotificationRef": "KVKK-SCC-2026-0042",
            "boardNotificationDate": "2026-10-15",
        },
        "sensitivePiiCategoriesIncluded": False,
        "privacyNoticeUri": "https://notices.evpnc.example/roaming/1.0.0/tr",
        "jws": {
            "alg": "ES256",
            "kid": "kms-consent-signing-key-2026-v1",
            "typ": "consent-receipt+jws",
            "canonicalization": "RFC8785_JCS",
            "payloadDigestSha256": payload_digest,
            "protectedHeader": "cHJvdGVjdGVkLWhlYWRlci12MQ",
            "signature": "c2lnbmF0dXJlLXBsYWNlaG9sZGVyLWZvci1jb250cmFjdC10ZXN0aW5nLTAwMDE",
            "jwksUri": "https://keys.evpnc.example/.well-known/jwks.json",
            "signedAt": "2026-11-17T10:00:01Z",
        },
    }


def _valid_decision_permit() -> dict[str, Any]:
    return {
        "decisionId": "44444444-4444-4444-8444-444444444444",
        "tenantId": "tr-evpnc-emsp-01",
        "driverRef": "drv_test_driver_alpha_001",
        "hubId": "hubject",
        "purposeCode": "ROAMING_TOKEN_SYNC",
        "requestedDataCategories": ["TOKEN_UID", "EMAID_CONTRACT_REF"],
        "outcome": "PERMIT",
        "reasonCode": "GRANT_AND_SAFEGUARD_VALID",
        "reasonDetail": "Active roaming grant and valid KVKK standard contract safeguard verified.",
        "ttlSeconds": 60,
        "failClosed": False,
        "evaluatedAt": "2026-11-17T10:05:00Z",
        "expiresAt": "2026-11-17T10:06:00Z",
        "grantId": "22222222-2222-4222-8222-222222222222",
        "safeguardId": "33333333-3333-4333-8333-333333333333",
        "policyVersion": "v1.0.0",
        "correlationId": "corr-pdp-eval-0001",
    }


def _valid_decision_deny() -> dict[str, Any]:
    return {
        "decisionId": "55555555-5555-4555-8555-555555555555",
        "tenantId": "tr-evpnc-emsp-01",
        "driverRef": "drv_test_driver_alpha_001",
        "hubId": "hubject",
        "purposeCode": "ROAMING_TOKEN_SYNC",
        "requestedDataCategories": ["TOKEN_UID"],
        "outcome": "DENY",
        "reasonCode": "STALE_CACHE_FAIL_CLOSED",
        "reasonDetail": "Decision cache older than TTL bound; fail-closed DENY applied per RC-GATE-003.",
        "ttlSeconds": 0,
        "failClosed": True,
        "evaluatedAt": "2026-11-17T10:06:30Z",
        "expiresAt": "2026-11-17T10:06:30Z",
        "grantId": None,
        "safeguardId": None,
        "policyVersion": "v1.0.0",
        "correlationId": "corr-pdp-eval-0002",
    }


def _build_audit_record(
    *,
    seq: int,
    prev_hash: str,
    event_id: str,
    event_type: str,
    aggregate_type: str,
    aggregate_id: str,
    outcome: str,
    occurred_at: str,
    worm_anchor: dict[str, Any] | None = None,
) -> dict[str, Any]:
    rec: dict[str, Any] = {
        "schemaVersion": "1.0.0",
        "auditRecordId": f"66666666-6666-4666-8666-{seq:012d}",
        "tenantId": "tr-evpnc-emsp-01",
        "sequenceNumber": seq,
        "eventId": event_id,
        "eventType": event_type,
        "aggregateType": aggregate_type,
        "aggregateId": aggregate_id,
        "actorType": "DATA_SUBJECT",
        "actorRef": "drv_test_driver_alpha_001",
        "subjectRef": "drv_test_driver_alpha_001",
        "occurredAt": occurred_at,
        "recordedAt": occurred_at,
        "outcome": outcome,
        "payloadDigestSha256": _sha256_hex(f"{event_id}:{event_type}:{seq}"),
        "hashAlgorithm": "SHA-256",
        "prevHash": prev_hash,
        "recordHash": "0" * 64,
        "wormAnchor": worm_anchor,
        "retentionUntil": "2036-11-17T10:00:00Z",
        "correlationId": f"corr-audit-{seq:04d}",
    }
    rec["recordHash"] = vc.compute_audit_record_hash(rec)
    return rec


class TestContractSuiteValidation(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.openapi_spec = vc.load_yaml_file(REPO_ROOT / "openapi" / "consent-v1.yaml")
        cls.asyncapi_spec = vc.load_yaml_file(REPO_ROOT / "asyncapi" / "roaming-consent-events-v1.yaml")
        cls.schemas, schema_errs = vc.validate_json_schemas(REPO_ROOT / "schemas")
        assert not schema_errs, schema_errs

    def test_cli_validator_succeeds(self) -> None:
        proc = subprocess.run(
            [sys.executable, str(VALIDATOR_PATH), "--root", str(REPO_ROOT)],
            capture_output=True,
            text=True,
            check=False,
        )
        self.assertEqual(proc.returncode, 0, msg=proc.stderr)
        self.assertIn("OK:", proc.stdout)

    def test_validate_all_passes_cleanly(self) -> None:
        ok, errors = vc.validate_all(REPO_ROOT)
        self.assertTrue(ok, msg="\n".join(errors))
        self.assertEqual(errors, [])


class TestOpenApi31Contract(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.spec = vc.load_yaml_file(REPO_ROOT / "openapi" / "consent-v1.yaml")

    def test_openapi_rc_gate_rev_rec_structural_invariants(self) -> None:
        """Covers RC-GATE-001, RC-GATE-003, RC-REV-001, RC-REC-001 structural rules."""
        errors = vc.validate_openapi_contract(self.spec)
        self.assertEqual(errors, [])

    def test_openapi_negative_mutations_are_detected(self) -> None:
        # 1. Dangling $ref
        bad_ref = copy.deepcopy(self.spec)
        bad_ref["paths"]["/v1/grants"]["get"]["responses"]["200"]["content"]["application/json"]["schema"]["$ref"] = "#/components/schemas/NonExistent"
        errs = vc.validate_openapi_contract(bad_ref)
        self.assertTrue(any("Dangling $ref" in e for e in errs), errs)

        # 2. Missing X-Tenant-Id
        no_tenant = copy.deepcopy(self.spec)
        no_tenant["paths"]["/v1/decisions/evaluate"]["post"]["parameters"] = [
            {"$ref": "#/components/parameters/CorrelationIdHeader"}
        ]
        errs = vc.validate_openapi_contract(no_tenant)
        self.assertTrue(any("X-Tenant-Id" in e for e in errs), errs)

        # 3. Missing Idempotency-Key on mutating RC-REV-001 endpoint
        no_idem = copy.deepcopy(self.spec)
        no_idem["paths"]["/v1/grants/{grantId}/revoke"]["post"]["parameters"] = [
            {"$ref": "#/components/parameters/GrantIdPath"},
            {"$ref": "#/components/parameters/TenantIdHeader"},
        ]
        errs = vc.validate_openapi_contract(no_idem)
        self.assertTrue(any("Idempotency-Key" in e for e in errs), errs)

        # 4. Non-strict ProblemDetails (additionalProperties allowed)
        loose_pd = copy.deepcopy(self.spec)
        loose_pd["components"]["schemas"]["ProblemDetails"]["additionalProperties"] = True
        errs = vc.validate_openapi_contract(loose_pd)
        self.assertTrue(any("ProblemDetails" in e for e in errs), errs)

    def test_openapi_request_and_problem_details_payloads(self) -> None:
        create_grant = {
            "driverRef": "drv_test_driver_alpha_001",
            "hubId": "hubject",
            "purposes": ["ROAMING_TOKEN_SYNC", "ROAMING_AUTHORIZATION"],
            "dataCategories": ["TOKEN_UID", "EMAID_CONTRACT_REF"],
            "noticeId": "notice-roaming-v1",
            "noticeVersion": "1.0.0",
            "noticeHashSha256": _sha256_hex("notice-roaming-tr-v1.0.0"),
            "collectionMethod": "LAYERED_CONSENT_SCREEN",
            "source": "MOBILE_APP",
            "sourceEventId": None,
            "language": "tr",
            "expiresAt": "2027-11-17T10:00:00Z",
        }
        self.assertEqual(
            vc.validate_instance(
                create_grant,
                {"$ref": "#/components/schemas/CreateGrantRequest"},
                self.spec,
            ),
            [],
        )

        # Negative: raw email in driverRef must be rejected
        bad_grant = copy.deepcopy(create_grant)
        bad_grant["driverRef"] = "driver@example.com"
        self.assertTrue(
            vc.validate_instance(
                bad_grant,
                {"$ref": "#/components/schemas/CreateGrantRequest"},
                self.spec,
            )
        )

        # Strict ProblemDetails positive & negative
        problem = {
            "type": "https://errors.evpnc.example/tenant-scope-mismatch",
            "title": "Tenant Scope Mismatch",
            "status": 403,
            "code": "tenant_scope_mismatch",
            "detail": "Token tenant_id claim does not match X-Tenant-Id header.",
            "instance": "/v1/decisions/evaluate",
            "correlationId": "corr-err-0001",
        }
        self.assertEqual(
            vc.validate_instance(
                problem,
                {"$ref": "#/components/schemas/ProblemDetails"},
                self.spec,
            ),
            [],
        )
        bad_problem = copy.deepcopy(problem)
        bad_problem["stackTrace"] = "leaked internal detail"
        self.assertTrue(
            vc.validate_instance(
                bad_problem,
                {"$ref": "#/components/schemas/ProblemDetails"},
                self.spec,
            )
        )

    def test_openapi_notices_rights_resolve_and_propagation_contracts(self) -> None:
        # Missing Idempotency-Key on new mutating endpoints must be caught
        for path_key in (
            "/v1/notices",
            "/v1/rights-requests/{requestId}/resolve",
            "/v1/propagation/dispatch",
            "/v1/propagation/tasks/{taskId}/ack",
        ):
            mutated = copy.deepcopy(self.spec)
            mutated["paths"][path_key]["post"]["parameters"] = [
                p
                for p in mutated["paths"][path_key]["post"]["parameters"]
                if p.get("$ref") != "#/components/parameters/IdempotencyKeyHeader"
            ]
            errs = vc.validate_openapi_contract(mutated)
            self.assertTrue(any("Idempotency-Key" in e for e in errs), (path_key, errs))

        # Positive & negative Notice payloads
        create_notice = {
            "purposeCode": "ROAMING_TOKEN_SYNC",
            "noticeVersion": "v2.0.0",
            "language": "tr",
            "title": "Roaming Token Sync Notice v2",
            "content": "Updated KVKK Art. 10 notice for cross-border roaming token sync.",
            "contentHash": "sha256:" + _sha256_hex("notice-v2"),
        }
        self.assertEqual(
            vc.validate_instance(
                create_notice,
                {"$ref": "#/components/schemas/CreateNoticeRequest"},
                self.spec,
            ),
            [],
        )
        bad_notice = copy.deepcopy(create_notice)
        bad_notice["contentHash"] = "sha256:not-hex"
        self.assertTrue(
            vc.validate_instance(
                bad_notice,
                {"$ref": "#/components/schemas/CreateNoticeRequest"},
                self.spec,
            )
        )

        # Positive & negative RightsRequest / ResolveRightsRequest payloads
        create_withdrawal = {
            "driverRef": "drv_test_driver_alpha_001",
            "requestType": "WITHDRAWAL",
            "scopeGrantIds": ["22222222-2222-4222-8222-222222222222"],
            "reason": "Driver withdrew roaming consent",
            "preferredLanguage": "tr",
            "channel": "MOBILE_APP",
        }
        self.assertEqual(
            vc.validate_instance(
                create_withdrawal,
                {"$ref": "#/components/schemas/CreateRightsRequest"},
                self.spec,
            ),
            [],
        )
        resolve_req = {
            "status": "RESOLVED",
            "handledByRef": "dpo_reviewer_01",
            "resolutionSummary": "Revoked active grants and queued hub propagation.",
        }
        self.assertEqual(
            vc.validate_instance(
                resolve_req,
                {"$ref": "#/components/schemas/ResolveRightsRequest"},
                self.spec,
            ),
            [],
        )
        rights_record = {
            "requestId": "99999999-9999-4999-8999-999999999999",
            "tenantId": "tr-evpnc-emsp-01",
            "version": 2,
            "driverRef": "drv_test_driver_alpha_001",
            "requestType": "ERASURE",
            "status": "RESOLVED",
            "scopeGrantIds": [],
            "revokedGrantIds": ["22222222-2222-4222-8222-222222222222"],
            "preferredLanguage": "tr",
            "channel": "MOBILE_APP",
            "submittedAt": "2026-11-17T10:00:00Z",
            "targetDueAt": "2026-11-24T10:00:00Z",
            "legalDueAt": "2026-12-17T10:00:00Z",
            "fulfilledAt": "2026-11-17T10:05:00Z",
            "updatedAt": "2026-11-17T10:05:00Z",
        }
        self.assertEqual(
            vc.validate_instance(
                rights_record,
                {"$ref": "#/components/schemas/RightsRequestRecord"},
                self.spec,
            ),
            [],
        )

        # Positive & negative Propagation payloads
        prop_task = {
            "taskId": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            "tenantId": "tr-evpnc-emsp-01",
            "grantId": "22222222-2222-4222-8222-222222222222",
            "revocationEventId": "77777777-7777-4777-8777-777777777772",
            "grantVersion": 2,
            "driverRef": "drv_test_driver_alpha_001",
            "hubId": "hubject",
            "purposeCode": "ROAMING_TOKEN_SYNC",
            "reasonCode": "USER_WITHDREW_CONSENT",
            "status": "PENDING",
            "attemptCount": 0,
            "maxAttempts": 3,
            "createdAt": "2026-11-17T10:10:00Z",
            "dueAt": "2026-11-17T10:25:00Z",
            "slaBreached": False,
            "lastAttemptAt": None,
            "deliveredAt": None,
            "lastError": None,
            "hubAckReference": None,
            "correlationId": "corr-prop-0001",
            "updatedAt": "2026-11-17T10:10:00Z",
        }
        self.assertEqual(
            vc.validate_instance(
                prop_task,
                {"$ref": "#/components/schemas/PropagationTaskRecord"},
                self.spec,
            ),
            [],
        )
        bad_prop_task = copy.deepcopy(prop_task)
        bad_prop_task["grantVersion"] = 1
        self.assertTrue(
            vc.validate_instance(
                bad_prop_task,
                {"$ref": "#/components/schemas/PropagationTaskRecord"},
                self.spec,
            )
        )
        dispatch_resp = {
            "tenantId": "tr-evpnc-emsp-01",
            "processedCount": 1,
            "deliveredCount": 1,
            "retryableFailureCount": 0,
            "deadLetterCount": 0,
            "tasks": [prop_task],
        }
        self.assertEqual(
            vc.validate_instance(
                dispatch_resp,
                {"$ref": "#/components/schemas/DispatchPropagationResponse"},
                self.spec,
            ),
            [],
        )


class TestAsyncApi30Contract(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.spec = vc.load_yaml_file(REPO_ROOT / "asyncapi" / "roaming-consent-events-v1.yaml")

    def test_asyncapi_structural_and_kafka_bindings(self) -> None:
        self.assertEqual(vc.validate_asyncapi_contract(self.spec), [])

    def test_asyncapi_negative_mutations_are_detected(self) -> None:
        # 1. PII token in Kafka key schema name
        pii_key = copy.deepcopy(self.spec)
        pii_key["components"]["schemas"]["DriverPhoneKey"] = {"type": "string"}
        pii_key["components"]["messages"]["RoamingGrantActive"]["bindings"]["kafka"]["key"]["$ref"] = "#/components/schemas/DriverPhoneKey"
        errs = vc.validate_asyncapi_contract(pii_key)
        self.assertTrue(any("PII token" in e for e in errs), errs)

        # 2. Disallowed personal dataClassification
        bad_dc = copy.deepcopy(self.spec)
        bad_dc["components"]["schemas"]["RoamingGrantActiveEnvelope"]["properties"]["dataClassification"]["const"] = "personal"
        errs = vc.validate_asyncapi_contract(bad_dc)
        self.assertTrue(any("dataClassification" in e for e in errs), errs)

        # 3. Missing ce_id in KafkaEventHeaders
        no_ce_id = copy.deepcopy(self.spec)
        no_ce_id["components"]["schemas"]["KafkaEventHeaders"]["required"].remove("ce_id")
        errs = vc.validate_asyncapi_contract(no_ce_id)
        self.assertTrue(any("ce_id" in e for e in errs), errs)

    def test_asyncapi_event_envelopes_and_headers_positive_and_negative(self) -> None:
        headers_active = {
            "ce_id": "77777777-7777-4777-8777-777777777771",
            "ce_specversion": "1.0",
            "ce_type": "ev.consent.roaming-grant-active.v1",
            "ce_source": "urn:evpnc:service:consent-registry",
            "ce_time": "2026-11-17T10:00:01Z",
            "ce_subject": "22222222-2222-4222-8222-222222222222",
            "traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
            "correlationid": "corr-grant-0001",
            "dataclass": "pseudonymous",
            "tenant_id": "tr-evpnc-emsp-01",
            "expires": None,
        }
        self.assertEqual(
            vc.validate_instance(
                headers_active,
                {"$ref": "#/components/schemas/KafkaEventHeaders"},
                self.spec,
            ),
            [],
        )

        # Negative header: personal dataclass forbidden by ADR-0013
        bad_headers = copy.deepcopy(headers_active)
        bad_headers["dataclass"] = "personal"
        self.assertTrue(
            vc.validate_instance(
                bad_headers,
                {"$ref": "#/components/schemas/KafkaEventHeaders"},
                self.spec,
            )
        )

        grant_active_env = {
            "eventId": "77777777-7777-4777-8777-777777777771",
            "eventType": "RoamingGrantActive",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:00:01Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "22222222-2222-4222-8222-222222222222",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-grant-0001",
            "dataClassification": "pseudonymous",
            "payload": {
                "grantId": "22222222-2222-4222-8222-222222222222",
                "tenantId": "tr-evpnc-emsp-01",
                "version": 1,
                "driverRef": "drv_test_driver_alpha_001",
                "hubId": "hubject",
                "purposes": ["ROAMING_TOKEN_SYNC"],
                "dataCategories": ["TOKEN_UID"],
                "safeguardId": "33333333-3333-4333-8333-333333333333",
                "source": "MOBILE_APP",
                "receiptId": "11111111-1111-4111-8111-111111111111",
                "grantedAt": "2026-11-17T10:00:00Z",
                "expiresAt": "2027-11-17T10:00:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(
                grant_active_env,
                {"$ref": "#/components/schemas/RoamingGrantActiveEnvelope"},
                self.spec,
            ),
            [],
        )

        grant_revoked_env = {
            "eventId": "77777777-7777-4777-8777-777777777772",
            "eventType": "RoamingGrantRevoked",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:10:00Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "22222222-2222-4222-8222-222222222222",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-revoke-0001",
            "dataClassification": "pseudonymous",
            "payload": {
                "grantId": "22222222-2222-4222-8222-222222222222",
                "tenantId": "tr-evpnc-emsp-01",
                "version": 2,
                "driverRef": "drv_test_driver_alpha_001",
                "hubId": "hubject",
                "purposes": ["ROAMING_TOKEN_SYNC"],
                "reasonCode": "USER_WITHDREW_CONSENT",
                "initiatedBy": "DATA_SUBJECT",
                "receiptId": "88888888-8888-4888-8888-888888888888",
                "revokedAt": "2026-11-17T10:10:00Z",
                "propagationDeadlineAt": "2026-11-17T10:25:00Z",
                "requiresTokenInvalidation": True,
                "requiresPncPoolRemoval": True,
            },
        }
        self.assertEqual(
            vc.validate_instance(
                grant_revoked_env,
                {"$ref": "#/components/schemas/RoamingGrantRevokedEnvelope"},
                self.spec,
            ),
            [],
        )

        # Negative RC-REV-001 check: revoked grant version cannot be 1 (must increment >= 2)
        bad_revoked = copy.deepcopy(grant_revoked_env)
        bad_revoked["payload"]["version"] = 1
        self.assertTrue(
            vc.validate_instance(
                bad_revoked,
                {"$ref": "#/components/schemas/RoamingGrantRevokedEnvelope"},
                self.spec,
            )
        )

        safeguard_env = {
            "eventId": "77777777-7777-4777-8777-777777777773",
            "eventType": "SafeguardChanged",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:15:00Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "33333333-3333-4333-8333-333333333333",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-safeguard-0001",
            "dataClassification": "public",
            "payload": {
                "safeguardId": "33333333-3333-4333-8333-333333333333",
                "tenantId": "tr-evpnc-emsp-01",
                "version": 2,
                "hubId": "hubject",
                "destinationCountry": "DE",
                "mechanism": "KVKK_STANDARD_CONTRACT",
                "status": "SUSPENDED",
                "changeType": "SUSPENDED",
                "boardNotificationRef": "KVKK-SCC-2026-0042",
                "boardNotificationDate": "2026-10-15",
                "effectiveFrom": "2026-10-20T00:00:00Z",
                "expiresAt": None,
                "changedAt": "2026-11-17T10:15:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(
                safeguard_env,
                {"$ref": "#/components/schemas/SafeguardChangedEnvelope"},
                self.spec,
            ),
            [],
        )

    def test_asyncapi_notices_rights_and_propagation_events(self) -> None:
        notice_env = {
            "eventId": "77777777-7777-4777-8777-777777777774",
            "eventType": "NoticePublished",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:20:00Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-notice-0001",
            "dataClassification": "public",
            "payload": {
                "noticeId": "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
                "tenantId": "tr-evpnc-emsp-01",
                "purposeCode": "ROAMING_TOKEN_SYNC",
                "noticeVersion": "v2.0.0",
                "language": "tr",
                "contentHash": "sha256:" + _sha256_hex("notice-v2"),
                "status": "ACTIVE",
                "publishedAt": "2026-11-17T10:20:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(
                notice_env,
                {"$ref": "#/components/schemas/NoticePublishedEnvelope"},
                self.spec,
            ),
            [],
        )

        rights_env = {
            "eventId": "77777777-7777-4777-8777-777777777775",
            "eventType": "RightsRequestChanged",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:21:00Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "99999999-9999-4999-8999-999999999999",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-rights-0001",
            "dataClassification": "pseudonymous",
            "payload": {
                "requestId": "99999999-9999-4999-8999-999999999999",
                "tenantId": "tr-evpnc-emsp-01",
                "version": 2,
                "driverRef": "drv_test_driver_alpha_001",
                "rightType": "ERASURE",
                "status": "RESOLVED",
                "revokedGrantIds": ["22222222-2222-4222-8222-222222222222"],
                "targetDueAt": "2026-11-24T10:20:00Z",
                "legalDueAt": "2026-12-17T10:20:00Z",
                "changedAt": "2026-11-17T10:21:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(
                rights_env,
                {"$ref": "#/components/schemas/RightsRequestChangedEnvelope"},
                self.spec,
            ),
            [],
        )

        prop_env = {
            "eventId": "77777777-7777-4777-8777-777777777776",
            "eventType": "RevocationPropagationStatusChanged",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:22:00Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-prop-0001",
            "dataClassification": "pseudonymous",
            "payload": {
                "taskId": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                "tenantId": "tr-evpnc-emsp-01",
                "grantId": "22222222-2222-4222-8222-222222222222",
                "grantVersion": 2,
                "driverRef": "drv_test_driver_alpha_001",
                "hubId": "hubject",
                "purposeCode": "ROAMING_TOKEN_SYNC",
                "reasonCode": "DPO_ORDER",
                "status": "DELIVERED",
                "attemptCount": 1,
                "dueAt": "2026-11-17T10:36:00Z",
                "deliveredAt": "2026-11-17T10:22:00Z",
                "changedAt": "2026-11-17T10:22:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(
                prop_env,
                {"$ref": "#/components/schemas/RevocationPropagationEnvelope"},
                self.spec,
            ),
            [],
        )

        # Negative: grantVersion must be >= 2 for revocation propagation event
        bad_prop_env = copy.deepcopy(prop_env)
        bad_prop_env["payload"]["grantVersion"] = 1
        self.assertTrue(
            vc.validate_instance(
                bad_prop_env,
                {"$ref": "#/components/schemas/RevocationPropagationEnvelope"},
                self.spec,
            )
        )

        # Cross-contract enum mismatch detection
        oa_spec = vc.load_yaml_file(REPO_ROOT / "openapi" / "consent-v1.yaml")
        schemas, _ = vc.validate_json_schemas(REPO_ROOT / "schemas")
        bad_aa = copy.deepcopy(self.spec)
        bad_aa["components"]["schemas"]["PropagationStatus"]["enum"].remove("DEAD_LETTER")
        align_errs = vc.validate_cross_contract_alignment(oa_spec, bad_aa, schemas)
        self.assertTrue(any("PropagationStatus" in e for e in align_errs), align_errs)

    def test_asyncapi_grant_event_logged_and_decision_logged_with_cloudevents(self) -> None:
        channels = self.spec["channels"]
        addresses = {ch["address"] for ch in channels.values()}
        self.assertIn("ev.consent.grant-changed.v1", addresses)
        self.assertIn("ev.consent.grant-event-logged.v1", addresses)
        self.assertIn("ev.consent.decision-logged.v1", addresses)

        grant_logged_headers = {
            "ce_id": "77777777-7777-4777-8777-777777777777",
            "ce_specversion": "1.0",
            "ce_type": "ev.consent.grant-event-logged.v1",
            "ce_source": "urn:evpnc:service:consent-registry",
            "ce_time": "2026-11-17T10:25:00Z",
            "ce_subject": "22222222-2222-4222-8222-222222222222",
            "traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
            "correlationid": "corr-grant-log-01",
            "dataclass": "pseudonymous",
            "tenant_id": "tr-evpnc-emsp-01",
        }
        self.assertEqual(
            vc.validate_instance(grant_logged_headers, {"$ref": "#/components/schemas/KafkaEventHeaders"}, self.spec),
            [],
        )
        grant_logged_env = {
            "eventId": "77777777-7777-4777-8777-777777777777",
            "eventType": "GrantEventLogged",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:25:00Z",
            "source": "urn:evpnc:service:consent-registry",
            "subject": "22222222-2222-4222-8222-222222222222",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-grant-log-01",
            "dataClassification": "pseudonymous",
            "payload": {
                "grantId": "22222222-2222-4222-8222-222222222222",
                "tenantId": "tr-evpnc-emsp-01",
                "version": 1,
                "driverRef": "drv_test_driver_alpha_001",
                "hubId": "hubject",
                "purposes": ["ROAMING_TOKEN_SYNC"],
                "dataCategories": ["TOKEN_UID"],
                "transitionType": "CREATED",
                "reasonCode": None,
                "receiptId": "11111111-1111-4111-8111-111111111111",
                "occurredAt": "2026-11-17T10:25:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(grant_logged_env, {"$ref": "#/components/schemas/GrantEventLoggedEnvelope"}, self.spec),
            [],
        )

        decision_headers = {
            "ce_id": "77777777-7777-4777-8777-777777777778",
            "ce_specversion": "1.0",
            "ce_type": "ev.consent.decision-logged.v1",
            "ce_source": "urn:evpnc:service:consent-decision",
            "ce_time": "2026-11-17T10:26:00Z",
            "ce_subject": "44444444-4444-4444-8444-444444444444",
            "traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
            "correlationid": "corr-dec-log-001",
            "dataclass": "pseudonymous",
            "tenant_id": "tr-evpnc-emsp-01",
        }
        self.assertEqual(
            vc.validate_instance(decision_headers, {"$ref": "#/components/schemas/KafkaEventHeaders"}, self.spec),
            [],
        )
        decision_env = {
            "eventId": "77777777-7777-4777-8777-777777777778",
            "eventType": "DecisionLogged",
            "eventVersion": 1,
            "specVersion": "1.0",
            "occurredAt": "2026-11-17T10:26:00Z",
            "source": "urn:evpnc:service:consent-decision",
            "subject": "44444444-4444-4444-8444-444444444444",
            "tenantId": "tr-evpnc-emsp-01",
            "correlationId": "corr-dec-log-001",
            "dataClassification": "pseudonymous",
            "payload": {
                "decisionId": "44444444-4444-4444-8444-444444444444",
                "tenantId": "tr-evpnc-emsp-01",
                "driverRef": "drv_test_driver_alpha_001",
                "hubId": "hubject",
                "purposeCode": "ROAMING_TOKEN_SYNC",
                "requestedDataCategories": ["TOKEN_UID"],
                "outcome": "PERMIT",
                "reasonCode": "GRANT_AND_SAFEGUARD_VALID",
                "reasonDetail": "Active roaming grant and valid KVKK safeguard verified.",
                "ttlSeconds": 60,
                "failClosed": False,
                "grantId": "22222222-2222-4222-8222-222222222222",
                "safeguardId": "33333333-3333-4333-8333-333333333333",
                "policyVersion": "v1.0.0",
                "evaluatedAt": "2026-11-17T10:26:00Z",
                "expiresAt": "2026-11-17T10:27:00Z",
            },
        }
        self.assertEqual(
            vc.validate_instance(decision_env, {"$ref": "#/components/schemas/DecisionLoggedEnvelope"}, self.spec),
            [],
        )

        # Negative mutation: missing decisionLogged topic must fail validation
        no_decision_topic = copy.deepcopy(self.spec)
        del no_decision_topic["channels"]["decisionLogged"]
        errs = vc.validate_asyncapi_contract(no_decision_topic)
        self.assertTrue(any("ev.consent.decision-logged.v1" in e for e in errs), errs)


class TestJsonSchemasPayloads(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.schemas, errs = vc.validate_json_schemas(REPO_ROOT / "schemas")
        assert not errs, errs

    def test_rc_rec_001_consent_receipt_positive_and_negative(self) -> None:
        schema = self.schemas["consent-receipt.schema.json"]
        valid = _valid_consent_receipt()
        self.assertEqual(vc.validate_instance(valid, schema, schema), [])

        # Missing JWS metadata must fail
        no_sig = copy.deepcopy(valid)
        del no_sig["jws"]["signature"]
        errs = vc.validate_instance(no_sig, schema, schema)
        self.assertTrue(any("signature" in e for e in errs), errs)

        # Invalid digest format must fail
        bad_digest = copy.deepcopy(valid)
        bad_digest["jws"]["payloadDigestSha256"] = "not-a-sha256"
        errs = vc.validate_instance(bad_digest, schema, schema)
        self.assertTrue(any("payloadDigestSha256" in e for e in errs), errs)

        # Additional unknown field must fail (additionalProperties: false)
        extra_field = copy.deepcopy(valid)
        extra_field["rawPlateNumber"] = "34ABC123"
        errs = vc.validate_instance(extra_field, schema, schema)
        self.assertTrue(any("additional property" in e for e in errs), errs)

        # Empty piiControllers must fail
        no_controllers = copy.deepcopy(valid)
        no_controllers["piiControllers"] = []
        errs = vc.validate_instance(no_controllers, schema, schema)
        self.assertTrue(any("minItems" in e for e in errs), errs)

        # Non-pseudonymous email in driverRef must fail
        pii_principal = copy.deepcopy(valid)
        pii_principal["piiPrincipal"]["driverRef"] = "alice@example.com"
        errs = vc.validate_instance(pii_principal, schema, schema)
        self.assertTrue(any("driverRef" in e for e in errs), errs)

    def test_rc_gate_001_and_rc_gate_003_decision_positive_and_negative(self) -> None:
        schema = self.schemas["decision.schema.json"]

        # Positive PERMIT and fail-closed DENY
        self.assertEqual(vc.validate_instance(_valid_decision_permit(), schema, schema), [])
        self.assertEqual(vc.validate_instance(_valid_decision_deny(), schema, schema), [])

        # Negative: PERMIT without grantId must fail
        permit_no_grant = _valid_decision_permit()
        permit_no_grant["grantId"] = None
        errs = vc.validate_instance(permit_no_grant, schema, schema)
        self.assertTrue(any("grantId" in e for e in errs), errs)

        # Negative: PERMIT with ttlSeconds=0 must fail
        permit_zero_ttl = _valid_decision_permit()
        permit_zero_ttl["ttlSeconds"] = 0
        errs = vc.validate_instance(permit_zero_ttl, schema, schema)
        self.assertTrue(any("ttlSeconds" in e for e in errs), errs)

        # Negative: PERMIT with failClosed=True must fail
        permit_fail_closed = _valid_decision_permit()
        permit_fail_closed["failClosed"] = True
        errs = vc.validate_instance(permit_fail_closed, schema, schema)
        self.assertTrue(any("failClosed" in e for e in errs), errs)

        # Negative: DENY with GRANT_AND_SAFEGUARD_VALID must fail
        deny_allow_reason = _valid_decision_deny()
        deny_allow_reason["reasonCode"] = "GRANT_AND_SAFEGUARD_VALID"
        errs = vc.validate_instance(deny_allow_reason, schema, schema)
        self.assertTrue(any("reasonCode" in e for e in errs), errs)

        # Negative: DENY with failClosed=False must fail
        deny_not_fail_closed = _valid_decision_deny()
        deny_not_fail_closed["failClosed"] = False
        errs = vc.validate_instance(deny_not_fail_closed, schema, schema)
        self.assertTrue(any("failClosed" in e for e in errs), errs)

        # Negative: TTL exceeding 900s SLA bound must fail
        over_ttl = _valid_decision_permit()
        over_ttl["ttlSeconds"] = 901
        errs = vc.validate_instance(over_ttl, schema, schema)
        self.assertTrue(any("ttlSeconds" in e for e in errs), errs)

        # Negative: unexpected field rejected
        extra = _valid_decision_deny()
        extra["unexpected"] = True
        errs = vc.validate_instance(extra, schema, schema)
        self.assertTrue(any("additional property" in e for e in errs), errs)

    def test_audit_record_hash_chain_positive_and_negative(self) -> None:
        schema = self.schemas["audit-record.schema.json"]
        rec1 = _build_audit_record(
            seq=1,
            prev_hash=vc.GENESIS_PREV_HASH,
            event_id="77777777-7777-4777-8777-777777777771",
            event_type="GRANT_CREATED",
            aggregate_type="GRANT",
            aggregate_id="22222222-2222-4222-8222-222222222222",
            outcome="SUCCESS",
            occurred_at="2026-11-17T10:00:01Z",
            worm_anchor=None,
        )
        rec2 = _build_audit_record(
            seq=2,
            prev_hash=rec1["recordHash"],
            event_id="77777777-7777-4777-8777-777777777772",
            event_type="GRANT_REVOKED",
            aggregate_type="GRANT",
            aggregate_id="22222222-2222-4222-8222-222222222222",
            outcome="SUCCESS",
            occurred_at="2026-11-17T10:10:00Z",
            worm_anchor={
                "anchorDate": "2026-11-17",
                "dailyRootHash": _sha256_hex("daily-root-2026-11-17"),
                "wormObjectUri": "https://worm.audit.evpnc.example/anchors/2026-11-17.json",
                "anchoredAt": "2026-11-17T23:59:59Z",
            },
        )
        self.assertEqual(vc.verify_audit_chain([rec1, rec2], schema), [])

        # Negative: sequence 1 with non-genesis prevHash fails schema validation
        bad_genesis = copy.deepcopy(rec1)
        bad_genesis["prevHash"] = "a" * 64
        errs = vc.validate_instance(bad_genesis, schema, schema)
        self.assertTrue(any("prevHash" in e for e in errs), errs)

        # Negative: sequence 2 with genesis all-zero prevHash fails schema validation
        bad_seq2 = copy.deepcopy(rec2)
        bad_seq2["prevHash"] = vc.GENESIS_PREV_HASH
        errs = vc.validate_instance(bad_seq2, schema, schema)
        self.assertTrue(any("prevHash" in e for e in errs), errs)

        # Negative: tampered payload digest breaks verify_audit_chain
        tampered = copy.deepcopy(rec2)
        tampered["payloadDigestSha256"] = "f" * 64
        chain_errs = vc.verify_audit_chain([rec1, tampered], schema)
        self.assertTrue(any("tampered recordHash" in e for e in chain_errs), chain_errs)

        # Negative: broken prevHash linkage breaks verify_audit_chain
        broken_link = copy.deepcopy(rec2)
        broken_link["prevHash"] = "b" * 64
        broken_link["recordHash"] = vc.compute_audit_record_hash(broken_link)
        chain_errs = vc.verify_audit_chain([rec1, broken_link], schema)
        self.assertTrue(any("broken prevHash" in e for e in chain_errs), chain_errs)


class TestYamlParserSafety(unittest.TestCase):
    def test_yaml_parser_rejects_duplicate_keys_and_tabs(self) -> None:
        with self.assertRaises(vc.YamlParseError):
            vc.parse_yaml("a: 1\na: 2\n")
        with self.assertRaises(vc.YamlParseError):
            vc.parse_yaml("root:\n\tchild: 1\n")

    def test_yaml_parser_preserves_quoted_scalars_and_block_text(self) -> None:
        doc = vc.parse_yaml(
            "ver: 3.1.0\n"
            "code: '200'\n"
            "num: 42\n"
            "flag: true\n"
            "nil: null\n"
            "str_nil: 'null'\n"
            "notes: |\n"
            "  line one\n"
            "  line two\n"
        )
        self.assertEqual(doc["ver"], "3.1.0")
        self.assertEqual(doc["code"], "200")
        self.assertIsInstance(doc["code"], str)
        self.assertEqual(doc["num"], 42)
        self.assertIs(doc["flag"], True)
        self.assertIsNone(doc["nil"])
        self.assertEqual(doc["str_nil"], "null")
        self.assertEqual(doc["notes"], "line one\nline two\n")


if __name__ == "__main__":
    unittest.main()
