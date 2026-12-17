package com.evpnc.consent.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.avro.Schema;
import org.junit.jupiter.api.Test;

class ContractAndAvroValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static Path repoRoot() {
        String prop = System.getProperty("contracts.root", ".");
        return Path.of(prop).toAbsolutePath().normalize();
    }

    @Test
    void validateAllPassesCleanly() {
        List<String> errors = new ContractValidator().validateAll(repoRoot());
        assertEquals(List.of(), errors, () -> "Contract validation errors: " + errors);
    }

    @Test
    void avroSchemasAreBackwardTransitiveCompatible() {
        List<String> errors = new AvroCompatibilityValidator().validate(repoRoot());
        assertEquals(List.of(), errors);

        String v1Json = "{\"type\":\"record\",\"name\":\"SampleV1\",\"namespace\":\"com.evpnc.consent.events.v1\","
            + "\"fields\":[{\"name\":\"grantId\",\"type\":\"string\"}]}";
        String v2Good = "{\"type\":\"record\",\"name\":\"SampleV1\",\"namespace\":\"com.evpnc.consent.events.v1\","
            + "\"fields\":[{\"name\":\"grantId\",\"type\":\"string\"},"
            + "{\"name\":\"region\",\"type\":[\"null\",\"string\"],\"default\":null}]}";
        String v2Bad = "{\"type\":\"record\",\"name\":\"SampleV1\",\"namespace\":\"com.evpnc.consent.events.v1\","
            + "\"fields\":[{\"name\":\"grantId\",\"type\":\"string\"},"
            + "{\"name\":\"requiredField\",\"type\":\"string\"}]}";

        Schema s1 = new Schema.Parser().parse(v1Json);
        Schema s2Good = new Schema.Parser().parse(v2Good);
        Schema s2Bad = new Schema.Parser().parse(v2Bad);

        AvroCompatibilityValidator v = new AvroCompatibilityValidator();
        assertEquals(List.of(), v.checkBackwardTransitive(s2Good, List.of(s1)));
        assertFalse(v.checkBackwardTransitive(s2Bad, List.of(s1)).isEmpty());
    }

    @Test
    void openApiNegativeMutationsAreDetected() throws IOException {
        ContractValidator validator = new ContractValidator();
        JsonNode orig = validator.parseStrictYaml(
            Files.readString(repoRoot().resolve("openapi/consent-v1.yaml")));

        ObjectNode badRef = orig.deepCopy();
        ((ObjectNode) badRef.path("paths").path("/v1/grants").path("get")
            .path("responses").path("200").path("content").path("application/json").path("schema"))
            .put("$ref", "#/components/schemas/NonExistent");
        List<String> refErrors = validator.validateOpenApiContract(badRef);
        assertTrue(refErrors.stream().anyMatch(e -> e.contains("Dangling $ref")), () -> refErrors.toString());

        ObjectNode loosePd = orig.deepCopy();
        ((ObjectNode) loosePd.path("components").path("schemas").path("ProblemDetails"))
            .put("additionalProperties", true);
        List<String> pdErrors = validator.validateOpenApiContract(loosePd);
        assertTrue(pdErrors.stream().anyMatch(e -> e.contains("ProblemDetails")), () -> pdErrors.toString());
    }

    @Test
    void auditRecordHashChainDetectsTamperingAndBrokenPrevHash() {
        ContractValidator v = new ContractValidator();
        ObjectNode rec1 = buildAuditRecord(v, 1, ContractValidator.GENESIS_PREV_HASH, "GRANT_CREATED");
        ObjectNode rec2 = buildAuditRecord(v, 2, rec1.get("recordHash").asText(), "GRANT_REVOKED");
        assertEquals(List.of(), v.verifyAuditChain(List.of(rec1, rec2)));

        ObjectNode tampered = rec2.deepCopy();
        tampered.put("payloadDigestSha256", "f".repeat(64));
        assertTrue(v.verifyAuditChain(List.of(rec1, tampered))
            .stream().anyMatch(e -> e.contains("tampered recordHash")));

        ObjectNode broken = rec2.deepCopy();
        broken.put("prevHash", "b".repeat(64));
        broken.put("recordHash", v.computeAuditRecordHash(broken));
        assertTrue(v.verifyAuditChain(List.of(rec1, broken))
            .stream().anyMatch(e -> e.contains("broken prevHash")));
    }

    @Test
    void yamlParserRejectsDuplicateKeysAndTabs() {
        ContractValidator v = new ContractValidator();
        assertThrows(IOException.class, () -> v.parseStrictYaml("a: 1\na: 2\n"));
        assertThrows(IOException.class, () -> v.parseStrictYaml("root:\n\tchild: 1\n"));
    }

    @Test
    void evJourneyEventsAreDeclaredWithMandateHeaderAndZeroPii() throws IOException {
        ContractValidator v = new ContractValidator();
        JsonNode asyncApi = v.parseStrictYaml(
            Files.readString(repoRoot().resolve("asyncapi/roaming-consent-events-v1.yaml"), StandardCharsets.UTF_8));

        Set<String> addresses = new HashSet<>();
        asyncApi.path("channels").properties().forEach(e -> addresses.add(e.getValue().path("address").asText("")));
        for (String topic : List.of(
            "ev.consent.guest-adhoc-changed.v1",
            "ev.consent.eudi-pid-changed.v1",
            "ev.consent.data-act-share-changed.v1"
        )) {
            assertTrue(addresses.contains(topic), () -> "Missing EV-J channel topic: " + topic);
        }

        JsonNode headersSchema = asyncApi.path("components").path("schemas").path("KafkaEventHeaders");
        assertTrue(headersSchema.path("properties").has("mandateid"),
            "KafkaEventHeaders must define optional mandateid CloudEvents header");
        Set<String> ceTypes = new HashSet<>();
        headersSchema.path("properties").path("ce_type").path("enum").forEach(n -> ceTypes.add(n.asText()));
        for (String topic : List.of(
            "ev.consent.guest-adhoc-changed.v1",
            "ev.consent.eudi-pid-changed.v1",
            "ev.consent.data-act-share-changed.v1"
        )) {
            assertTrue(ceTypes.contains(topic), () -> "KafkaEventHeaders.ce_type missing: " + topic);
        }

        JsonNode messages = asyncApi.path("components").path("messages");
        for (String msg : List.of("GuestAdHocChanged", "EudiPidChanged", "DataActShareChanged")) {
            assertTrue(messages.has(msg), () -> "Missing AsyncAPI message: " + msg);
        }
    }

    @Test
    void evJourneyAvroSchemasAndJava25ReleaseAreConfigured() throws IOException {
        Path avroDir = repoRoot().resolve("avro");
        for (String fileName : List.of(
            "ev.consent.guest-adhoc-changed.v1.avsc",
            "ev.consent.eudi-pid-changed.v1.avsc",
            "ev.consent.data-act-share-changed.v1.avsc"
        )) {
            assertTrue(Files.isRegularFile(avroDir.resolve(fileName)),
                () -> "Missing EV-J Avro schema: " + fileName);
        }

        JsonNode manifest = JSON.readTree(
            Files.readString(avroDir.resolve("apicurio-registry-manifest.json"), StandardCharsets.UTF_8));
        Set<String> registeredFiles = new HashSet<>();
        manifest.path("artifacts").forEach(a -> registeredFiles.add(a.path("schemaFile").asText("")));
        assertTrue(registeredFiles.containsAll(List.of(
            "ev.consent.guest-adhoc-changed.v1.avsc",
            "ev.consent.eudi-pid-changed.v1.avsc",
            "ev.consent.data-act-share-changed.v1.avsc"
        )), "Apicurio manifest must register all EV-J Avro subjects");

        String gradleText = Files.readString(repoRoot().resolve("build.gradle"), StandardCharsets.UTF_8);
        assertTrue(gradleText.contains("options.release.set(25)"),
            "build.gradle must target Java 25 LTS via options.release.set(25)");
    }

    @Test
    void allTenConsentTopicsHaveAvroSchemasAndApicurioManifestEntries() throws IOException {
        Path avroDir = repoRoot().resolve("avro");
        for (String fileName : List.of(
            "ev.consent.safeguard-changed.v1.avsc",
            "ev.consent.notice-published.v1.avsc",
            "ev.consent.rights-request-changed.v1.avsc",
            "ev.consent.revocation-propagation.v1.avsc"
        )) {
            assertTrue(Files.isRegularFile(avroDir.resolve(fileName)),
                () -> "Missing remaining consent Avro schema: " + fileName);
        }

        JsonNode manifest = JSON.readTree(
            Files.readString(avroDir.resolve("apicurio-registry-manifest.json"), StandardCharsets.UTF_8));
        assertEquals(10, manifest.path("artifacts").size(),
            "Apicurio manifest must register all 10 AsyncAPI/Avro subjects");
    }

    private static ObjectNode buildAuditRecord(
        ContractValidator v, long seq, String prevHash, String eventType
    ) {
        ObjectNode node = JSON.createObjectNode();
        node.put("tenantId", "tr-evpnc-emsp-01");
        node.put("sequenceNumber", seq);
        node.put("eventId", "77777777-7777-4777-8777-77777777777" + seq);
        node.put("eventType", eventType);
        node.put("aggregateId", "22222222-2222-4222-8222-222222222222");
        node.put("occurredAt", "2026-11-17T10:00:0" + seq + "Z");
        node.put("payloadDigestSha256", "a".repeat(64));
        node.put("prevHash", prevHash);
        node.put("recordHash", v.computeAuditRecordHash(node));
        return node;
    }
}
