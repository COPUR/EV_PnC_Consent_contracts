package com.evpnc.consent.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.BinaryDecoder;
import org.apache.avro.io.BinaryEncoder;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Consumer-driven Pact V4 verification tests for {@code EV_PNC_ocpi-emsp} and
 * {@code EV_PNC_hub-gateway} (CON-24 / CON-6).
 */
class PactContractValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static Path repoRoot() {
        String prop = System.getProperty("contracts.root", ".");
        return Path.of(prop).toAbsolutePath().normalize();
    }

    private static LoadedContracts loadContracts() throws IOException {
        ContractValidator cv = new ContractValidator();
        JsonNode openApi = cv.parseStrictYaml(
            Files.readString(repoRoot().resolve("openapi/consent-v1.yaml"), StandardCharsets.UTF_8));
        JsonNode asyncApi = cv.parseStrictYaml(
            Files.readString(repoRoot().resolve("asyncapi/roaming-consent-events-v1.yaml"), StandardCharsets.UTF_8));
        Map<String, JsonNode> schemas = new LinkedHashMap<>();
        assertEquals(List.of(), cv.validateJsonSchemas(repoRoot().resolve("schemas"), schemas));
        Schema avro = new Schema.Parser().parse(
            Files.readString(repoRoot().resolve("avro/ev.consent.grant-changed.v1.avsc"), StandardCharsets.UTF_8));
        return new LoadedContracts(openApi, asyncApi, schemas, avro);
    }

    @Test
    void validateAllPactFixturesPassCleanly() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();
        List<String> errors = validator.validate(
            repoRoot(), contracts.openApi(), contracts.asyncApi(), contracts.schemas());
        assertEquals(List.of(), errors, () -> "Pact validation errors: " + errors);
    }

    @Test
    void bothConsumersCoverRequiredHttpAndEventScenarios() throws IOException {
        Path pactsDir = repoRoot().resolve("pacts");

        JsonNode emspDecision = JSON.readTree(
            Files.readString(pactsDir.resolve("EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json")));
        assertEquals("EV_PNC_ocpi-emsp", emspDecision.path("consumer").path("name").asText());
        assertEquals("EV_PnC_Consent_decision", emspDecision.path("provider").path("name").asText());
        Set<String> emspReasons = collectDecisionReasons(emspDecision);
        assertTrue(emspReasons.containsAll(Set.of(
            "GRANT_AND_SAFEGUARD_VALID", "GRANT_REVOKED", "NO_ACTIVE_GRANT")));
        Set<Integer> emspStatuses = collectResponseStatuses(emspDecision);
        assertTrue(emspStatuses.containsAll(Set.of(200, 403, 503)));

        JsonNode emspRegistry = JSON.readTree(
            Files.readString(pactsDir.resolve("EV_PNC_ocpi-emsp-EV_PnC_Consent_registry.pact.json")));
        assertEquals("EV_PNC_ocpi-emsp", emspRegistry.path("consumer").path("name").asText());
        assertEquals("EV_PnC_Consent_registry", emspRegistry.path("provider").path("name").asText());
        assertTrue(collectMessageNames(emspRegistry).containsAll(
            Set.of("RoamingGrantActive", "RoamingGrantRevoked")));
        assertTrue(collectConsumerGroups(emspRegistry).contains("ocpi-emsp-token-sync"));

        JsonNode hubDecision = JSON.readTree(
            Files.readString(pactsDir.resolve("EV_PNC_hub-gateway-EV_PnC_Consent_decision.pact.json")));
        assertEquals("EV_PNC_hub-gateway", hubDecision.path("consumer").path("name").asText());
        assertEquals("EV_PnC_Consent_decision", hubDecision.path("provider").path("name").asText());
        Set<String> hubReasons = collectDecisionReasons(hubDecision);
        assertTrue(hubReasons.containsAll(Set.of(
            "GRANT_AND_SAFEGUARD_VALID", "SAFEGUARD_SUSPENDED", "DATA_CATEGORY_NOT_CONSENTED")));
        assertTrue(collectResponseStatuses(hubDecision).containsAll(Set.of(200, 422)));

        JsonNode hubRegistry = JSON.readTree(
            Files.readString(pactsDir.resolve("EV_PNC_hub-gateway-EV_PnC_Consent_registry.pact.json")));
        assertEquals("EV_PNC_hub-gateway", hubRegistry.path("consumer").path("name").asText());
        assertEquals("EV_PnC_Consent_registry", hubRegistry.path("provider").path("name").asText());
        assertTrue(collectMessageNames(hubRegistry).containsAll(
            Set.of("RoamingGrantActive", "RoamingGrantRevoked", "SafeguardChanged")));
        assertTrue(collectConsumerGroups(hubRegistry).contains("hub-gateway-readmodel"));
    }

    @Test
    void missingPactsDirectoryAndMalformedJsonAreReported(@TempDir Path tmp) throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();

        List<String> missingDir = validator.validate(
            tmp, contracts.openApi(), contracts.asyncApi(), contracts.schemas());
        assertTrue(missingDir.stream().anyMatch(e -> e.contains("Missing pacts directory")));

        Path pactsDir = Files.createDirectories(tmp.resolve("pacts"));
        Files.writeString(
            pactsDir.resolve("EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json"),
            "{not-valid-json",
            StandardCharsets.UTF_8);
        List<String> partial = validator.validate(
            tmp, contracts.openApi(), contracts.asyncApi(), contracts.schemas());
        assertTrue(partial.stream().anyMatch(e -> e.contains("invalid JSON")));
        assertTrue(partial.stream().anyMatch(e -> e.contains("Missing required Pact fixture")));
    }

    @Test
    void metadataAndHeaderMutationsAreDetected() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();
        String file = "EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json";
        ObjectNode doc = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(file)));

        ObjectNode badSpec = doc.deepCopy();
        ((ObjectNode) badSpec.path("metadata").path("pactSpecification")).put("version", "3.0");
        assertContainsError(validator.validatePactDocument(
            file, badSpec, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro()),
            "pactSpecification.version must be '4.0'");

        ObjectNode wrongConsumer = doc.deepCopy();
        ((ObjectNode) wrongConsumer.path("consumer")).put("name", "unknown-consumer");
        assertContainsError(validator.validatePactDocument(
            file, wrongConsumer, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro()),
            "consumer/provider mismatch");

        ObjectNode dupDesc = doc.deepCopy();
        ArrayNode interactions = (ArrayNode) dupDesc.path("interactions");
        interactions.add(interactions.get(0).deepCopy());
        assertContainsError(validator.validatePactDocument(
            file, dupDesc, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro()),
            "duplicate interaction description");

        ObjectNode emptyState = doc.deepCopy();
        ((ObjectNode) emptyState.path("interactions").get(0)).set("providerStates", JSON.createArrayNode());
        assertContainsError(validator.validatePactDocument(
            file, emptyState, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro()),
            "providerStates must be non-empty");

        ObjectNode badPath = doc.deepCopy();
        ((ObjectNode) badPath.path("interactions").get(0).path("request")).put("path", "/v1/unknown");
        assertContainsError(validator.validatePactDocument(
            file, badPath, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro()),
            "path '/v1/unknown' not defined");

        ObjectNode noTenant = doc.deepCopy();
        ((ObjectNode) noTenant.path("interactions").get(0).path("request").path("headers")).remove("X-Tenant-Id");
        assertContainsError(validator.validatePactDocument(
            file, noTenant, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro()),
            "missing required request header 'X-Tenant-Id'");
    }

    @Test
    void decisionAndProblemMutationsAreDetected() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();
        String file = "EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json";
        ObjectNode doc = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(file)));

        ObjectNode badPermit = doc.deepCopy();
        ObjectNode permitBody = (ObjectNode) badPermit.path("interactions").get(0).path("response").path("body");
        permitBody.put("failClosed", true);
        permitBody.put("ttlSeconds", 0);
        permitBody.putNull("grantId");
        permitBody.put("reasonCode", "GRANT_REVOKED");
        List<String> permitErrs = validator.validatePactDocument(
            file, badPermit, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(permitErrs, "PERMIT must set failClosed=false");
        assertContainsError(permitErrs, "PERMIT ttlSeconds must be between 1 and 900");
        assertContainsError(permitErrs, "PERMIT must carry non-null grantId");
        assertContainsError(permitErrs, "PERMIT must use reasonCode GRANT_AND_SAFEGUARD_VALID");

        ObjectNode badDeny = doc.deepCopy();
        ObjectNode denyResp = findResponseByOutcome(badDeny, "DENY");
        ((ObjectNode) denyResp.path("headers")).remove("Cache-Control");
        ObjectNode denyBody = (ObjectNode) denyResp.path("body");
        denyBody.put("failClosed", false);
        denyBody.put("reasonCode", "GRANT_AND_SAFEGUARD_VALID");
        List<String> denyErrs = validator.validatePactDocument(
            file, badDeny, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(denyErrs, "DENY with ttlSeconds=0 must return Cache-Control 'no-store'");
        assertContainsError(denyErrs, "DENY must set failClosed=true");
        assertContainsError(denyErrs, "DENY cannot use reasonCode GRANT_AND_SAFEGUARD_VALID");

        ObjectNode badProblem = doc.deepCopy();
        ObjectNode problemResp = findResponseByStatus(badProblem, 403);
        ((ObjectNode) problemResp.path("body")).put("extraLeak", "bad");
        ((ObjectNode) problemResp.path("body")).put("status", 500);
        List<String> probErrs = validator.validatePactDocument(
            file, badProblem, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(probErrs, "ProblemDetails unexpected field 'extraLeak'");
        assertContainsError(probErrs, "ProblemDetails.status must match HTTP response status");
    }

    @Test
    void asyncMessageAndZeroPiiMutationsAreDetected() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();
        String file = "EV_PNC_hub-gateway-EV_PnC_Consent_registry.pact.json";
        ObjectNode doc = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(file)));

        ObjectNode badRevoked = doc.deepCopy();
        ObjectNode revokedMsg = findAsyncInteraction(badRevoked, "RoamingGrantRevoked");
        ((ObjectNode) revokedMsg.path("metadata").path("headers")).put("traceparent", "bad-trace");
        ((ObjectNode) revokedMsg.path("contents").path("content").path("payload")).put("version", 1);
        ((ObjectNode) revokedMsg.path("contents").path("content").path("payload"))
            .put("propagationDeadlineAt", "2026-12-12T08:30:00Z");
        List<String> revokedErrs = validator.validatePactDocument(
            file, badRevoked, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(revokedErrs, "invalid W3C traceparent");
        assertContainsError(revokedErrs, "RoamingGrantRevoked payload.version must be >= 2");
        assertContainsError(revokedErrs, "exceeds 15-minute RC-REV-002 SLA");

        ObjectNode badSafeguard = doc.deepCopy();
        ObjectNode safeguardMsg = findAsyncInteraction(badSafeguard, "SafeguardChanged");
        ((ObjectNode) safeguardMsg.path("metadata").path("headers")).put("dataclass", "pseudonymous");
        ((ObjectNode) safeguardMsg.path("contents").path("content")).put("dataClassification", "pseudonymous");
        ((ObjectNode) safeguardMsg.path("contents").path("content").path("payload")).put("vin", "WVWZZZ1JZXW000001");
        List<String> sgErrs = validator.validatePactDocument(
            file, badSafeguard, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(sgErrs, "SafeguardChanged must declare dataclass 'public'");
        assertContainsError(sgErrs, "forbidden raw PII field 'vin'");
    }

    @Test
    void extraDecisionAsyncSafeguardAndEmailMutationsAreDetected() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();

        String emspFile = "EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json";
        ObjectNode emspDoc = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(emspFile)));
        ObjectNode permitInter = (ObjectNode) emspDoc.path("interactions").get(0);
        ObjectNode permitReq = (ObjectNode) permitInter.path("request");
        ((ObjectNode) permitReq.path("headers")).put("Authorization", "Basic abc");
        ((ObjectNode) permitReq.path("headers")).put("X-Correlation-Id", "short");
        ObjectNode reqBody = (ObjectNode) permitReq.path("body");
        reqBody.put("driverRef", "bad-driver");
        reqBody.put("hubId", "BAD HUB");
        reqBody.put("purposeCode", "UNKNOWN_PURPOSE");
        ((ArrayNode) reqBody.path("requestedDataCategories")).add("UNKNOWN_CAT");
        reqBody.put("vehicleRef", "bad_veh");
        ((ObjectNode) reqBody.path("sessionContext")).put("channel", "UNKNOWN_CH");
        ObjectNode respBody = (ObjectNode) permitInter.path("response").path("body");
        respBody.put("expiresAt", "2026-12-12T08:09:00Z");
        ObjectNode resp503 = findResponseByStatus(emspDoc, 503);
        ((ObjectNode) resp503.path("headers")).remove("Retry-After");
        List<String> httpErrs = validator.validatePactDocument(
            emspFile, emspDoc, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(httpErrs, "missing Bearer Authorization header");
        assertContainsError(httpErrs, "X-Correlation-Id header must be 8..128 chars");
        assertContainsError(httpErrs, "invalid driverRef format");
        assertContainsError(httpErrs, "invalid hubId format");
        assertContainsError(httpErrs, "unknown purposeCode");
        assertContainsError(httpErrs, "unknown DataCategory");
        assertContainsError(httpErrs, "invalid vehicleRef format");
        assertContainsError(httpErrs, "invalid sessionContext.channel");
        assertContainsError(httpErrs, "expiresAt must equal evaluatedAt + ttlSeconds");
        assertContainsError(httpErrs, "503 response must include Retry-After header");

        String hubRegFile = "EV_PNC_hub-gateway-EV_PnC_Consent_registry.pact.json";
        ObjectNode hubReg = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(hubRegFile)));
        ObjectNode sgMsg = findAsyncInteraction(hubReg, "SafeguardChanged");
        ((ObjectNode) sgMsg.path("metadata")).put("consumerGroup", "unknown-group");
        ((ObjectNode) sgMsg.path("metadata")).put("kafkaKey", "not-a-uuid");
        ObjectNode sgPayload = (ObjectNode) sgMsg.path("contents").path("content").path("payload");
        sgPayload.put("destinationCountry", "de");
        sgPayload.put("mechanism", "BAD_MECH");
        sgPayload.put("status", "BAD_STATUS");
        sgPayload.put("changeType", "BAD_CHANGE");
        sgPayload.put("boardNotificationDate", "not-a-date");
        sgPayload.put("boardNotificationRef", "driver@example.com");
        List<String> sgErrs = validator.validatePactDocument(
            hubRegFile, hubReg, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(sgErrs, "unexpected consumerGroup");
        assertContainsError(sgErrs, "kafkaKey must be UUID");
        assertContainsError(sgErrs, "destinationCountry must be ISO-3166 alpha-2");
        assertContainsError(sgErrs, "invalid mechanism");
        assertContainsError(sgErrs, "invalid status");
        assertContainsError(sgErrs, "invalid changeType");
        assertContainsError(sgErrs, "invalid boardNotificationDate");
        assertContainsError(sgErrs, "forbidden raw email value detected");
    }

    @Test
    void architectReviewF01AndF02EdgeCasesAreEnforced() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();

        String hubDecFile = "EV_PNC_hub-gateway-EV_PnC_Consent_decision.pact.json";
        ObjectNode hubDec = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(hubDecFile)));
        ObjectNode err422 = findInteractionByStatus(hubDec, 422);
        assertEquals("bad-veh", err422.path("request").path("body").path("vehicleRef").asText());
        ((ObjectNode) err422.path("request").path("body")).remove("vehicleRef");
        ((ObjectNode) err422.path("response").path("body").path("errors").get(0)).put("code", "INVALID");
        List<String> errs422 = validator.validatePactDocument(
            hubDecFile, hubDec, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(errs422, "must supply an invalid DecisionEvaluateRequest");
        assertContainsError(errs422, "code must match ^[a-z0-9_]+$");

        String emspFile = "EV_PNC_ocpi-emsp-EV_PnC_Consent_decision.pact.json";
        ObjectNode emspDoc = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(emspFile)));
        ObjectNode permitInter = (ObjectNode) emspDoc.path("interactions").get(0);
        ((ObjectNode) permitInter.path("response").path("headers")).put("Cache-Control", "max-age=999999999999");
        ObjectNode permitBody = (ObjectNode) permitInter.path("response").path("body");
        permitBody.put("reasonDetail", "");
        permitBody.put("correlationId", "short");
        permitBody.put("name", "Ali Yilmaz");
        ObjectNode denyBody = (ObjectNode) findResponseByOutcome(emspDoc, "DENY").path("body");
        denyBody.put("grantId", "not-uuid");
        ((ArrayNode) denyBody.path("requestedDataCategories")).removeAll();
        List<String> httpErrs = validator.validatePactDocument(
            emspFile, emspDoc, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(httpErrs, "Cache-Control max-age must align with ttlSeconds");
        assertContainsError(httpErrs, "reasonDetail length must be 1..512");
        assertContainsError(httpErrs, "correlationId length must be 8..128");
        assertContainsError(httpErrs, "forbidden raw PII field 'name'");
        assertContainsError(httpErrs, "DENY non-null grantId must be UUID");
        assertContainsError(httpErrs, "must be non-empty array");

        String emspRegFile = "EV_PNC_ocpi-emsp-EV_PnC_Consent_registry.pact.json";
        ObjectNode emspReg = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("pacts").resolve(emspRegFile)));
        ObjectNode activeMsg = findAsyncInteraction(emspReg, "RoamingGrantActive");
        ObjectNode hdrs = (ObjectNode) activeMsg.path("metadata").path("headers");
        hdrs.put("ce_id", "bad-uuid");
        hdrs.put("ce_specversion", "2.0");
        hdrs.put("ce_type", "ev.consent.wrong.v1");
        hdrs.put("ce_source", "urn:unknown");
        hdrs.put("ce_time", "bad-time");
        hdrs.put("extraHeader", "nope");
        ((ArrayNode) activeMsg.path("contents").path("content").path("payload").path("purposes")).removeAll();
        List<String> regErrs = validator.validatePactDocument(
            emspRegFile, emspReg, contracts.openApi(), contracts.asyncApi(), contracts.schemas(), contracts.avro());
        assertContainsError(regErrs, "ce_id must be UUID");
        assertContainsError(regErrs, "ce_specversion must be '1.0'");
        assertContainsError(regErrs, "ce_type must equal 'ev.consent.roaming-grant-active.v1'");
        assertContainsError(regErrs, "ce_source must equal");
        assertContainsError(regErrs, "invalid ISO-8601 timestamp for ce_time");
        assertContainsError(regErrs, "unexpected field 'extraHeader'");
        assertContainsError(regErrs, "payload.purposes must be non-empty array");
    }

    private static ObjectNode findInteractionByStatus(ObjectNode pact, int status) {
        for (JsonNode inter : pact.path("interactions")) {
            if (inter.path("response").path("status").asInt(-1) == status) {
                return (ObjectNode) inter;
            }
        }
        throw new AssertionError("No interaction with status=" + status);
    }

    @Test
    void grantChangedPactMessagesRoundTripThroughAvroSchema() throws IOException {
        LoadedContracts contracts = loadContracts();
        PactContractValidator validator = new PactContractValidator();
        JsonNode hubRegistry = JSON.readTree(Files.readString(
            repoRoot().resolve("pacts/EV_PNC_hub-gateway-EV_PnC_Consent_registry.pact.json")));

        for (String msgName : List.of("RoamingGrantActive", "RoamingGrantRevoked")) {
            JsonNode interaction = findAsyncInteraction((ObjectNode) hubRegistry, msgName);
            JsonNode envelope = interaction.path("contents").path("content");
            GenericRecord rec = validator.toGrantChangedAvroRecord(envelope, contracts.avro());

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            BinaryEncoder encoder = EncoderFactory.get().binaryEncoder(out, null);
            new GenericDatumWriter<GenericRecord>(contracts.avro()).write(rec, encoder);
            encoder.flush();

            BinaryDecoder decoder = DecoderFactory.get()
                .binaryDecoder(new ByteArrayInputStream(out.toByteArray()), null);
            GenericRecord decoded = new GenericDatumReader<GenericRecord>(contracts.avro()).read(null, decoder);
            assertEquals(
                envelope.path("payload").path("grantId").asText(),
                decoded.get("grantId").toString());
            assertEquals(
                envelope.path("payload").path("driverRef").asText(),
                decoded.get("driverRef").toString());
            assertEquals(
                "RoamingGrantActive".equals(msgName) ? "ACTIVE" : "REVOKED",
                decoded.get("status").toString());
        }
    }

    private static Set<String> collectDecisionReasons(JsonNode pact) {
        Set<String> out = new HashSet<>();
        for (JsonNode inter : pact.path("interactions")) {
            JsonNode body = inter.path("response").path("body");
            if (body.hasNonNull("reasonCode")) {
                out.add(body.get("reasonCode").asText());
            }
        }
        return out;
    }

    private static Set<Integer> collectResponseStatuses(JsonNode pact) {
        Set<Integer> out = new HashSet<>();
        for (JsonNode inter : pact.path("interactions")) {
            JsonNode status = inter.path("response").path("status");
            if (status.isInt()) {
                out.add(status.asInt());
            }
        }
        return out;
    }

    private static Set<String> collectMessageNames(JsonNode pact) {
        Set<String> out = new HashSet<>();
        for (JsonNode inter : pact.path("interactions")) {
            JsonNode name = inter.path("metadata").path("messageName");
            if (name.isTextual()) {
                out.add(name.asText());
            }
        }
        return out;
    }

    private static Set<String> collectConsumerGroups(JsonNode pact) {
        Set<String> out = new HashSet<>();
        for (JsonNode inter : pact.path("interactions")) {
            JsonNode group = inter.path("metadata").path("consumerGroup");
            if (group.isTextual()) {
                out.add(group.asText());
            }
        }
        return out;
    }

    private static ObjectNode findResponseByOutcome(ObjectNode pact, String outcome) {
        for (JsonNode inter : pact.path("interactions")) {
            JsonNode resp = inter.path("response");
            if (outcome.equals(resp.path("body").path("outcome").asText(""))) {
                return (ObjectNode) resp;
            }
        }
        throw new AssertionError("No response with outcome=" + outcome);
    }

    private static ObjectNode findResponseByStatus(ObjectNode pact, int status) {
        for (JsonNode inter : pact.path("interactions")) {
            JsonNode resp = inter.path("response");
            if (resp.path("status").asInt(-1) == status) {
                return (ObjectNode) resp;
            }
        }
        throw new AssertionError("No response with status=" + status);
    }

    private static ObjectNode findAsyncInteraction(ObjectNode pact, String messageName) {
        for (JsonNode inter : pact.path("interactions")) {
            if (messageName.equals(inter.path("metadata").path("messageName").asText(""))) {
                return (ObjectNode) inter;
            }
        }
        throw new AssertionError("No async interaction for messageName=" + messageName);
    }

    private static void assertContainsError(List<String> errors, String substring) {
        assertTrue(errors.stream().anyMatch(e -> e.contains(substring)),
            () -> "Expected error containing '" + substring + "' but got: " + errors);
    }

    private record LoadedContracts(
        JsonNode openApi, JsonNode asyncApi, Map<String, JsonNode> schemas, Schema avro
    ) {
    }
}
