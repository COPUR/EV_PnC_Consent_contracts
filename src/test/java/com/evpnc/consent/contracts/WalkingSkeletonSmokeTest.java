package com.evpnc.consent.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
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
 * End-to-end walking-skeleton smoke tests for {@code EV_PnC_Consent_contracts} (RC-01).
 */
class WalkingSkeletonSmokeTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static Path repoRoot() {
        String prop = System.getProperty("contracts.root", ".");
        return Path.of(prop).toAbsolutePath().normalize();
    }

    @Test
    void cliMainValidatesAllContractsEndToEnd() {
        PrintStream originalOut = System.out;
        ByteArrayOutputStream capturedOut = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(capturedOut, true, StandardCharsets.UTF_8));
            ValidateContractsCli.main(new String[]{"--root", repoRoot().toString()});
        } finally {
            System.setOut(originalOut);
        }
        String output = capturedOut.toString(StandardCharsets.UTF_8);
        assertTrue(output.contains("OK: OpenAPI 3.1.0, AsyncAPI 3.0.0, JSON Schema 2020-12, and Avro checks passed."),
            () -> "Unexpected CLI stdout: " + output);
    }

    @Test
    void cliRunReturnsZeroOnValidRepoAndNonZeroOnInvalidRoot(@TempDir Path emptyDir) {
        ByteArrayOutputStream okOut = new ByteArrayOutputStream();
        ByteArrayOutputStream okErr = new ByteArrayOutputStream();
        int okCode = ValidateContractsCli.run(
            new String[]{"--root", repoRoot().toString()},
            new PrintStream(okOut, true, StandardCharsets.UTF_8),
            new PrintStream(okErr, true, StandardCharsets.UTF_8)
        );
        assertEquals(0, okCode);
        assertEquals("", okErr.toString(StandardCharsets.UTF_8));

        ByteArrayOutputStream failOut = new ByteArrayOutputStream();
        ByteArrayOutputStream failErr = new ByteArrayOutputStream();
        int failCode = ValidateContractsCli.run(
            new String[]{"--root", emptyDir.toString()},
            new PrintStream(failOut, true, StandardCharsets.UTF_8),
            new PrintStream(failErr, true, StandardCharsets.UTF_8)
        );
        assertEquals(1, failCode);
        assertTrue(failErr.toString(StandardCharsets.UTF_8).contains("ERROR:"));
    }

    @Test
    void avroBinaryRoundTripSucceedsForAllConsentSchemas() throws IOException {
        Path avroDir = repoRoot().resolve("avro");

        Schema grantChangedSchema = parseAvro(avroDir.resolve("ev.consent.grant-changed.v1.avsc"));
        GenericRecord grantChanged = new GenericData.Record(grantChangedSchema);
        grantChanged.put("grantId", "22222222-2222-4222-8222-222222222222");
        grantChanged.put("driverRef", "drv_01J9Z8X7W6V5U4T3S2R1");
        grantChanged.put("hubId", "hubject");
        grantChanged.put("purposeKey", "ROAMING_AUTHORIZATION");
        grantChanged.put("status", new GenericData.EnumSymbol(
            grantChangedSchema.getField("status").schema(), "ACTIVE"));
        grantChanged.put("allowedCategories", List.of("TOKEN_UID", "EMAID_CONTRACT_REF"));
        grantChanged.put("version", 1L);
        grantChanged.put("expiresAtEpochMillis", null);
        grantChanged.put("updatedAtEpochMillis", 1764835200000L);

        GenericRecord decodedGrant = roundTrip(grantChangedSchema, grantChanged);
        assertEquals("22222222-2222-4222-8222-222222222222", decodedGrant.get("grantId").toString());
        assertEquals("ACTIVE", decodedGrant.get("status").toString());
        assertEquals(1L, decodedGrant.get("version"));

        Schema grantEventSchema = parseAvro(avroDir.resolve("ev.consent.grant-event-logged.v1.avsc"));
        GenericRecord grantEvent = new GenericData.Record(grantEventSchema);
        grantEvent.put("eventId", "77777777-7777-4777-8777-777777777771");
        grantEvent.put("grantId", "22222222-2222-4222-8222-222222222222");
        grantEvent.put("driverRef", "drv_01J9Z8X7W6V5U4T3S2R1");
        grantEvent.put("transition", "GRANT_CREATED");
        grantEvent.put("receiptSha256", "a".repeat(64));
        grantEvent.put("occurredAtEpochMillis", 1764835200000L);

        GenericRecord decodedGrantEvent = roundTrip(grantEventSchema, grantEvent);
        assertEquals("GRANT_CREATED", decodedGrantEvent.get("transition").toString());
        assertNotNull(decodedGrantEvent.get("receiptSha256"));

        Schema decisionLoggedSchema = parseAvro(avroDir.resolve("ev.consent.decision-logged.v1.avsc"));
        GenericRecord decisionLogged = new GenericData.Record(decisionLoggedSchema);
        decisionLogged.put("decisionId", "99999999-9999-4999-8999-999999999991");
        decisionLogged.put("driverRef", "drv_01J9Z8X7W6V5U4T3S2R1");
        decisionLogged.put("hubId", "hubject");
        decisionLogged.put("purposeKey", "ROAMING_AUTHORIZATION");
        decisionLogged.put("verdict", new GenericData.EnumSymbol(
            decisionLoggedSchema.getField("verdict").schema(), "DENY"));
        decisionLogged.put("reasonCode", "NO_ACTIVE_GRANT");
        decisionLogged.put("latencyMicros", 420L);
        decisionLogged.put("evaluatedAtEpochMillis", 1764835200000L);

        GenericRecord decodedDecision = roundTrip(decisionLoggedSchema, decisionLogged);
        assertEquals("DENY", decodedDecision.get("verdict").toString());
        assertEquals("NO_ACTIVE_GRANT", decodedDecision.get("reasonCode").toString());
        assertEquals(420L, decodedDecision.get("latencyMicros"));
    }

    @Test
    void avroValidatorRejectsPiiFieldsMissingNullableDefaultAndBadNamespace(@TempDir Path tempRepo)
        throws IOException {
        Path avroDir = tempRepo.resolve("avro");
        Files.createDirectories(avroDir);
        Files.writeString(avroDir.resolve("ev.consent.grant-changed.v1.avsc"),
            "{\"type\":\"record\",\"name\":\"BadGrant\",\"namespace\":\"com.wrong.ns\","
                + "\"fields\":[{\"name\":\"driverVin\",\"type\":\"string\"},"
                + "{\"name\":\"note\",\"type\":[\"null\",\"string\"]}]}",
            StandardCharsets.UTF_8);
        Files.writeString(avroDir.resolve("ev.consent.grant-event-logged.v1.avsc"),
            "\"string\"", StandardCharsets.UTF_8);
        Files.writeString(avroDir.resolve("ev.consent.decision-logged.v1.avsc"),
            "{not-json", StandardCharsets.UTF_8);

        List<String> errors = new AvroCompatibilityValidator().validate(tempRepo);
        assertTrue(errors.stream().anyMatch(e -> e.contains("unexpected namespace")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("forbidden raw PII token")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("must declare default value")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("top-level Avro type must be record")),
            () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("unable to read/parse JSON")), () -> errors.toString());
    }

    @Test
    void contractValidatorDetectsAsyncApiJsonSchemaAndCrossContractViolations(@TempDir Path badSchemasDir)
        throws IOException {
        ContractValidator validator = new ContractValidator();

        Map<String, JsonNode> loadedSchemas = new LinkedHashMap<>();
        Files.writeString(badSchemasDir.resolve("consent-receipt.schema.json"),
            "{\"$schema\":\"https://json-schema.org/draft/2019-09/schema\",\"type\":\"array\"}",
            StandardCharsets.UTF_8);
        Files.writeString(badSchemasDir.resolve("decision.schema.json"),
            "{\"$schema\":\"https://json-schema.org/draft/2020-12/schema\",\"$id\":\"x\","
                + "\"title\":\"d\",\"type\":\"object\",\"additionalProperties\":false,"
                + "\"required\":[],\"properties\":{\"outcome\":{\"enum\":[\"ALLOW\"]}}}",
            StandardCharsets.UTF_8);
        Files.writeString(badSchemasDir.resolve("audit-record.schema.json"),
            "\"not-object\"", StandardCharsets.UTF_8);
        List<String> schemaErrors = validator.validateJsonSchemas(badSchemasDir, loadedSchemas);
        assertTrue(schemaErrors.stream().anyMatch(e -> e.contains("$schema must be")), () -> schemaErrors.toString());
        assertTrue(schemaErrors.stream().anyMatch(e -> e.contains("outcome enum must be")),
            () -> schemaErrors.toString());
        assertTrue(schemaErrors.stream().anyMatch(e -> e.contains("root must be JSON object")),
            () -> schemaErrors.toString());

        JsonNode openApi = validator.parseStrictYaml(
            Files.readString(repoRoot().resolve("openapi/consent-v1.yaml"), StandardCharsets.UTF_8));
        ObjectNode badOpenApi = openApi.deepCopy();
        badOpenApi.put("openapi", "3.0.3");
        ((ObjectNode) badOpenApi.path("info")).put("description", "missing reqs");
        ((ObjectNode) badOpenApi.path("components").path("schemas").path("NoticeStatus"))
            .set("enum", JSON.createArrayNode().add("DRAFT"));
        List<String> oaErrors = validator.validateOpenApiContract(badOpenApi);
        assertTrue(oaErrors.stream().anyMatch(e -> e.contains("expected openapi '3.1.0'")), () -> oaErrors.toString());
        assertTrue(oaErrors.stream().anyMatch(e -> e.contains("NoticeStatus enum mismatch")),
            () -> oaErrors.toString());

        JsonNode asyncApi = validator.parseStrictYaml(
            Files.readString(repoRoot().resolve("asyncapi/roaming-consent-events-v1.yaml"), StandardCharsets.UTF_8));
        ObjectNode badAsync = asyncApi.deepCopy();
        badAsync.put("asyncapi", "2.6.0");
        ObjectNode grantCh = (ObjectNode) badAsync.path("channels").path("roamingGrantChanged");
        grantCh.put("address", "bad.topic");
        ((ObjectNode) grantCh.path("bindings").path("kafka")).put("partitions", 3).put("replicas", 1);
        ((ObjectNode) badAsync.path("components").path("messages").path("RoamingGrantActive")
            .path("bindings").path("kafka").path("key")).put("$ref", "#/components/schemas/DriverEmail");
        List<String> aaErrors = validator.validateAsyncApiContract(badAsync);
        assertTrue(aaErrors.stream().anyMatch(e -> e.contains("expected asyncapi '3.0.0'")), () -> aaErrors.toString());
        assertTrue(aaErrors.stream().anyMatch(e -> e.contains("partitions must be 6, 12, or 24")),
            () -> aaErrors.toString());
        assertTrue(aaErrors.stream().anyMatch(e -> e.contains("PII token detected in Kafka key")),
            () -> aaErrors.toString());

        Map<String, JsonNode> realSchemas = new LinkedHashMap<>();
        assertEquals(List.of(), validator.validateJsonSchemas(repoRoot().resolve("schemas"), realSchemas));
        ((ArrayNode) badOpenApi.path("components").path("schemas").path("PurposeCode").path("enum")).add("EXTRA");
        List<String> crossErrors = validator.validateCrossContractAlignment(badOpenApi, asyncApi, realSchemas);
        assertTrue(crossErrors.stream().anyMatch(e -> e.contains("Cross-contract enum mismatch")),
            () -> crossErrors.toString());
    }

    private static Schema parseAvro(Path file) throws IOException {
        return new Schema.Parser().parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    private static GenericRecord roundTrip(Schema schema, GenericRecord record) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryEncoder encoder = EncoderFactory.get().binaryEncoder(out, null);
        GenericDatumWriter<GenericRecord> writer = new GenericDatumWriter<>(schema);
        writer.write(record, encoder);
        encoder.flush();

        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(out.toByteArray()), null);
        GenericDatumReader<GenericRecord> reader = new GenericDatumReader<>(schema);
        return reader.read(null, decoder);
    }
}
