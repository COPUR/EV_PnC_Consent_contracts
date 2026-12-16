package com.evpnc.consent.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;

/**
 * Validates Pact V4 consumer-driven contract fixtures for {@code EV_PNC_ocpi-emsp} and
 * {@code EV_PNC_hub-gateway} against OpenAPI 3.1.0, AsyncAPI 3.0.0, Draft 2020-12 JSON Schema,
 * Apache Avro schemas, fail-closed PDP invariants, and zero-PII hygiene rules.
 */
public final class PactContractValidator {

    private static final String PACT_SPEC_VERSION = "4.0";
    private static final String SYNC_HTTP = "Synchronous/HTTP";
    private static final String ASYNC_MESSAGES = "Asynchronous/Messages";
    private static final String CONSENT_REGISTRY_SOURCE = "urn:evpnc:service:consent-registry";

    private static final List<String> REQUIRED_PACT_FILES = List.of(
        "EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json",
        "EV_PNC_ocpi-emsp-EV_PnC_Consent_registry.pact.json",
        "EV_PNC_hub-gateway-EV_PnC_Consent_decision.pact.json",
        "EV_PNC_hub-gateway-EV_PnC_Consent_registry.pact.json"
    );

    private static final Map<String, ConsumerProviderPair> EXPECTED_PAIRS = Map.of(
        "EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json",
        new ConsumerProviderPair("EV_PNC_ocpi-emsp", "EV_PnC_Consent_decision", SYNC_HTTP),
        "EV_PNC_ocpi-emsp-EV_PnC_Consent_registry.pact.json",
        new ConsumerProviderPair("EV_PNC_ocpi-emsp", "EV_PnC_Consent_registry", ASYNC_MESSAGES),
        "EV_PNC_hub-gateway-EV_PnC_Consent_decision.pact.json",
        new ConsumerProviderPair("EV_PNC_hub-gateway", "EV_PnC_Consent_decision", SYNC_HTTP),
        "EV_PNC_hub-gateway-EV_PnC_Consent_registry.pact.json",
        new ConsumerProviderPair("EV_PNC_hub-gateway", "EV_PnC_Consent_registry", ASYNC_MESSAGES)
    );

    private static final Map<String, String> EXPECTED_CE_TYPES = Map.of(
        "RoamingGrantActive", "ev.consent.roaming-grant-active.v1",
        "RoamingGrantRevoked", "ev.consent.roaming-grant-revoked.v1",
        "SafeguardChanged", "ev.consent.safeguard-changed.v1"
    );

    private static final Pattern UUID_PATTERN =
        Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");
    private static final Pattern TENANT_ID_PATTERN =
        Pattern.compile("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$");
    private static final Pattern DRIVER_REF_PATTERN =
        Pattern.compile("^drv_[a-zA-Z0-9_-]{6,124}$");
    private static final Pattern VEHICLE_REF_PATTERN =
        Pattern.compile("^veh_[a-zA-Z0-9_-]{6,124}$");
    private static final Pattern HUB_ID_PATTERN =
        Pattern.compile("^[a-z0-9][a-z0-9-]{1,31}$");
    private static final Pattern POLICY_VERSION_PATTERN =
        Pattern.compile("^v[0-9]+\\.[0-9]+\\.[0-9]+$");
    private static final Pattern CODE_PATTERN =
        Pattern.compile("^[a-z0-9_]+$");
    private static final Pattern TRACEPARENT_PATTERN =
        Pattern.compile("^00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$");
    private static final Pattern COUNTRY_PATTERN =
        Pattern.compile("^[A-Z]{2}$");
    private static final Pattern CACHE_MAX_AGE_PATTERN =
        Pattern.compile("(?:^|,)\\s*max-age=([0-9]+)\\b");
    private static final Pattern EMAIL_VALUE_PATTERN =
        Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern PROVIDER_STATE_PATH =
        Pattern.compile("^\\$\\.interactions\\[[0-9]+\\]\\.providerStates\\[[0-9]+\\]$");
    private static final Pattern INTERACTION_META_PATH =
        Pattern.compile("^\\$\\.interactions\\[[0-9]+\\]\\.metadata$");

    private static final Set<String> PII_KEY_TOKENS = Set.of(
        "vin", "plate", "tckn", "vkn", "national", "phone", "msisdn",
        "mobile", "gsm", "email", "name", "address", "pan", "iban"
    );
    private static final Set<String> PROBLEM_DETAILS_FIELDS = Set.of(
        "type", "title", "status", "code", "detail", "instance", "correlationId", "errors"
    );
    private static final Set<String> FIELD_ERROR_FIELDS = Set.of("field", "code", "message");
    private static final Set<String> DECISION_REQ_FIELDS = Set.of(
        "driverRef", "hubId", "purposeCode", "requestedDataCategories", "vehicleRef", "sessionContext"
    );
    private static final Set<String> SESSION_CHANNELS = Set.of(
        "OCPI_TOKEN_SYNC", "OCPI_AUTHORIZE", "PNC_CONTRACT_CERT"
    );
    private static final Set<String> KAFKA_HEADER_KEYS = Set.of(
        "ce_id", "ce_specversion", "ce_type", "ce_source", "ce_time",
        "ce_subject", "traceparent", "correlationid", "mandateid", "dataclass", "tenant_id", "expires"
    );
    private static final Set<String> INITIATED_BY_VALUES = Set.of(
        "DATA_SUBJECT", "DPO", "EDEVLET_BRIDGE", "SYSTEM"
    );
    private static final Set<String> SAFEGUARD_MECHANISMS = Set.of(
        "KVKK_ADEQUACY_DECISION",
        "KVKK_STANDARD_CONTRACT",
        "KVKK_BINDING_CORPORATE_RULES",
        "KVKK_BOARD_AUTHORIZATION"
    );
    private static final Set<String> SAFEGUARD_STATUSES = Set.of(
        "ACTIVE", "PENDING_NOTIFICATION", "SUSPENDED", "EXPIRED", "REVOKED"
    );
    private static final Set<String> SAFEGUARD_CHANGE_TYPES = Set.of(
        "CREATED", "ACTIVATED", "SUSPENDED", "EXPIRED", "REVOKED", "NOTIFICATION_UPDATED"
    );

    private final ObjectMapper jsonMapper = new ObjectMapper();

    /**
     * Returns the canonical list of required Pact V4 fixture filenames under {@code pacts/}.
     *
     * @return immutable list of Pact fixture filenames
     */
    public static List<String> requiredPactFiles() {
        return REQUIRED_PACT_FILES;
    }

    /**
     * Validates all required Pact V4 fixtures under {@code repoRoot/pacts}.
     *
     * @param repoRoot repository root path
     * @param openApi parsed OpenAPI 3.1.0 contract
     * @param asyncApi parsed AsyncAPI 3.0.0 contract
     * @param schemas loaded Draft 2020-12 JSON schemas by filename
     * @return list of validation errors (empty when compliant)
     */
    public List<String> validate(
        Path repoRoot, JsonNode openApi, JsonNode asyncApi, Map<String, JsonNode> schemas
    ) {
        List<String> errors = new ArrayList<>();
        Path pactsDir = repoRoot.resolve("pacts");
        if (!Files.isDirectory(pactsDir)) {
            errors.add("Missing pacts directory: " + pactsDir);
            return errors;
        }
        Schema grantChangedAvro = loadGrantChangedAvro(
            repoRoot.resolve("avro/ev.consent.grant-changed.v1.avsc"), errors);
        for (String filename : REQUIRED_PACT_FILES) {
            Path file = pactsDir.resolve(filename);
            if (!Files.isRegularFile(file)) {
                errors.add("Missing required Pact fixture: " + filename);
                continue;
            }
            JsonNode pactDoc;
            try {
                pactDoc = jsonMapper.readTree(Files.readString(file));
            } catch (IOException ex) {
                errors.add(filename + ": invalid JSON: " + ex.getMessage());
                continue;
            }
            errors.addAll(validatePactDocument(filename, pactDoc, openApi, asyncApi, schemas, grantChangedAvro));
        }
        return errors;
    }

    /**
     * Validates a single parsed Pact V4 JSON document against contract specifications.
     *
     * @param filename Pact fixture filename
     * @param pactDoc parsed Pact JSON root node
     * @param openApi parsed OpenAPI 3.1.0 contract
     * @param asyncApi parsed AsyncAPI 3.0.0 contract
     * @param schemas loaded Draft 2020-12 JSON schemas by filename
     * @param grantChangedAvroSchema parsed Avro schema for {@code ev.consent.grant-changed.v1}
     * @return list of validation errors (empty when compliant)
     */
    public List<String> validatePactDocument(
        String filename,
        JsonNode pactDoc,
        JsonNode openApi,
        JsonNode asyncApi,
        Map<String, JsonNode> schemas,
        Schema grantChangedAvroSchema
    ) {
        List<String> errors = new ArrayList<>();
        if (pactDoc == null || !pactDoc.isObject()) {
            return List.of(filename + ": root must be a JSON object");
        }
        ConsumerProviderPair expected = EXPECTED_PAIRS.get(filename);
        String consumer = pactDoc.path("consumer").path("name").asText("");
        String provider = pactDoc.path("provider").path("name").asText("");
        if (expected != null && (!expected.consumer().equals(consumer) || !expected.provider().equals(provider))) {
            errors.add(filename + ": consumer/provider mismatch (expected "
                + expected.consumer() + " -> " + expected.provider() + ", got " + consumer + " -> " + provider + ")");
        }
        if (!PACT_SPEC_VERSION.equals(pactDoc.path("metadata").path("pactSpecification").path("version").asText(""))) {
            errors.add(filename + ": metadata.pactSpecification.version must be '4.0'");
        }
        JsonNode interactions = pactDoc.path("interactions");
        if (!interactions.isArray() || interactions.isEmpty()) {
            errors.add(filename + ": interactions must be a non-empty array");
            return errors;
        }
        scanZeroPii(pactDoc, filename, "$", errors);

        Set<String> seenDescriptions = new HashSet<>();
        for (int i = 0; i < interactions.size(); i++) {
            JsonNode inter = interactions.get(i);
            String prefix = filename + " [" + i + "]";
            String desc = inter.path("description").asText("");
            if (desc.isBlank()) {
                errors.add(prefix + ": interaction description is required");
            } else if (!seenDescriptions.add(desc)) {
                errors.add(prefix + ": duplicate interaction description '" + desc + "'");
            }
            if (!inter.path("providerStates").isArray() || inter.path("providerStates").isEmpty()) {
                errors.add(prefix + ": providerStates must be non-empty");
            }
            String type = inter.path("type").asText("");
            if (expected != null && !expected.interactionType().equals(type)) {
                errors.add(prefix + ": unexpected interaction type '" + type + "'");
            }
            if (SYNC_HTTP.equals(type)) {
                validateHttpInteraction(prefix, inter, openApi, schemas, errors);
            } else if (ASYNC_MESSAGES.equals(type)) {
                validateAsyncInteraction(prefix, inter, asyncApi, grantChangedAvroSchema, errors);
            } else {
                errors.add(prefix + ": unsupported Pact V4 interaction type '" + type + "'");
            }
        }
        return errors;
    }

    /**
     * Projects a {@code RoamingGrantActive} or {@code RoamingGrantRevoked} Pact message envelope
     * onto an Avro {@code ConsentGrantChangedV1} record.
     *
     * @param envelope message envelope JSON object
     * @param grantChangedSchema parsed Avro schema for {@code ConsentGrantChangedV1}
     * @return populated Avro {@link GenericRecord}
     */
    public GenericRecord toGrantChangedAvroRecord(JsonNode envelope, Schema grantChangedSchema) {
        String eventType = envelope.path("eventType").asText("");
        JsonNode payload = envelope.path("payload");
        GenericRecord rec = new GenericData.Record(grantChangedSchema);
        rec.put("grantId", payload.path("grantId").asText(""));
        rec.put("driverRef", payload.path("driverRef").asText(""));
        rec.put("hubId", payload.path("hubId").asText(""));
        String purposeKey = payload.path("purposes").isArray() && !payload.path("purposes").isEmpty()
            ? payload.path("purposes").get(0).asText("")
            : "";
        rec.put("purposeKey", purposeKey);
        String statusSymbol = "RoamingGrantRevoked".equals(eventType) ? "REVOKED" : "ACTIVE";
        rec.put("status", new GenericData.EnumSymbol(grantChangedSchema.getField("status").schema(), statusSymbol));
        List<String> categories = new ArrayList<>();
        for (JsonNode cat : payload.path("dataCategories")) {
            categories.add(cat.asText());
        }
        rec.put("allowedCategories", categories);
        rec.put("version", payload.path("version").asLong(1L));
        Long expiresMillis = payload.hasNonNull("expiresAt")
            ? Instant.parse(payload.get("expiresAt").asText()).toEpochMilli()
            : null;
        rec.put("expiresAtEpochMillis", expiresMillis);
        String updatedIso = "RoamingGrantRevoked".equals(eventType)
            ? payload.path("revokedAt").asText("")
            : payload.path("grantedAt").asText("");
        rec.put("updatedAtEpochMillis", Instant.parse(updatedIso).toEpochMilli());
        return rec;
    }

    private Schema loadGrantChangedAvro(Path avroFile, List<String> errors) {
        if (!Files.isRegularFile(avroFile)) {
            errors.add("Missing Avro schema for Pact verification: " + avroFile);
            return null;
        }
        try {
            return new Schema.Parser().parse(Files.readString(avroFile));
        } catch (IOException | RuntimeException ex) {
            errors.add("Unable to parse Avro schema for Pact verification: " + ex.getMessage());
            return null;
        }
    }

    private void validateHttpInteraction(
        String prefix, JsonNode inter, JsonNode openApi, Map<String, JsonNode> schemas, List<String> errors
    ) {
        JsonNode req = inter.path("request");
        JsonNode resp = inter.path("response");
        String method = req.path("method").asText("").toLowerCase();
        String path = req.path("path").asText("");
        JsonNode pathItem = openApi != null ? openApi.path("paths").path(path) : null;
        if (pathItem == null || pathItem.isMissingNode() || !pathItem.has(method)) {
            errors.add(prefix + ": OpenAPI path '" + path + "' not defined for method " + method.toUpperCase());
            return;
        }
        JsonNode reqHeaders = req.path("headers");
        String tenantId = reqHeaders.path("X-Tenant-Id").asText("");
        checkPattern(prefix, "missing required request header 'X-Tenant-Id' matching TenantId pattern",
            TENANT_ID_PATTERN, tenantId, errors);
        String authHdr = reqHeaders.path("Authorization").asText("");
        if (!authHdr.startsWith("Bearer ") || authHdr.length() <= 7) {
            errors.add(prefix + ": missing Bearer Authorization header");
        }
        String corrId = reqHeaders.path("X-Correlation-Id").asText("");
        if (corrId.length() < 8 || corrId.length() > 128) {
            errors.add(prefix + ": X-Correlation-Id header must be 8..128 chars");
        }
        int status = resp.path("status").asInt(-1);
        if (!pathItem.get(method).path("responses").has(String.valueOf(status))) {
            errors.add(prefix + ": undeclared HTTP status " + status + " on " + path);
            return;
        }
        if ("/v1/decisions/evaluate".equals(path) && "post".equals(method)) {
            validateDecisionRequestForStatus(prefix, status, req.path("body"), openApi, errors);
        }
        if (status == 200 && "/v1/decisions/evaluate".equals(path)) {
            validateDecisionResponse(
                prefix, tenantId, corrId, req.path("body"), resp.path("headers"), resp.path("body"),
                openApi, schemas, errors);
        } else if (status >= 400) {
            validateProblemResponse(prefix, status, resp.path("headers"), resp.path("body"), errors);
        }
    }

    private void validateDecisionRequestForStatus(
        String prefix, int status, JsonNode body, JsonNode openApi, List<String> errors
    ) {
        if (!body.isObject()) {
            errors.add(prefix + ": DecisionEvaluateRequest body must be object");
            return;
        }
        if (status == 400 || status == 422) {
            List<String> reqErrs = new ArrayList<>();
            validateDecisionRequest(prefix, body, openApi, reqErrs);
            if (reqErrs.isEmpty()) {
                errors.add(prefix + ": HTTP " + status
                    + " validation error interaction must supply an invalid DecisionEvaluateRequest");
            }
            return;
        }
        validateDecisionRequest(prefix, body, openApi, errors);
    }

    private void validateDecisionRequest(String prefix, JsonNode body, JsonNode openApi, List<String> errors) {
        if (!body.isObject()) {
            errors.add(prefix + ": DecisionEvaluateRequest body must be object");
            return;
        }
        checkAllowedFields(prefix + ": DecisionEvaluateRequest", body, DECISION_REQ_FIELDS, errors);
        checkRequiredFields(prefix + ": DecisionEvaluateRequest", body,
            List.of("driverRef", "hubId", "purposeCode", "requestedDataCategories"), errors);
        checkPattern(prefix, "invalid driverRef format", DRIVER_REF_PATTERN, body.path("driverRef").asText(""), errors);
        checkPattern(prefix, "invalid hubId format", HUB_ID_PATTERN, body.path("hubId").asText(""), errors);
        JsonNode oaSchemas = openApi != null ? openApi.path("components").path("schemas") : null;
        if (oaSchemas != null) {
            checkEnum(prefix, "unknown purposeCode", enumSet(oaSchemas.path("PurposeCode").path("enum")),
                body.path("purposeCode").asText(""), errors);
            Set<String> validCats = enumSet(oaSchemas.path("DataCategory").path("enum"));
            validateEnumArray(prefix, "requestedDataCategories", "DataCategory",
                body.path("requestedDataCategories"), validCats, errors);
        }
        if (body.hasNonNull("vehicleRef")) {
            checkPattern(prefix, "invalid vehicleRef format",
                VEHICLE_REF_PATTERN, body.path("vehicleRef").asText(""), errors);
        }
        if (body.hasNonNull("sessionContext")) {
            checkEnum(prefix, "invalid sessionContext.channel", SESSION_CHANNELS,
                body.path("sessionContext").path("channel").asText(""), errors);
        }
    }

    private void validateDecisionResponse(
        String prefix,
        String reqTenantId,
        String reqCorrId,
        JsonNode reqBody,
        JsonNode respHeaders,
        JsonNode body,
        JsonNode openApi,
        Map<String, JsonNode> schemas,
        List<String> errors
    ) {
        if (!"application/json".equals(respHeaders.path("Content-Type").asText(""))) {
            errors.add(prefix + ": 200 DecisionResponse must declare Content-Type application/json");
        }
        JsonNode decisionSchema = schemas != null ? schemas.get("decision.schema.json") : null;
        if (decisionSchema != null) {
            checkAllowedAndRequired(prefix + " DecisionResponse", body, decisionSchema, errors);
        }
        checkPattern(prefix, "invalid decisionId UUID", UUID_PATTERN, body.path("decisionId").asText(""), errors);
        checkMatches(prefix + ": DecisionResponse.tenantId mismatch with X-Tenant-Id",
            reqTenantId, body.path("tenantId").asText(""), errors);
        checkMatches(prefix + ": DecisionResponse.driverRef mismatch",
            reqBody.path("driverRef").asText(""), body.path("driverRef").asText(""), errors);
        checkMatches(prefix + ": DecisionResponse.hubId mismatch",
            reqBody.path("hubId").asText(""), body.path("hubId").asText(""), errors);
        checkMatches(prefix + ": DecisionResponse.purposeCode mismatch",
            reqBody.path("purposeCode").asText(""), body.path("purposeCode").asText(""), errors);
        checkLength(prefix, "DecisionResponse.reasonDetail", body.path("reasonDetail").asText(""), 1, 512, errors);
        checkLength(prefix, "DecisionResponse.correlationId", body.path("correlationId").asText(""), 8, 128, errors);
        if (!reqCorrId.isBlank() && !reqCorrId.equals(body.path("correlationId").asText(""))) {
            errors.add(prefix + ": DecisionResponse.correlationId mismatch with X-Correlation-Id");
        }
        checkPattern(prefix, "invalid policyVersion", POLICY_VERSION_PATTERN,
            body.path("policyVersion").asText(""), errors);

        String reasonCode = body.path("reasonCode").asText("");
        if (openApi != null) {
            JsonNode oaSchemas = openApi.path("components").path("schemas");
            Set<String> validReasons = enumSet(oaSchemas.path("DecisionReasonCode").path("enum"));
            checkEnum(prefix, "unknown DecisionReasonCode", validReasons, reasonCode, errors);
            Set<String> validCats = enumSet(oaSchemas.path("DataCategory").path("enum"));
            validateEnumArray(prefix, "DecisionResponse.requestedDataCategories", "DataCategory",
                body.path("requestedDataCategories"), validCats, errors);
            if (!reqBody.path("requestedDataCategories").equals(body.path("requestedDataCategories"))) {
                errors.add(prefix + ": DecisionResponse.requestedDataCategories must match request");
            }
        }
        validateDecisionOutcomeInvariants(prefix, respHeaders, body, reasonCode, errors);
    }

    private static void validateDecisionOutcomeInvariants(
        String prefix, JsonNode respHeaders, JsonNode body, String reasonCode, List<String> errors
    ) {
        String outcome = body.path("outcome").asText("");
        int ttl = body.path("ttlSeconds").asInt(-1);
        String cacheControl = respHeaders.path("Cache-Control").asText("");
        if ("PERMIT".equals(outcome)) {
            if (!"GRANT_AND_SAFEGUARD_VALID".equals(reasonCode)) {
                errors.add(prefix + ": PERMIT must use reasonCode GRANT_AND_SAFEGUARD_VALID");
            }
            if (body.path("failClosed").asBoolean(true)) {
                errors.add(prefix + ": PERMIT must set failClosed=false");
            }
            if (ttl < 1 || ttl > 900) {
                errors.add(prefix + ": PERMIT ttlSeconds must be between 1 and 900");
            }
            checkPattern(prefix, "PERMIT must carry non-null grantId UUID",
                UUID_PATTERN, body.path("grantId").asText(""), errors);
            checkPattern(prefix, "PERMIT must carry non-null safeguardId UUID",
                UUID_PATTERN, body.path("safeguardId").asText(""), errors);
            checkCacheControlMaxAge(prefix, cacheControl, ttl, errors);
        } else if ("DENY".equals(outcome)) {
            if ("GRANT_AND_SAFEGUARD_VALID".equals(reasonCode)) {
                errors.add(prefix + ": DENY cannot use reasonCode GRANT_AND_SAFEGUARD_VALID");
            }
            if (!body.path("failClosed").asBoolean(false)) {
                errors.add(prefix + ": DENY must set failClosed=true");
            }
            if (ttl < 0 || ttl > 900) {
                errors.add(prefix + ": DENY ttlSeconds must be between 0 and 900");
            }
            if (ttl == 0 && !"no-store".equals(cacheControl)) {
                errors.add(prefix + ": DENY with ttlSeconds=0 must return Cache-Control 'no-store'");
            }
            if (body.hasNonNull("grantId")) {
                checkPattern(prefix, "DENY non-null grantId must be UUID",
                    UUID_PATTERN, body.get("grantId").asText(""), errors);
            }
            if (body.hasNonNull("safeguardId")) {
                checkPattern(prefix, "DENY non-null safeguardId must be UUID",
                    UUID_PATTERN, body.get("safeguardId").asText(""), errors);
            }
        } else {
            errors.add(prefix + ": invalid DecisionResponse.outcome '" + outcome + "'");
        }
        Instant evaluatedAt = parseIsoInstant(prefix, "evaluatedAt", body.path("evaluatedAt").asText(""), errors);
        Instant expiresAt = parseIsoInstant(prefix, "expiresAt", body.path("expiresAt").asText(""), errors);
        if (evaluatedAt != null && expiresAt != null && ttl >= 0 && !evaluatedAt.plusSeconds(ttl).equals(expiresAt)) {
            errors.add(prefix + ": expiresAt must equal evaluatedAt + ttlSeconds");
        }
    }

    private static void checkCacheControlMaxAge(String prefix, String cacheControl, int ttl, List<String> errors) {
        Matcher m = CACHE_MAX_AGE_PATTERN.matcher(cacheControl);
        if (!m.find()) {
            errors.add(prefix + ": PERMIT Cache-Control max-age must align with ttlSeconds");
            return;
        }
        try {
            long maxAge = Long.parseLong(m.group(1));
            if (maxAge > Math.max(ttl, 0)) {
                errors.add(prefix + ": PERMIT Cache-Control max-age must align with ttlSeconds");
            }
        } catch (NumberFormatException ex) {
            errors.add(prefix + ": PERMIT Cache-Control max-age must be valid integer");
        }
    }

    private static void validateProblemResponse(
        String prefix, int status, JsonNode respHeaders, JsonNode body, List<String> errors
    ) {
        if (!"application/problem+json".equals(respHeaders.path("Content-Type").asText(""))) {
            errors.add(prefix + ": error response must use Content-Type application/problem+json");
        }
        if (status == 503 && respHeaders.path("Retry-After").asText("").isBlank()) {
            errors.add(prefix + ": 503 response must include Retry-After header");
        }
        checkAllowedFields(prefix + ": ProblemDetails", body, PROBLEM_DETAILS_FIELDS, errors);
        checkRequiredFields(prefix + ": ProblemDetails", body,
            List.of("type", "title", "status", "code", "detail", "instance"), errors);
        if (body.path("status").asInt(-1) != status) {
            errors.add(prefix + ": ProblemDetails.status must match HTTP response status");
        }
        checkPattern(prefix, "ProblemDetails.code must match ^[a-z0-9_]+$",
            CODE_PATTERN, body.path("code").asText(""), errors);
        if (body.hasNonNull("errors")) {
            validateProblemFieldErrors(prefix, body.get("errors"), errors);
        }
    }

    private static void validateProblemFieldErrors(String prefix, JsonNode errsNode, List<String> errors) {
        if (!errsNode.isArray()) {
            errors.add(prefix + ": ProblemDetails.errors must be an array");
            return;
        }
        for (int i = 0; i < errsNode.size(); i++) {
            JsonNode item = errsNode.get(i);
            String errPrefix = prefix + " ProblemDetails.errors[" + i + "]";
            if (!item.isObject()) {
                errors.add(errPrefix + " must be an object");
                continue;
            }
            checkAllowedFields(errPrefix, item, FIELD_ERROR_FIELDS, errors);
            checkRequiredFields(errPrefix, item, List.of("field", "code", "message"), errors);
            if (item.path("field").asText("").isBlank()) {
                errors.add(errPrefix + ".field must be non-blank");
            }
            checkPattern(errPrefix, "code must match ^[a-z0-9_]+$",
                CODE_PATTERN, item.path("code").asText(""), errors);
            if (item.path("message").asText("").isBlank()) {
                errors.add(errPrefix + ".message must be non-blank");
            }
        }
    }

    private void validateAsyncInteraction(
        String prefix, JsonNode inter, JsonNode asyncApi, Schema grantChangedAvroSchema, List<String> errors
    ) {
        JsonNode meta = inter.path("metadata");
        String topic = meta.path("topic").asText("");
        String messageName = meta.path("messageName").asText("");
        String consumerGroup = meta.path("consumerGroup").asText("");
        String kafkaKey = meta.path("kafkaKey").asText("");

        JsonNode channel = findChannelByTopic(asyncApi, topic);
        if (channel == null) {
            errors.add(prefix + ": AsyncAPI topic '" + topic + "' not defined");
            return;
        }
        if (!channel.path("messages").has(messageName)) {
            errors.add(prefix + ": message '" + messageName + "' not bound on topic '" + topic + "'");
        }
        Set<String> validGroups = collectAllowedConsumerGroups(asyncApi, messageName);
        if (!validGroups.isEmpty() && !validGroups.contains(consumerGroup)) {
            errors.add(prefix + ": unexpected consumerGroup '" + consumerGroup + "' for " + messageName);
        }
        checkPattern(prefix, "kafkaKey must be UUID", UUID_PATTERN, kafkaKey, errors);

        JsonNode headers = meta.path("headers");
        validateKafkaHeaders(prefix, messageName, kafkaKey, headers, errors);

        JsonNode envelope = inter.path("contents").path("content");
        JsonNode msgSpec = asyncApi.path("components").path("messages").path(messageName);
        JsonNode envSchema = resolveRef(asyncApi, msgSpec.path("payload"));
        validateEnvelopeAndPayload(
            prefix, messageName, kafkaKey, headers, envelope, envSchema, asyncApi, grantChangedAvroSchema, errors);
    }

    private static void validateKafkaHeaders(
        String prefix, String messageName, String kafkaKey, JsonNode headers, List<String> errors
    ) {
        if (!headers.isObject()) {
            errors.add(prefix + ": metadata.headers must be an object");
            return;
        }
        checkAllowedFields(prefix + ": metadata.headers", headers, KAFKA_HEADER_KEYS, errors);
        for (String reqHeader : List.of("ce_id", "ce_specversion", "ce_type", "ce_source",
            "ce_time", "ce_subject", "traceparent", "correlationid", "dataclass", "tenant_id")) {
            if (headers.path(reqHeader).asText("").isBlank()) {
                errors.add(prefix + ": missing required CloudEvents header '" + reqHeader + "'");
            }
        }
        checkPattern(prefix, "ce_id must be UUID", UUID_PATTERN, headers.path("ce_id").asText(""), errors);
        checkMatches(prefix + ": ce_specversion must be '1.0'",
            "1.0", headers.path("ce_specversion").asText(""), errors);
        String expectedCeType = EXPECTED_CE_TYPES.get(messageName);
        if (expectedCeType != null) {
            checkMatches(prefix + ": ce_type must equal '" + expectedCeType + "'",
                expectedCeType, headers.path("ce_type").asText(""), errors);
        }
        checkMatches(prefix + ": ce_source must equal '" + CONSENT_REGISTRY_SOURCE + "'",
            CONSENT_REGISTRY_SOURCE, headers.path("ce_source").asText(""), errors);
        parseIsoInstant(prefix, "ce_time", headers.path("ce_time").asText(""), errors);
        checkMatches(prefix + ": kafkaKey must match ce_subject",
            kafkaKey, headers.path("ce_subject").asText(""), errors);
        checkPattern(prefix, "invalid W3C traceparent header",
            TRACEPARENT_PATTERN, headers.path("traceparent").asText(""), errors);
        checkLength(prefix, "correlationid header", headers.path("correlationid").asText(""), 8, 128, errors);
        checkPattern(prefix, "invalid tenant_id header",
            TENANT_ID_PATTERN, headers.path("tenant_id").asText(""), errors);
    }

    private void validateEnvelopeAndPayload(
        String prefix,
        String messageName,
        String kafkaKey,
        JsonNode headers,
        JsonNode envelope,
        JsonNode envSchema,
        JsonNode asyncApi,
        Schema grantChangedAvroSchema,
        List<String> errors
    ) {
        if (!envelope.isObject()) {
            errors.add(prefix + ": message contents.content must be object");
            return;
        }
        if (envSchema != null && envSchema.isObject()) {
            checkAllowedAndRequired(prefix + " envelope", envelope, envSchema, errors);
        }
        checkMatches(prefix + ": envelope.eventId must match ce_id",
            headers.path("ce_id").asText(""), envelope.path("eventId").asText(""), errors);
        checkMatches(prefix + ": envelope.eventType must equal '" + messageName + "'",
            messageName, envelope.path("eventType").asText(""), errors);
        checkMatches(prefix + ": envelope.subject must equal kafkaKey",
            kafkaKey, envelope.path("subject").asText(""), errors);
        checkMatches(prefix + ": envelope.tenantId must match tenant_id header",
            headers.path("tenant_id").asText(""), envelope.path("tenantId").asText(""), errors);
        String headerClass = headers.path("dataclass").asText("");
        String envClass = envelope.path("dataClassification").asText("");
        checkMatches(prefix + ": envelope.dataClassification must match dataclass header",
            headerClass, envClass, errors);
        if ("SafeguardChanged".equals(messageName) && (!"public".equals(headerClass) || !"public".equals(envClass))) {
            errors.add(prefix + ": SafeguardChanged must declare dataclass 'public'");
        }
        if (("RoamingGrantActive".equals(messageName) || "RoamingGrantRevoked".equals(messageName))
            && (!"pseudonymous".equals(headerClass) || !"pseudonymous".equals(envClass))) {
            errors.add(prefix + ": " + messageName + " must declare dataclass 'pseudonymous'");
        }

        JsonNode payload = envelope.path("payload");
        JsonNode payloadSchema = envSchema != null
            ? resolveRef(asyncApi, envSchema.path("properties").path("payload")) : null;
        if (payloadSchema != null && payloadSchema.isObject()) {
            checkAllowedAndRequired(prefix + " payload", payload, payloadSchema, errors);
        }

        switch (messageName) {
            case "RoamingGrantActive" -> validateGrantActivePayload(
                prefix, kafkaKey, envelope, payload, asyncApi, grantChangedAvroSchema, errors);
            case "RoamingGrantRevoked" -> validateGrantRevokedPayload(
                prefix, kafkaKey, envelope, payload, asyncApi, grantChangedAvroSchema, errors);
            case "SafeguardChanged" -> validateSafeguardPayload(prefix, kafkaKey, payload, errors);
            default -> errors.add(prefix + ": unsupported message validation for '" + messageName + "'");
        }
    }

    private void validateGrantActivePayload(
        String prefix, String kafkaKey, JsonNode envelope, JsonNode payload,
        JsonNode asyncApi, Schema grantChangedAvroSchema, List<String> errors
    ) {
        checkMatches(prefix + ": RoamingGrantActive payload.grantId must match kafkaKey",
            kafkaKey, payload.path("grantId").asText(""), errors);
        if (payload.path("version").asLong(0) < 1) {
            errors.add(prefix + ": RoamingGrantActive payload.version must be >= 1");
        }
        checkPattern(prefix, "RoamingGrantActive invalid driverRef",
            DRIVER_REF_PATTERN, payload.path("driverRef").asText(""), errors);
        validatePurposesAndCategories(prefix, payload, asyncApi, true, errors);
        verifyAvroProjection(prefix, envelope, grantChangedAvroSchema, errors);
    }

    private void validateGrantRevokedPayload(
        String prefix, String kafkaKey, JsonNode envelope, JsonNode payload,
        JsonNode asyncApi, Schema grantChangedAvroSchema, List<String> errors
    ) {
        checkMatches(prefix + ": RoamingGrantRevoked payload.grantId must match kafkaKey",
            kafkaKey, payload.path("grantId").asText(""), errors);
        if (payload.path("version").asLong(0) < 2) {
            errors.add(prefix + ": RoamingGrantRevoked payload.version must be >= 2");
        }
        checkPattern(prefix, "RoamingGrantRevoked invalid driverRef",
            DRIVER_REF_PATTERN, payload.path("driverRef").asText(""), errors);
        validatePurposesAndCategories(prefix, payload, asyncApi, false, errors);
        if (asyncApi != null) {
            Set<String> reasons = enumSet(
                asyncApi.path("components").path("schemas").path("RevocationReasonCode").path("enum"));
            checkEnum(prefix, "RoamingGrantRevoked invalid reasonCode",
                reasons, payload.path("reasonCode").asText(""), errors);
        }
        checkEnum(prefix, "RoamingGrantRevoked invalid initiatedBy",
            INITIATED_BY_VALUES, payload.path("initiatedBy").asText(""), errors);
        Instant revokedAt = parseIsoInstant(prefix, "revokedAt", payload.path("revokedAt").asText(""), errors);
        Instant deadline = parseIsoInstant(
            prefix, "propagationDeadlineAt", payload.path("propagationDeadlineAt").asText(""), errors);
        if (revokedAt != null && deadline != null
            && (deadline.isBefore(revokedAt) || Duration.between(revokedAt, deadline).toSeconds() > 900)) {
            long minutes = Duration.between(revokedAt, deadline).toMinutes();
            errors.add(prefix + ": propagationDeadlineAt exceeds 15-minute RC-REV-002 SLA (" + minutes + "m)");
        }
        verifyAvroProjection(prefix, envelope, grantChangedAvroSchema, errors);
    }

    private static void validateSafeguardPayload(
        String prefix, String kafkaKey, JsonNode payload, List<String> errors
    ) {
        checkMatches(prefix + ": SafeguardChanged payload.safeguardId must match kafkaKey",
            kafkaKey, payload.path("safeguardId").asText(""), errors);
        if (payload.path("version").asLong(0) < 1) {
            errors.add(prefix + ": SafeguardChanged payload.version must be >= 1");
        }
        checkPattern(prefix, "SafeguardChanged destinationCountry must be ISO-3166 alpha-2",
            COUNTRY_PATTERN, payload.path("destinationCountry").asText(""), errors);
        checkEnum(prefix, "SafeguardChanged invalid mechanism",
            SAFEGUARD_MECHANISMS, payload.path("mechanism").asText(""), errors);
        checkEnum(prefix, "SafeguardChanged invalid status",
            SAFEGUARD_STATUSES, payload.path("status").asText(""), errors);
        checkEnum(prefix, "SafeguardChanged invalid changeType",
            SAFEGUARD_CHANGE_TYPES, payload.path("changeType").asText(""), errors);
        if (payload.hasNonNull("boardNotificationDate")) {
            try {
                LocalDate.parse(payload.get("boardNotificationDate").asText());
            } catch (DateTimeParseException ex) {
                errors.add(prefix + ": SafeguardChanged invalid boardNotificationDate");
            }
        }
    }

    private void verifyAvroProjection(
        String prefix, JsonNode envelope, Schema grantChangedAvroSchema, List<String> errors
    ) {
        if (grantChangedAvroSchema == null) {
            return;
        }
        try {
            GenericRecord rec = toGrantChangedAvroRecord(envelope, grantChangedAvroSchema);
            if (!GenericData.get().validate(grantChangedAvroSchema, rec)) {
                errors.add(prefix + ": projected Avro ConsentGrantChangedV1 record failed validation");
            }
        } catch (RuntimeException ex) {
            errors.add(prefix + ": Avro projection error: " + ex.getMessage());
        }
    }

    private static void validatePurposesAndCategories(
        String prefix, JsonNode payload, JsonNode asyncApi, boolean requireCategories, List<String> errors
    ) {
        if (asyncApi == null) {
            return;
        }
        JsonNode aaSchemas = asyncApi.path("components").path("schemas");
        Set<String> validPurposes = enumSet(aaSchemas.path("PurposeCode").path("enum"));
        validateEnumArray(prefix, "payload.purposes", "PurposeCode",
            payload.path("purposes"), validPurposes, errors);
        if (requireCategories) {
            Set<String> validCategories = enumSet(aaSchemas.path("DataCategory").path("enum"));
            validateEnumArray(prefix, "payload.dataCategories", "DataCategory",
                payload.path("dataCategories"), validCategories, errors);
        }
    }

    private static void validateEnumArray(
        String prefix, String fieldLabel, String enumLabel, JsonNode arrayNode, Set<String> allowed, List<String> errors
    ) {
        if (!arrayNode.isArray() || arrayNode.isEmpty()) {
            errors.add(prefix + ": " + fieldLabel + " must be non-empty array");
            return;
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode item : arrayNode) {
            String val = item.asText("");
            checkEnum(prefix, "unknown " + enumLabel, allowed, val, errors);
            if (!seen.add(val)) {
                errors.add(prefix + ": duplicate value '" + val + "' in " + fieldLabel);
            }
        }
    }

    private static void checkPattern(
        String prefix, String msg, Pattern pattern, String val, List<String> errors
    ) {
        if (!pattern.matcher(val).matches()) {
            errors.add(prefix + ": " + msg);
        }
    }

    private static void checkLength(
        String prefix, String fieldLabel, String val, int min, int max, List<String> errors
    ) {
        if (val.length() < min || val.length() > max) {
            errors.add(prefix + ": " + fieldLabel + " length must be " + min + ".." + max);
        }
    }

    private static void checkEnum(
        String prefix, String msg, Set<String> allowed, String val, List<String> errors
    ) {
        if (!allowed.contains(val)) {
            errors.add(prefix + ": " + msg + " '" + val + "'");
        }
    }

    private static void checkMatches(String fullMsg, String expected, String actual, List<String> errors) {
        if (!expected.equals(actual)) {
            errors.add(fullMsg);
        }
    }

    private static void checkAllowedFields(
        String prefix, JsonNode obj, Set<String> allowed, List<String> errors
    ) {
        obj.fieldNames().forEachRemaining(f -> {
            if (!allowed.contains(f)) {
                errors.add(prefix + " unexpected field '" + f + "'");
            }
        });
    }

    private static void checkRequiredFields(
        String prefix, JsonNode obj, List<String> required, List<String> errors
    ) {
        for (String reqField : required) {
            if (!obj.has(reqField)) {
                errors.add(prefix + " missing required field '" + reqField + "'");
            }
        }
    }

    private static void checkAllowedAndRequired(
        String prefix, JsonNode target, JsonNode schema, List<String> errors
    ) {
        Set<String> props = new HashSet<>();
        schema.path("properties").fieldNames().forEachRemaining(props::add);
        if (!schema.path("additionalProperties").asBoolean(true) && !props.isEmpty()) {
            checkAllowedFields(prefix, target, props, errors);
        }
        List<String> req = new ArrayList<>();
        schema.path("required").forEach(r -> req.add(r.asText()));
        checkRequiredFields(prefix, target, req, errors);
    }

    private static JsonNode findChannelByTopic(JsonNode asyncApi, String topic) {
        if (asyncApi == null) {
            return null;
        }
        for (var entry : asyncApi.path("channels").properties()) {
            if (topic.equals(entry.getValue().path("address").asText(""))) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static Set<String> collectAllowedConsumerGroups(JsonNode asyncApi, String messageName) {
        Set<String> groups = new HashSet<>();
        for (var entry : asyncApi.path("operations").properties()) {
            JsonNode op = entry.getValue();
            if (!"receive".equals(op.path("action").asText(""))) {
                continue;
            }
            for (JsonNode m : op.path("messages")) {
                if (m.path("$ref").asText("").endsWith("/" + messageName)) {
                    groups.addAll(enumSet(op.path("bindings").path("kafka").path("groupId").path("enum")));
                    break;
                }
            }
        }
        return groups;
    }

    private static JsonNode resolveRef(JsonNode root, JsonNode node) {
        if (root == null || node == null || !node.has("$ref")) {
            return node;
        }
        String ref = node.get("$ref").asText("");
        if (!ref.startsWith("#/")) {
            return null;
        }
        JsonNode cur = root;
        for (String seg : ref.substring(2).split("/", -1)) {
            String key = seg.replace("~1", "/").replace("~0", "~");
            if (cur == null || !cur.isObject() || !cur.has(key)) {
                return null;
            }
            cur = cur.get(key);
        }
        return cur;
    }

    private static Instant parseIsoInstant(String prefix, String field, String value, List<String> errors) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ex) {
            errors.add(prefix + ": invalid ISO-8601 timestamp for " + field + " ('" + value + "')");
            return null;
        }
    }

    private void scanZeroPii(JsonNode node, String filename, String path, List<String> errors) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(e -> {
                String key = e.getKey();
                if (!isExemptStructuralKey(path, key)) {
                    for (String tok : splitTokens(key)) {
                        if (PII_KEY_TOKENS.contains(tok)) {
                            errors.add(filename + " (" + path + "): forbidden raw PII field '" + key + "'");
                        }
                    }
                }
                scanZeroPii(e.getValue(), filename, path + "." + key, errors);
            });
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                scanZeroPii(node.get(i), filename, path + "[" + i + "]", errors);
            }
        } else if (node.isTextual() && EMAIL_VALUE_PATTERN.matcher(node.asText()).find()) {
            errors.add(filename + " (" + path + "): forbidden raw email value detected");
        }
    }

    private static boolean isExemptStructuralKey(String path, String key) {
        if ("name".equals(key)) {
            return "$.consumer".equals(path)
                || "$.provider".equals(path)
                || PROVIDER_STATE_PATH.matcher(path).matches();
        }
        if ("messageName".equals(key)) {
            return INTERACTION_META_PATH.matcher(path).matches();
        }
        return false;
    }

    private static List<String> splitTokens(String identifier) {
        String spaced = identifier.replaceAll("([a-z0-9])([A-Z])", "$1_$2");
        List<String> tokens = new ArrayList<>();
        for (String part : spaced.toLowerCase().split("[^a-z0-9]+")) {
            if (!part.isBlank()) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private static Set<String> enumSet(JsonNode arrayNode) {
        Set<String> values = new HashSet<>();
        if (arrayNode != null && arrayNode.isArray()) {
            for (JsonNode item : arrayNode) {
                values.add(item.asText());
            }
        }
        return values;
    }

    private record ConsumerProviderPair(String consumer, String provider, String interactionType) {
    }
}
