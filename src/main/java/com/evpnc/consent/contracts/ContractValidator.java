package com.evpnc.consent.contracts;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLParser;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Validates OpenAPI 3.1.0, AsyncAPI 3.0.0, Draft 2020-12 JSON Schemas, cross-contract
 * enum/schema alignment, and hash-chained WORM audit logs for {@code EV_PnC_Consent_contracts}.
 */
public final class ContractValidator {

    public static final String DRAFT_2020_12 = "https://json-schema.org/draft/2020-12/schema";
    public static final String GENESIS_PREV_HASH = "0".repeat(64);

    private static final Set<String> PII_KEY_TOKENS = Set.of(
        "vin", "plate", "tckn", "vkn", "national", "phone", "msisdn",
        "mobile", "gsm", "email", "name", "address", "pan", "iban"
    );

    private static final Pattern TOPIC_PATTERN =
        Pattern.compile("^ev\\.[a-z0-9-]+\\.[a-z0-9-]+\\.v[0-9]+$");

    private static final List<String> REQUIRED_SCHEMA_FILES = List.of(
        "consent-receipt.schema.json",
        "decision.schema.json",
        "audit-record.schema.json"
    );

    private final ObjectMapper jsonMapper = new ObjectMapper();
    private final YAMLFactory yamlFactory = new YAMLFactory();

    /**
     * Parses strict YAML text, rejecting duplicate mapping keys and tab characters.
     *
     * @param yamlText YAML document string
     * @return parsed JsonNode tree
     * @throws IOException on syntax error, duplicate key, or tab indentation
     */
    public JsonNode parseStrictYaml(String yamlText) throws IOException {
        if (yamlText.contains("\t")) {
            throw new IOException("YAML contains forbidden tab indentation");
        }
        try (YAMLParser parser = yamlFactory.createParser(yamlText)) {
            parser.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            JsonNode tree = jsonMapper.readTree(parser);
            if (tree == null) {
                throw new IOException("YAML document is empty");
            }
            return tree;
        }
    }

    /**
     * Runs all contract validations across JSON Schemas, OpenAPI, AsyncAPI, and Avro.
     *
     * @param repoRoot repository root path
     * @return list of validation errors (empty if valid)
     */
    public List<String> validateAll(Path repoRoot) {
        List<String> errors = new ArrayList<>();
        Map<String, JsonNode> schemas = new LinkedHashMap<>();
        errors.addAll(validateJsonSchemas(repoRoot.resolve("schemas"), schemas));

        JsonNode openApi = loadContractYaml(repoRoot.resolve("openapi/consent-v1.yaml"),
            "openapi/consent-v1.yaml", errors);
        if (openApi != null) {
            errors.addAll(validateOpenApiContract(openApi));
        }

        JsonNode asyncApi = loadContractYaml(repoRoot.resolve("asyncapi/roaming-consent-events-v1.yaml"),
            "asyncapi/roaming-consent-events-v1.yaml", errors);
        if (asyncApi != null) {
            errors.addAll(validateAsyncApiContract(asyncApi));
        }

        if (openApi != null && asyncApi != null && !schemas.isEmpty()) {
            errors.addAll(validateCrossContractAlignment(openApi, asyncApi, schemas));
        }

        AvroCompatibilityValidator avro = new AvroCompatibilityValidator();
        errors.addAll(avro.validate(repoRoot));

        AvroJava26Codegen codegen = new AvroJava26Codegen();
        errors.addAll(codegen.verifyUpToDate(repoRoot));

        ApicurioCompatibilityChecker apicurio = new ApicurioCompatibilityChecker();
        errors.addAll(apicurio.validate(repoRoot, asyncApi));
        String apicurioUrl = System.getenv("APICURIO_REGISTRY_URL");
        if (apicurioUrl != null && !apicurioUrl.isBlank()) {
            try {
                errors.addAll(apicurio.checkRemoteCompatibility(URI.create(apicurioUrl.trim()), repoRoot));
            } catch (IllegalArgumentException ex) {
                errors.add("Invalid APICURIO_REGISTRY_URL: " + ex.getMessage());
            }
        }

        PactContractValidator pactValidator = new PactContractValidator();
        errors.addAll(pactValidator.validate(repoRoot, openApi, asyncApi, schemas));
        return errors;
    }

    private JsonNode loadContractYaml(Path file, String label, List<String> errors) {
        if (!Files.isRegularFile(file)) {
            errors.add("Missing file: " + label);
            return null;
        }
        try {
            return parseStrictYaml(Files.readString(file));
        } catch (IOException ex) {
            errors.add(label + " YAML parse error: " + ex.getMessage());
            return null;
        }
    }

    /**
     * Validates all required Draft 2020-12 JSON Schemas under {@code schemasDir}.
     *
     * @param schemasDir directory containing {@code *.schema.json}
     * @param loaded out-map populated with parsed schema nodes
     * @return list of error messages
     */
    public List<String> validateJsonSchemas(Path schemasDir, Map<String, JsonNode> loaded) {
        List<String> errors = new ArrayList<>();
        if (!Files.isDirectory(schemasDir)) {
            errors.add("Missing schemas directory: " + schemasDir);
            return errors;
        }
        for (String name : REQUIRED_SCHEMA_FILES) {
            Path p = schemasDir.resolve(name);
            if (!Files.isRegularFile(p)) {
                errors.add("Missing required JSON Schema: " + name);
                continue;
            }
            JsonNode doc;
            try {
                doc = jsonMapper.readTree(Files.readString(p));
            } catch (IOException ex) {
                errors.add(name + ": invalid JSON: " + ex.getMessage());
                continue;
            }
            if (!doc.isObject()) {
                errors.add(name + ": root must be JSON object");
                continue;
            }
            loaded.put(name, doc);
            if (!DRAFT_2020_12.equals(doc.path("$schema").asText(""))) {
                errors.add(name + ": $schema must be '" + DRAFT_2020_12 + "'");
            }
            if (doc.path("$id").asText("").isEmpty()) {
                errors.add(name + ": missing non-empty $id");
            }
            if (doc.path("title").asText("").isEmpty()) {
                errors.add(name + ": missing non-empty title");
            }
            if (!"object".equals(doc.path("type").asText(""))) {
                errors.add(name + ": root type must be 'object'");
            }
            if (!doc.has("additionalProperties") || doc.get("additionalProperties").asBoolean(true)) {
                errors.add(name + ": root schema must enforce additionalProperties: false");
            }
            checkRefsAndPatterns(doc, name, errors);
        }

        JsonNode receipt = loaded.get("consent-receipt.schema.json");
        if (receipt != null) {
            Set<String> req = stringSet(receipt.path("required"));
            for (String f : List.of("schemaVersion", "receiptId", "grantId",
                "piiPrincipal", "piiControllers", "services", "jws")) {
                if (!req.contains(f)) {
                    errors.add("consent-receipt.schema.json: missing required ISO 27560/JWS field '" + f + "'");
                }
            }
        }

        JsonNode decision = loaded.get("decision.schema.json");
        if (decision != null) {
            Set<String> outcomeEnum = stringSet(decision.path("properties").path("outcome").path("enum"));
            if (!Set.of("PERMIT", "DENY").equals(outcomeEnum)) {
                errors.add("decision.schema.json: outcome enum must be ['PERMIT', 'DENY']");
            }
            if (!stringSet(decision.path("required")).contains("ttlSeconds")) {
                errors.add("decision.schema.json: ttlSeconds must be required");
            }
            if (!decision.has("allOf") || decision.get("allOf").isEmpty()) {
                errors.add("decision.schema.json: missing conditional PERMIT/DENY invariant under allOf");
            }
        }

        JsonNode audit = loaded.get("audit-record.schema.json");
        if (audit != null) {
            Set<String> req = stringSet(audit.path("required"));
            for (String f : List.of("sequenceNumber", "payloadDigestSha256",
                "hashAlgorithm", "prevHash", "recordHash", "wormAnchor")) {
                if (!req.contains(f)) {
                    errors.add("audit-record.schema.json: missing hash-chain required field '" + f + "'");
                }
            }
        }
        return errors;
    }

    /**
     * Validates the OpenAPI 3.1.0 specification against EV_PnC_Consent contract invariants.
     *
     * @param spec parsed OpenAPI YAML root
     * @return list of error messages
     */
    public List<String> validateOpenApiContract(JsonNode spec) {
        List<String> errors = new ArrayList<>();
        if (!spec.isObject()) {
            return List.of("openapi/consent-v1.yaml: root must be a YAML mapping");
        }
        if (!"3.1.0".equals(spec.path("openapi").asText(""))) {
            errors.add("openapi/consent-v1.yaml: expected openapi '3.1.0'");
        }
        if (!DRAFT_2020_12.equals(spec.path("jsonSchemaDialect").asText(""))) {
            errors.add("openapi/consent-v1.yaml: jsonSchemaDialect must be '" + DRAFT_2020_12 + "'");
        }

        JsonNode info = spec.path("info");
        if (info.path("title").asText("").isEmpty() || info.path("version").asText("").isEmpty()) {
            errors.add("openapi/consent-v1.yaml: info.title and info.version are required");
        }
        String desc = info.path("description").asText("");
        for (String reqId : List.of("RC-GATE-001", "RC-GATE-003", "RC-REV-001", "RC-REC-001")) {
            if (!desc.contains(reqId)) {
                errors.add("openapi/consent-v1.yaml: info.description missing requirement '" + reqId + "'");
            }
        }
        if (spec.path("servers").isEmpty()) {
            errors.add("openapi/consent-v1.yaml: servers must be non-empty");
        }

        checkRefsAndPatterns(spec, "openapi/consent-v1.yaml", errors);

        JsonNode components = spec.path("components");
        JsonNode secSchemes = components.path("securitySchemes");
        for (String scheme : List.of("oauth2Client", "bearerJwt", "mutualTls")) {
            if (!secSchemes.has(scheme)) {
                errors.add("openapi/consent-v1.yaml: missing securityScheme '" + scheme + "'");
            }
        }

        Set<String> oauthScopes = new HashSet<>();
        JsonNode flows = secSchemes.path("oauth2Client").path("flows");
        if (flows.isObject()) {
            for (JsonNode flow : flows) {
                if (flow.path("scopes").isObject()) {
                    flow.path("scopes").fieldNames().forEachRemaining(oauthScopes::add);
                }
            }
        }

        JsonNode schemas = components.path("schemas");
        JsonNode pd = schemas.get("ProblemDetails");
        if (pd == null || !pd.isObject()) {
            errors.add("openapi/consent-v1.yaml: missing ProblemDetails schema");
        } else {
            if (pd.path("additionalProperties").asBoolean(true)) {
                errors.add("openapi/consent-v1.yaml: ProblemDetails must enforce additionalProperties: false");
            }
            Set<String> pdReq = stringSet(pd.path("required"));
            for (String f : List.of("type", "title", "status", "code", "detail", "instance")) {
                if (!pdReq.contains(f)) {
                    errors.add("openapi/consent-v1.yaml: ProblemDetails missing required field '" + f + "'");
                }
            }
        }

        Map<String, Set<String>> expectedOps = new LinkedHashMap<>();
        expectedOps.put("/v1/grants", Set.of("get", "post"));
        expectedOps.put("/v1/grants/{grantId}", Set.of("get"));
        expectedOps.put("/v1/grants/{grantId}/revoke", Set.of("post"));
        expectedOps.put("/v1/grants/{grantId}/receipt", Set.of("get"));
        expectedOps.put("/v1/decisions/evaluate", Set.of("post"));
        expectedOps.put("/v1/safeguards", Set.of("get", "post"));
        expectedOps.put("/v1/safeguards/{safeguardId}", Set.of("get", "patch"));
        expectedOps.put("/v1/notices", Set.of("get", "post"));
        expectedOps.put("/v1/notices/{noticeId}", Set.of("get"));
        expectedOps.put("/v1/rights-requests", Set.of("get", "post"));
        expectedOps.put("/v1/rights-requests/{requestId}", Set.of("get", "patch"));
        expectedOps.put("/v1/rights-requests/{requestId}/resolve", Set.of("post"));
        expectedOps.put("/v1/propagation/tasks", Set.of("get"));
        expectedOps.put("/v1/propagation/dispatch", Set.of("post"));
        expectedOps.put("/v1/propagation/tasks/{taskId}/ack", Set.of("post"));

        Set<String> idempotencyOps = Set.of(
            "POST:/v1/grants",
            "POST:/v1/grants/{grantId}/revoke",
            "POST:/v1/safeguards",
            "PATCH:/v1/safeguards/{safeguardId}",
            "POST:/v1/notices",
            "POST:/v1/rights-requests",
            "PATCH:/v1/rights-requests/{requestId}",
            "POST:/v1/rights-requests/{requestId}/resolve",
            "POST:/v1/propagation/dispatch",
            "POST:/v1/propagation/tasks/{taskId}/ack"
        );

        if (!Set.of("ACTIVE", "SUPERSEDED", "WITHDRAWN").equals(
            stringSet(schemas.path("NoticeStatus").path("enum")))) {
            errors.add("openapi/consent-v1.yaml: NoticeStatus enum mismatch");
        }
        if (!Set.of("PENDING", "DELIVERED", "FAILED_RETRYABLE", "DEAD_LETTER").equals(
            stringSet(schemas.path("PropagationStatus").path("enum")))) {
            errors.add("openapi/consent-v1.yaml: PropagationStatus enum mismatch");
        }
        Set<String> rightsTypes = stringSet(schemas.path("RightsRequestType").path("enum"));
        for (String rt : List.of("ACCESS", "RECTIFICATION", "ERASURE", "WITHDRAWAL", "OBJECTION")) {
            if (!rightsTypes.contains(rt)) {
                errors.add("openapi/consent-v1.yaml: RightsRequestType missing '" + rt + "'");
            }
        }

        JsonNode paths = spec.path("paths");
        for (Map.Entry<String, Set<String>> entry : expectedOps.entrySet()) {
            JsonNode pathItem = paths.get(entry.getKey());
            if (pathItem == null || !pathItem.isObject()) {
                errors.add("openapi/consent-v1.yaml: missing required path '" + entry.getKey() + "'");
                continue;
            }
            for (String m : entry.getValue()) {
                if (!pathItem.has(m)) {
                    errors.add("openapi/consent-v1.yaml: missing " + m.toUpperCase() + " on '" + entry.getKey() + "'");
                }
            }
        }

        Set<String> seenOpIds = new HashSet<>();
        Iterator<Map.Entry<String, JsonNode>> pathIt = paths.properties().iterator();
        while (pathIt.hasNext()) {
            Map.Entry<String, JsonNode> pathEntry = pathIt.next();
            String pathKey = pathEntry.getKey();
            JsonNode pathItem = pathEntry.getValue();
            if (!pathItem.isObject()) {
                continue;
            }
            for (String method : List.of("get", "post", "put", "patch", "delete")) {
                if (!pathItem.has(method)) {
                    continue;
                }
                JsonNode op = pathItem.get(method);
                String opId = op.path("operationId").asText("");
                if (opId.isEmpty()) {
                    errors.add("openapi/consent-v1.yaml: " + method.toUpperCase() + " "
                        + pathKey + " missing operationId");
                } else if (!seenOpIds.add(opId)) {
                    errors.add("openapi/consent-v1.yaml: duplicate operationId '" + opId + "'");
                }

                JsonNode opSec = op.has("security") ? op.get("security") : spec.path("security");
                if (opSec.isEmpty()) {
                    errors.add("openapi/consent-v1.yaml: " + opId + " missing security declaration");
                }
                for (JsonNode reqMap : opSec) {
                    Iterator<Map.Entry<String, JsonNode>> secIt = reqMap.properties().iterator();
                    while (secIt.hasNext()) {
                        Map.Entry<String, JsonNode> s = secIt.next();
                        if (!secSchemes.has(s.getKey())) {
                            errors.add("openapi/consent-v1.yaml: " + opId
                                + " references unknown securityScheme '" + s.getKey() + "'");
                        }
                        if ("oauth2Client".equals(s.getKey())) {
                            if (s.getValue().isEmpty()) {
                                errors.add("openapi/consent-v1.yaml: " + opId
                                    + " oauth2Client must declare explicit scope");
                            }
                            for (JsonNode scope : s.getValue()) {
                                if (!oauthScopes.contains(scope.asText())) {
                                    errors.add("openapi/consent-v1.yaml: " + opId
                                        + " uses undeclared scope '" + scope.asText() + "'");
                                }
                            }
                        }
                    }
                }

                Map<String, JsonNode> headers = new HashMap<>();
                for (JsonNode param : op.path("parameters")) {
                    JsonNode resolved = param.has("$ref")
                        ? resolveJsonPointer(spec, param.get("$ref").asText())
                        : param;
                    if (resolved != null && "header".equals(resolved.path("in").asText(""))) {
                        headers.put(resolved.path("name").asText(""), resolved);
                    }
                }
                JsonNode tenantHdr = headers.get("X-Tenant-Id");
                if (tenantHdr == null || !tenantHdr.path("required").asBoolean(false)) {
                    errors.add("openapi/consent-v1.yaml: " + opId + " must require 'X-Tenant-Id' header");
                }
                if (idempotencyOps.contains(method.toUpperCase() + ":" + pathKey)) {
                    JsonNode idemHdr = headers.get("Idempotency-Key");
                    if (idemHdr == null || !idemHdr.path("required").asBoolean(false)) {
                        errors.add("openapi/consent-v1.yaml: " + opId + " must require 'Idempotency-Key' header");
                    }
                }

                List<String> reqCodes = new ArrayList<>(List.of("400", "401", "403", "429", "500"));
                if ("/v1/decisions/evaluate".equals(pathKey)) {
                    reqCodes.add("503");
                }
                JsonNode responses = op.path("responses");
                for (String code : reqCodes) {
                    if (!responses.has(code)) {
                        errors.add("openapi/consent-v1.yaml: " + opId + " missing problem response '" + code + "'");
                        continue;
                    }
                    JsonNode respObj = responses.get(code);
                    if (respObj.has("$ref")) {
                        respObj = resolveJsonPointer(spec, respObj.get("$ref").asText());
                    }
                    JsonNode prob = respObj != null
                        ? respObj.path("content").path("application/problem+json")
                        : null;
                    if (prob == null || prob.isMissingNode()) {
                        errors.add("openapi/consent-v1.yaml: " + opId
                            + " status " + code + " must use application/problem+json");
                    } else if (!"#/components/schemas/ProblemDetails".equals(
                        prob.path("schema").path("$ref").asText(""))) {
                        errors.add("openapi/consent-v1.yaml: " + opId
                            + " status " + code + " must reference ProblemDetails");
                    }
                }
            }
        }
        return errors;
    }

    /**
     * Validates AsyncAPI 3.0.0 channels, Kafka bindings, CloudEvents headers, and PII key hygiene.
     *
     * @param spec parsed AsyncAPI YAML root
     * @return list of error messages
     */
    public List<String> validateAsyncApiContract(JsonNode spec) {
        List<String> errors = new ArrayList<>();
        if (!spec.isObject()) {
            return List.of("asyncapi/roaming-consent-events-v1.yaml: root must be a YAML mapping");
        }
        if (!"3.0.0".equals(spec.path("asyncapi").asText(""))) {
            errors.add("asyncapi/roaming-consent-events-v1.yaml: expected asyncapi '3.0.0'");
        }
        JsonNode info = spec.path("info");
        if (info.path("title").asText("").isEmpty() || info.path("version").asText("").isEmpty()) {
            errors.add("asyncapi/roaming-consent-events-v1.yaml: info.title and info.version required");
        }
        JsonNode servers = spec.path("servers");
        if (!servers.isObject() || servers.isEmpty()) {
            errors.add("asyncapi/roaming-consent-events-v1.yaml: servers must be non-empty");
        } else {
            servers.properties().forEach(e -> {
                String proto = e.getValue().path("protocol").asText("");
                if (!"kafka".equals(proto) && !"kafka-secure".equals(proto)) {
                    errors.add("asyncapi server '" + e.getKey() + "': protocol must be kafka or kafka-secure");
                }
            });
        }

        checkRefsAndPatterns(spec, "asyncapi/roaming-consent-events-v1.yaml", errors);

        Set<String> addresses = new HashSet<>();
        spec.path("channels").properties().forEach(e -> {
            String chName = e.getKey();
            JsonNode ch = e.getValue();
            String addr = ch.path("address").asText("");
            addresses.add(addr);
            if (!TOPIC_PATTERN.matcher(addr).matches()) {
                errors.add("asyncapi channel '" + chName + "': invalid topic '" + addr + "'");
            }
            JsonNode kbind = ch.path("bindings").path("kafka");
            if (!addr.equals(kbind.path("topic").asText(""))) {
                errors.add("asyncapi channel '" + chName + "': kafka binding topic != address");
            }
            int parts = kbind.path("partitions").asInt(0);
            if (parts != 6 && parts != 12 && parts != 24) {
                errors.add("asyncapi channel '" + chName + "': partitions must be 6, 12, or 24");
            }
            if (kbind.path("replicas").asInt(0) < 3) {
                errors.add("asyncapi channel '" + chName + "': replicas must be >= 3");
            }
            JsonNode tcfg = kbind.path("topicConfiguration");
            if (tcfg.path("min.insync.replicas").asInt(0) < 2) {
                errors.add("asyncapi channel '" + chName + "': min.insync.replicas must be >= 2");
            }
            Set<String> cleanup = stringSet(tcfg.path("cleanup.policy"));
            if (cleanup.contains("compact")) {
                for (String reqCfg : List.of("segment.ms", "max.compaction.lag.ms", "delete.retention.ms")) {
                    if (!tcfg.has(reqCfg)) {
                        errors.add("asyncapi channel '" + chName + "': compacted topic missing '" + reqCfg + "'");
                    }
                }
            }
            if (cleanup.contains("delete") && tcfg.path("retention.ms").asLong(0) < 2592000000L) {
                errors.add("asyncapi channel '" + chName + "': delete topic retention.ms must be >= 2592000000");
            }
        });

        for (String reqTopic : List.of("ev.consent.grant-changed.v1",
            "ev.consent.grant-event-logged.v1", "ev.consent.decision-logged.v1",
            "ev.consent.guest-adhoc-changed.v1", "ev.consent.eudi-pid-changed.v1",
            "ev.consent.data-act-share-changed.v1")) {
            if (!addresses.contains(reqTopic)) {
                errors.add("asyncapi: missing required channel topic '" + reqTopic + "'");
            }
        }

        JsonNode components = spec.path("components");
        JsonNode messages = components.path("messages");
        List<String> reqMsgs = List.of(
            "RoamingGrantActive", "RoamingGrantRevoked", "SafeguardChanged",
            "NoticePublished", "RightsRequestChanged", "RevocationPropagationStatusChanged",
            "GrantEventLogged", "DecisionLogged",
            "GuestAdHocChanged", "EudiPidChanged", "DataActShareChanged"
        );
        for (String reqMsg : reqMsgs) {
            if (!messages.has(reqMsg)) {
                errors.add("asyncapi: missing required message '" + reqMsg + "'");
                continue;
            }
            JsonNode msg = messages.get(reqMsg);
            JsonNode hdr = derefNode(spec, msg.path("headers"));
            Set<String> hdrReq = hdr != null ? stringSet(hdr.path("required")) : Set.of();
            for (String hf : List.of("ce_id", "ce_type", "ce_source", "ce_time",
                "ce_subject", "traceparent", "correlationid", "dataclass", "tenant_id")) {
                if (!hdrReq.contains(hf)) {
                    errors.add("asyncapi message '" + reqMsg + "': headers missing required '" + hf + "'");
                }
            }
            JsonNode env = derefNode(spec, msg.path("payload"));
            if (env == null || env.path("additionalProperties").asBoolean(true)) {
                errors.add("asyncapi message '" + reqMsg + "': envelope must set additionalProperties: false");
            } else {
                Set<String> envReq = stringSet(env.path("required"));
                for (String ef : List.of("eventId", "eventType", "eventVersion", "specVersion",
                    "occurredAt", "source", "subject", "tenantId", "correlationId",
                    "dataClassification", "payload")) {
                    if (!envReq.contains(ef)) {
                        errors.add("asyncapi message '" + reqMsg + "': envelope missing '" + ef + "'");
                    }
                }
            }
            String keyRef = msg.path("bindings").path("kafka").path("key").path("$ref").asText("");
            if (keyRef.isEmpty()) {
                errors.add("asyncapi message '" + reqMsg + "': missing kafka key binding schema");
            } else {
                String keyName = keyRef.substring(keyRef.lastIndexOf('/') + 1);
                String[] parts = keyName.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                    .toLowerCase().split("[^a-z0-9]+");
                for (String tok : parts) {
                    if (PII_KEY_TOKENS.contains(tok)) {
                        errors.add("asyncapi message '" + reqMsg
                            + "': PII token detected in Kafka key '" + keyName + "'");
                    }
                }
            }
        }

        Set<String> published = new HashSet<>();
        Set<String> consumed = new HashSet<>();
        spec.path("operations").properties().forEach(e -> {
            JsonNode op = e.getValue();
            String action = op.path("action").asText("");
            if (!"send".equals(action) && !"receive".equals(action)) {
                errors.add("asyncapi operation '" + e.getKey() + "': action must be send or receive");
            }
            for (JsonNode m : op.path("messages")) {
                String ref = m.path("$ref").asText("");
                String name = ref.substring(ref.lastIndexOf('/') + 1);
                if ("send".equals(action)) {
                    published.add(name);
                } else if ("receive".equals(action)) {
                    consumed.add(name);
                }
            }
        });
        for (String reqMsg : reqMsgs) {
            if (!published.contains(reqMsg)) {
                errors.add("asyncapi: '" + reqMsg + "' has no 'send' operation");
            }
            if (!consumed.contains(reqMsg)) {
                errors.add("asyncapi: '" + reqMsg + "' has no 'receive' operation");
            }
        }
        return errors;
    }

    /**
     * Verifies shared enum values and object properties align across OpenAPI, AsyncAPI, and JSON Schemas.
     *
     * @param openApi parsed OpenAPI root
     * @param asyncApi parsed AsyncAPI root
     * @param schemas loaded JSON Schemas by filename
     * @return list of error messages
     */
    public List<String> validateCrossContractAlignment(
        JsonNode openApi, JsonNode asyncApi, Map<String, JsonNode> schemas
    ) {
        List<String> errors = new ArrayList<>();
        JsonNode oaSchemas = openApi.path("components").path("schemas");
        JsonNode aaSchemas = asyncApi.path("components").path("schemas");

        for (String enumName : List.of(
            "PurposeCode", "DataCategory", "ConsentSource", "NoticeStatus",
            "RightsRequestType", "RightsRequestStatus", "PropagationStatus", "RevocationReasonCode"
        )) {
            JsonNode oaEnum = oaSchemas.path(enumName).path("enum");
            JsonNode aaEnum = aaSchemas.path(enumName).path("enum");
            if (!oaEnum.equals(aaEnum)) {
                errors.add("Cross-contract enum mismatch for '" + enumName + "'");
            }
        }

        compareSchemaAndOpenApi(schemas.get("consent-receipt.schema.json"),
            oaSchemas.get("ConsentReceipt"), "ConsentReceipt", errors);
        compareSchemaAndOpenApi(schemas.get("decision.schema.json"),
            oaSchemas.get("DecisionResponse"), "DecisionResponse", errors);
        return errors;
    }

    /**
     * Computes deterministic SHA-256 chain hash for an audit record.
     *
     * @param record audit record node
     * @return lowercase hex SHA-256 digest
     */
    public String computeAuditRecordHash(JsonNode record) {
        String canonical = String.join("|",
            record.path("tenantId").asText(""),
            record.path("sequenceNumber").asText(""),
            record.path("eventId").asText(""),
            record.path("eventType").asText(""),
            record.path("aggregateId").asText(""),
            record.path("occurredAt").asText(""),
            record.path("payloadDigestSha256").asText(""),
            record.path("prevHash").asText("")
        );
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * Verifies monotonic sequences, prevHash chain linkage, and SHA-256 digests on audit records.
     *
     * @param records ordered list of audit record JSON nodes
     * @return list of error messages
     */
    public List<String> verifyAuditChain(List<JsonNode> records) {
        List<String> errors = new ArrayList<>();
        String expectedPrev = GENESIS_PREV_HASH;
        for (int i = 0; i < records.size(); i++) {
            JsonNode rec = records.get(i);
            long expectedSeq = i + 1L;
            if (rec.path("sequenceNumber").asLong(-1) != expectedSeq) {
                errors.add("$[" + i + "]: expected sequenceNumber " + expectedSeq);
            }
            if (!expectedPrev.equals(rec.path("prevHash").asText(""))) {
                errors.add("$[" + i + "]: broken prevHash link");
            }
            String expectedHash = computeAuditRecordHash(rec);
            if (!expectedHash.equals(rec.path("recordHash").asText(""))) {
                errors.add("$[" + i + "]: tampered recordHash");
            }
            expectedPrev = rec.path("recordHash").asText("");
        }
        return errors;
    }

    private static void compareSchemaAndOpenApi(
        JsonNode jsonSchema, JsonNode oaSchema, String name, List<String> errors
    ) {
        if (jsonSchema == null || oaSchema == null) {
            return;
        }
        if (!stringSet(jsonSchema.path("required")).equals(stringSet(oaSchema.path("required")))) {
            errors.add("Cross-contract mismatch: OpenAPI " + name + " required fields differ");
        }
        Set<String> jsProps = new HashSet<>();
        jsonSchema.path("properties").fieldNames().forEachRemaining(jsProps::add);
        Set<String> oaProps = new HashSet<>();
        oaSchema.path("properties").fieldNames().forEachRemaining(oaProps::add);
        if (!jsProps.equals(oaProps)) {
            errors.add("Cross-contract mismatch: OpenAPI " + name + " properties differ");
        }
    }

    private void checkRefsAndPatterns(JsonNode root, String docName, List<String> errors) {
        walkNode(root, "$", root, docName, errors);
    }

    private void walkNode(JsonNode cur, String path, JsonNode root, String docName, List<String> errors) {
        if (cur == null) {
            return;
        }
        if (cur.isObject()) {
            if (cur.has("$ref")) {
                String ref = cur.get("$ref").asText("");
                if (resolveJsonPointer(root, ref) == null) {
                    errors.add(docName + " (" + path + "): Dangling $ref '" + ref + "'");
                }
            }
            if (cur.has("pattern") && cur.get("pattern").isTextual()) {
                String pat = cur.get("pattern").asText();
                try {
                    Pattern.compile(pat);
                } catch (PatternSyntaxException ex) {
                    errors.add(docName + " (" + path + "): invalid regex '" + pat + "'");
                }
            }
            cur.properties().forEach(e ->
                walkNode(e.getValue(), path + "." + e.getKey(), root, docName, errors));
        } else if (cur.isArray()) {
            for (int i = 0; i < cur.size(); i++) {
                walkNode(cur.get(i), path + "[" + i + "]", root, docName, errors);
            }
        }
    }

    private JsonNode derefNode(JsonNode root, JsonNode node) {
        if (node != null && node.has("$ref")) {
            return resolveJsonPointer(root, node.get("$ref").asText(""));
        }
        return node;
    }

    private static JsonNode resolveJsonPointer(JsonNode root, String ref) {
        if (ref == null || !ref.startsWith("#/")) {
            return null;
        }
        String[] segments = ref.substring(2).split("/", -1);
        JsonNode cur = root;
        for (String seg : segments) {
            String unescaped = seg.replace("~1", "/").replace("~0", "~");
            if (cur == null || !cur.isObject() || !cur.has(unescaped)) {
                return null;
            }
            cur = cur.get(unescaped);
        }
        return cur;
    }

    private static Set<String> stringSet(JsonNode arrayNode) {
        Set<String> set = new HashSet<>();
        if (arrayNode != null && arrayNode.isArray()) {
            for (JsonNode item : arrayNode) {
                set.add(item.asText());
            }
        }
        return set;
    }
}
