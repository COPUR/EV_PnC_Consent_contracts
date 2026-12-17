package com.evpnc.consent.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.evpnc.consent.events.v1.ConsentDecisionLoggedV1;
import com.evpnc.consent.events.v1.ConsentGrantChangedV1;
import com.evpnc.consent.events.v1.ConsentGrantEventLoggedV1;
import com.evpnc.consent.events.v1.DataActShareChangedV1;
import com.evpnc.consent.events.v1.DataActShareStatus;
import com.evpnc.consent.events.v1.DecisionVerdict;
import com.evpnc.consent.events.v1.EudiLegalBasis;
import com.evpnc.consent.events.v1.EudiPidChangedV1;
import com.evpnc.consent.events.v1.EudiPidStatus;
import com.evpnc.consent.events.v1.GrantStatus;
import com.evpnc.consent.events.v1.GuestAdHocChangedV1;
import com.evpnc.consent.events.v1.GuestAdHocStatus;
import com.evpnc.consent.events.v1.NoticePublishedV1;
import com.evpnc.consent.events.v1.NoticeStatus;
import com.evpnc.consent.events.v1.PropagationStatus;
import com.evpnc.consent.events.v1.RevocationPropagationChangedV1;
import com.evpnc.consent.events.v1.RightsRequestChangedV1;
import com.evpnc.consent.events.v1.RightsRequestStatus;
import com.evpnc.consent.events.v1.RightsRequestType;
import com.evpnc.consent.events.v1.SafeguardChangeType;
import com.evpnc.consent.events.v1.SafeguardChangedV1;
import com.evpnc.consent.events.v1.SafeguardMechanism;
import com.evpnc.consent.events.v1.SafeguardStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests deterministic Java 26 Avro DTO/enum codegen and Apicurio Schema Registry compatibility gates (CON-23 / CON-5).
 */
class AvroCodegenAndApicurioTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static Path repoRoot() {
        String prop = System.getProperty("contracts.root", ".");
        return Path.of(prop).toAbsolutePath().normalize();
    }

    @Test
    void generatedJava26AvroBindingsAreUpToDateWithAvroSchemas(@TempDir Path tempOut) throws IOException {
        AvroJava26Codegen codegen = new AvroJava26Codegen();
        assertEquals(List.of(), codegen.verifyUpToDate(repoRoot()));

        List<Path> generated = codegen.generate(repoRoot().resolve("avro"), tempOut);
        assertEquals(23, generated.size());
        Path srcRoot = repoRoot().resolve("src/main/java");
        for (Path outFile : generated) {
            Path rel = tempOut.relativize(outFile);
            Path committed = srcRoot.resolve(rel);
            assertTrue(Files.isRegularFile(committed), () -> "Missing committed binding: " + rel);
            assertEquals(
                Files.readString(committed, StandardCharsets.UTF_8),
                Files.readString(outFile, StandardCharsets.UTF_8),
                () -> "Drift detected in generated binding: " + rel);
        }
    }

    @Test
    void generatedBindingsRoundTripAvroBinaryForAllThreeSchemas() throws IOException {
        ConsentGrantChangedV1 grantActive = new ConsentGrantChangedV1(
            "22222222-2222-4222-8222-222222222201",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "gireve",
            "ROAMING_TOKEN_SYNC",
            GrantStatus.ACTIVE,
            List.of("TOKEN_UID", "EMAID_CONTRACT_REF"),
            1L,
            null,
            1765526400000L
        );
        ConsentGrantChangedV1 decodedNullExp = ConsentGrantChangedV1.fromAvroBytes(grantActive.toAvroBytes());
        assertEquals(grantActive, decodedNullExp);
        assertThrows(UnsupportedOperationException.class, () -> decodedNullExp.allowedCategories().add("EXTRA"));

        ConsentGrantChangedV1 grantRevoked = new ConsentGrantChangedV1(
            "22222222-2222-4222-8222-222222222202",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "hubject",
            "ROAMING_AUTHORIZATION",
            GrantStatus.REVOKED,
            List.of("TOKEN_UID"),
            2L,
            1797062400000L,
            1765526700000L
        );
        assertEquals(grantRevoked, ConsentGrantChangedV1.fromAvroRecord(grantRevoked.toAvroRecord()));
        assertThrows(NullPointerException.class, () -> new ConsentGrantChangedV1(
            null, "drv_123456", "gireve", "ROAMING_TOKEN_SYNC", GrantStatus.ACTIVE, List.of(), 1L, null, 0L));

        ConsentGrantEventLoggedV1 eventLoggedNull = new ConsentGrantEventLoggedV1(
            "44444444-4444-4444-8444-444444444401",
            "22222222-2222-4222-8222-222222222201",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "CREATED",
            null,
            1765526400000L
        );
        assertEquals(eventLoggedNull, ConsentGrantEventLoggedV1.fromAvroBytes(eventLoggedNull.toAvroBytes()));

        ConsentGrantEventLoggedV1 eventLoggedHash = new ConsentGrantEventLoggedV1(
            "44444444-4444-4444-8444-444444444402",
            "22222222-2222-4222-8222-222222222201",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "REVOKED",
            "a".repeat(64),
            1765526700000L
        );
        assertEquals(eventLoggedHash, ConsentGrantEventLoggedV1.fromAvroRecord(eventLoggedHash.toAvroRecord()));

        ConsentDecisionLoggedV1 decisionLogged = new ConsentDecisionLoggedV1(
            "11111111-1111-4111-8111-111111111101",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "hubject",
            "ROAMING_AUTHORIZATION",
            DecisionVerdict.ALLOW,
            "GRANT_AND_SAFEGUARD_VALID",
            420L,
            1765526400000L
        );
        assertEquals(decisionLogged, ConsentDecisionLoggedV1.fromAvroBytes(decisionLogged.toAvroBytes()));
        assertNotNull(decisionLogged.toAvroRecord());
    }

    @Test
    void generatedBindingsRoundTripAvroBinaryForEvJourneySchemas() throws IOException {
        GuestAdHocChangedV1 guest = new GuestAdHocChangedV1(
            "33333333-3333-4333-8333-333333333301",
            "33333333-3333-4333-8333-333333333302",
            "TR*CPO*E1",
            "pay-guest-33333333",
            GuestAdHocStatus.CAPTURED,
            30000L,
            24000L,
            "TRY",
            "AFIR_AD_HOC_STATUTORY",
            false,
            "GuestChargeCaptured",
            1765526400000L
        );
        assertEquals(guest, GuestAdHocChangedV1.fromAvroBytes(guest.toAvroBytes()));
        assertEquals(guest, GuestAdHocChangedV1.fromAvroRecord(guest.toAvroRecord()));

        EudiPidChangedV1 eudi = new EudiPidChangedV1(
            "55555555-5555-4555-8555-555555555501",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "TR*EMS*C0001*1",
            "de-eudi-issuer-01",
            "sha256:abcdef0123456789",
            "jwk_thumbprint_01234567",
            "HIGH",
            EudiLegalBasis.EIDAS_2_ARF_PID_ONBOARDING,
            EudiPidStatus.BOUND,
            "EudiPidBound",
            null,
            "mnd-12345678",
            1765526400000L
        );
        assertEquals(eudi, EudiPidChangedV1.fromAvroBytes(eudi.toAvroBytes()));
        assertEquals(eudi, EudiPidChangedV1.fromAvroRecord(eudi.toAvroRecord()));

        DataActShareChangedV1 share = new DataActShareChangedV1(
            "66666666-6666-4666-8666-666666666601",
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "vref-0123456789ab",
            "oem-fleet-analytics",
            "22222222-2222-4222-8222-222222222201",
            DataActShareStatus.ACTIVE,
            "DataActShareConfirmed",
            List.of("CHARGING_SESSION_REF", "CDR_SETTLEMENT_DATA"),
            "mnd-12345678",
            1765526400000L
        );
        DataActShareChangedV1 decodedShare = DataActShareChangedV1.fromAvroBytes(share.toAvroBytes());
        assertEquals(share, decodedShare);
        assertThrows(UnsupportedOperationException.class, () -> decodedShare.dataCategories().add("EXTRA"));
    }

    @Test
    void generatedBindingsRoundTripAvroBinaryForRemainingConsentTopics() throws IOException {
        SafeguardChangedV1 safeguard = new SafeguardChangedV1(
            "77777777-7777-4777-8777-777777777701",
            "tr-evpnc-emsp-01",
            1L,
            "gireve",
            "FR",
            SafeguardMechanism.KVKK_STANDARD_CONTRACT,
            SafeguardStatus.ACTIVE,
            SafeguardChangeType.ACTIVATED,
            "KVKK-SCC-2026-001",
            "2026-12-01",
            1765526400000L,
            null,
            1765526400000L
        );
        assertEquals(safeguard, SafeguardChangedV1.fromAvroBytes(safeguard.toAvroBytes()));
        assertEquals(safeguard, SafeguardChangedV1.fromAvroRecord(safeguard.toAvroRecord()));

        NoticePublishedV1 notice = new NoticePublishedV1(
            "88888888-8888-4888-8888-888888888801",
            "tr-evpnc-emsp-01",
            "ROAMING_TOKEN_SYNC",
            "v1.2.0",
            "tr-TR",
            "sha256:" + "a".repeat(64),
            NoticeStatus.ACTIVE,
            1765526400000L
        );
        assertEquals(notice, NoticePublishedV1.fromAvroBytes(notice.toAvroBytes()));

        RightsRequestChangedV1 rights = new RightsRequestChangedV1(
            "99999999-9999-4999-8999-999999999901",
            "tr-evpnc-emsp-01",
            1L,
            "drv_01J9Z8X7W6V5U4T3S2R1",
            RightsRequestType.ERASURE,
            RightsRequestStatus.FULFILLED,
            List.of("22222222-2222-4222-8222-222222222201"),
            1766131200000L,
            1768118400000L,
            1765526400000L
        );
        RightsRequestChangedV1 decodedRights = RightsRequestChangedV1.fromAvroBytes(rights.toAvroBytes());
        assertEquals(rights, decodedRights);
        assertThrows(UnsupportedOperationException.class,
            () -> decodedRights.revokedGrantIds().add("extra"));

        RevocationPropagationChangedV1 prop = new RevocationPropagationChangedV1(
            "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaa01",
            "tr-evpnc-emsp-01",
            "22222222-2222-4222-8222-222222222201",
            2L,
            "drv_01J9Z8X7W6V5U4T3S2R1",
            "gireve",
            "ROAMING_TOKEN_SYNC",
            "USER_WITHDREW_CONSENT",
            PropagationStatus.DELIVERED,
            1,
            1765527300000L,
            1765526450000L,
            1765526450000L
        );
        assertEquals(prop, RevocationPropagationChangedV1.fromAvroBytes(prop.toAvroBytes()));
        assertEquals(prop, RevocationPropagationChangedV1.fromAvroRecord(prop.toAvroRecord()));
    }

    @Test
    void apicurioRegistryManifestAndFingerprintsPassValidation() throws IOException {
        ContractValidator cv = new ContractValidator();
        JsonNode asyncApi = cv.parseStrictYaml(
            Files.readString(repoRoot().resolve("asyncapi/roaming-consent-events-v1.yaml"), StandardCharsets.UTF_8));
        ApicurioCompatibilityChecker checker = new ApicurioCompatibilityChecker();
        List<String> errors = checker.validate(repoRoot(), asyncApi);
        assertEquals(List.of(), errors, () -> "Apicurio validation errors: " + errors);
    }

    @Test
    void apicurioManifestNegativeMutationsAreDetected(@TempDir Path emptyDir) throws IOException {
        ContractValidator cv = new ContractValidator();
        JsonNode asyncApi = cv.parseStrictYaml(
            Files.readString(repoRoot().resolve("asyncapi/roaming-consent-events-v1.yaml"), StandardCharsets.UTF_8));
        ApicurioCompatibilityChecker checker = new ApicurioCompatibilityChecker();

        assertTrue(checker.validate(emptyDir, asyncApi).stream()
            .anyMatch(e -> e.contains("Missing Apicurio registry manifest")));

        ObjectNode orig = (ObjectNode) JSON.readTree(
            Files.readString(repoRoot().resolve("avro/apicurio-registry-manifest.json"), StandardCharsets.UTF_8));

        ObjectNode badRules = orig.deepCopy();
        badRules.put("registryVendor", "other");
        badRules.put("ccompatApiVersion", "v6");
        badRules.put("namingStrategy", "RecordNameStrategy");
        ObjectNode firstArtifact = (ObjectNode) badRules.path("artifacts").get(0);
        firstArtifact.put("compatibilityRule", "NONE");
        firstArtifact.put("validityRule", "SYNTAX_ONLY");
        firstArtifact.put("canonicalFingerprintSha256", "0".repeat(64));
        firstArtifact.put("topic", "ev.consent.nonexistent.v1");
        ArrayNode baselines = JSON.createArrayNode();
        baselines.add("{\"type\":\"record\",\"name\":\"ConsentGrantChangedV1\","
            + "\"namespace\":\"com.evpnc.consent.events.v1\","
            + "\"fields\":[{\"name\":\"grantId\",\"type\":\"string\"},"
            + "{\"name\":\"legacyRequired\",\"type\":\"string\"}]}");
        firstArtifact.set("baselineSchemas", baselines);

        List<String> errs = checker.validateManifest(repoRoot().resolve("avro"), badRules, asyncApi);
        assertContainsError(errs, "registryVendor must be 'apicurio'");
        assertContainsError(errs, "ccompatApiVersion must be 'v7'");
        assertContainsError(errs, "namingStrategy must be 'TopicNameStrategy'");
        assertContainsError(errs, "compatibilityRule must be 'BACKWARD_TRANSITIVE'");
        assertContainsError(errs, "validityRule must be 'FULL'");
        assertContainsError(errs, "canonicalFingerprintSha256 mismatch");
        assertContainsError(errs, "not declared in AsyncAPI");
        assertContainsError(errs, "BACKWARD_TRANSITIVE");

        ObjectNode missingSubject = orig.deepCopy();
        ((ArrayNode) missingSubject.path("artifacts")).remove(2);
        assertContainsError(
            checker.validateManifest(repoRoot().resolve("avro"), missingSubject, asyncApi),
            "Missing Apicurio artifact entry");
    }

    @Test
    void apicurioRemoteCcompatV7CompatibilityEndpointCheck() throws IOException {
        AtomicInteger mode = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/apis/ccompat/v7/compatibility/subjects/", exchange -> {
            byte[] body;
            int status;
            int currentMode = mode.get();
            if (currentMode == 0) {
                status = 200;
                body = "{\"is_compatible\":true}".getBytes(StandardCharsets.UTF_8);
            } else if (currentMode == 1) {
                status = 200;
                body = "{\"is_compatible\":false}".getBytes(StandardCharsets.UTF_8);
            } else if (currentMode == 2) {
                status = 404;
                body = "{\"message\":\"Artifact not found\"}".getBytes(StandardCharsets.UTF_8);
            } else {
                status = 500;
                body = "{\"message\":\"Internal error\"}".getBytes(StandardCharsets.UTF_8);
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        try {
            URI baseUri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/apis/ccompat/v7");
            ApicurioCompatibilityChecker checker = new ApicurioCompatibilityChecker();

            mode.set(0);
            assertEquals(List.of(), checker.checkRemoteCompatibility(baseUri, repoRoot()));

            mode.set(1);
            List<String> incompatible = checker.checkRemoteCompatibility(baseUri, repoRoot());
            assertEquals(10, incompatible.size());
            assertTrue(incompatible.get(0).contains("incompatible"));

            mode.set(2);
            assertEquals(List.of(), checker.checkRemoteCompatibility(baseUri, repoRoot()));

            mode.set(3);
            List<String> httpErr = checker.checkRemoteCompatibility(baseUri, repoRoot());
            assertTrue(httpErr.stream().anyMatch(e -> e.contains("HTTP 500")));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void codegenDriftDetectionCatchesStaleBinding(@TempDir Path tmpRepo) throws IOException {
        Path avroCopy = Files.createDirectories(tmpRepo.resolve("avro"));
        for (String fname : List.of(
            "ev.consent.grant-changed.v1.avsc",
            "ev.consent.grant-event-logged.v1.avsc",
            "ev.consent.decision-logged.v1.avsc"
        )) {
            Files.copy(repoRoot().resolve("avro").resolve(fname), avroCopy.resolve(fname));
        }
        AvroJava26Codegen codegen = new AvroJava26Codegen();
        Path srcMain = Files.createDirectories(tmpRepo.resolve("src/main/java"));
        codegen.generate(avroCopy, srcMain);
        assertEquals(List.of(), codegen.verifyUpToDate(tmpRepo));

        Path drifted = srcMain.resolve("com/evpnc/consent/events/v1/GrantStatus.java");
        Files.writeString(drifted, "package com.evpnc.consent.events.v1;\npublic enum GrantStatus { ACTIVE }\n",
            StandardCharsets.UTF_8);
        List<String> driftErrs = codegen.verifyUpToDate(tmpRepo);
        assertContainsError(driftErrs, "Out-of-date generated Avro binding");
    }

    @Test
    void nullableEnumSchemaGeneratesUnionExtractorHelper(@TempDir Path tmpAvro) throws IOException {
        String schemaJson = """
            {
              "type": "record",
              "name": "SampleNullableEnumV1",
              "namespace": "com.evpnc.consent.events.v1",
              "fields": [
                { "name": "id", "type": "string" },
                {
                  "name": "mode",
                  "type": [
                    "null",
                    { "type": "enum", "name": "SampleMode", "symbols": ["FAST", "SAFE"] }
                  ],
                  "default": null
                }
              ]
            }
            """;
        Files.writeString(tmpAvro.resolve("ev.consent.sample.v1.avsc"), schemaJson, StandardCharsets.UTF_8);
        AvroJava26Codegen codegen = new AvroJava26Codegen();
        var rendered = codegen.renderAll(tmpAvro);
        String dtoSrc = rendered.get(Path.of("com/evpnc/consent/events/v1/SampleNullableEnumV1.java"));
        assertNotNull(dtoSrc);
        assertTrue(dtoSrc.contains("nullableEnumSchema(\"mode\")"),
            () -> "Expected nullableEnumSchema helper usage in:\n" + dtoSrc);
        assertTrue(dtoSrc.contains("filter(s -> s.getType() == Schema.Type.ENUM)"),
            () -> "Expected union ENUM extraction in:\n" + dtoSrc);
    }

    private static void assertContainsError(List<String> errors, String substring) {
        assertTrue(errors.stream().anyMatch(e -> e.contains(substring)),
            () -> "Expected error containing '" + substring + "' but got: " + errors);
    }
}
