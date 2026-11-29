# EV_PnC_Consent_contracts — Active TODO Checklist

- [x] Validate `ev.consent.grant-changed.v1`, `ev.consent.grant-event-logged.v1`, and `ev.consent.decision-logged.v1` with CloudEvents headers in `scripts/validate-contracts.py` and `tests/test_contracts.py`.
- [x] Add SHA-pinned `.github/workflows/ci.yml`, pinned `.github/workflows/auditor.yml`, `.github/CODEOWNERS`, and `CLAUDE.md`.
- [x] Maintain artifact hygiene in `.gitignore` and pass `audit.py` + `check-no-build-artifacts.sh`.
- [ ] Wire Apicurio schema-registry compatibility check in CI when Apicurio staging instance is provisioned.
