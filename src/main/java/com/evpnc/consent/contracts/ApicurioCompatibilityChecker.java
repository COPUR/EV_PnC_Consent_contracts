package com.evpnc.consent.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.avro.Schema;
import org.apache.avro.SchemaNormalization;

/**
 * Verifies the Apicurio Schema Registry manifest, canonical SHA-256 Avro fingerprints,
 * {@code BACKWARD_TRANSITIVE} compatibility across baselines, and optional Apicurio ccompat v7
 * REST compatibility checks in CI.
 */
public final class ApicurioCompatibilityChecker {

    private static final String MANIFEST_FILENAME = "apicurio-registry-manifest.json";
    private static final Map<String, String> REQUIRED_SCHEMA_TOPICS = Map.of(
        "ev.consent.grant-changed.v1.avsc", "ev.consent.grant-changed.v1",
        "ev.consent.grant-event-logged.v1.avsc", "ev.consent.grant-event-logged.v1",
        "ev.consent.decision-logged.v1.avsc", "ev.consent.decision-logged.v1",
        "ev.consent.guest-adhoc-changed.v1.avsc", "ev.consent.guest-adhoc-changed.v1",
        "ev.consent.eudi-pid-changed.v1.avsc", "ev.consent.eudi-pid-changed.v1",
        "ev.consent.data-act-share-changed.v1.avsc", "ev.consent.data-act-share-changed.v1",
        "ev.consent.safeguard-changed.v1.avsc", "ev.consent.safeguard-changed.v1",
        "ev.consent.notice-published.v1.avsc", "ev.consent.notice-published.v1",
        "ev.consent.rights-request-changed.v1.avsc", "ev.consent.rights-request-changed.v1",
        "ev.consent.revocation-propagation.v1.avsc", "ev.consent.revocation-propagation.v1"
    );

    private final ObjectMapper jsonMapper = new ObjectMapper();
    private final AvroCompatibilityValidator compatibilityValidator = new AvroCompatibilityValidator();

    /**
     * Computes the lowercase 64-character SHA-256 Avro Parsing Canonical Form fingerprint.
     *
     * @param schema parsed Avro schema
     * @return 64-char lowercase hexadecimal digest
     */
    public static String sha256CanonicalFingerprint(Schema schema) {
        try {
            byte[] digest = SchemaNormalization.parsingFingerprint("SHA-256", schema);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    /**
     * Validates {@code avro/apicurio-registry-manifest.json} under {@code repoRoot/avro} against
     * {@code *.avsc} files and AsyncAPI channels.
     *
     * @param repoRoot repository root path
     * @param asyncApi parsed AsyncAPI specification (nullable when upstream YAML failed)
     * @return list of validation errors (empty when compliant)
     */
    public List<String> validate(Path repoRoot, JsonNode asyncApi) {
        List<String> errors = new ArrayList<>();
        Path avroDir = repoRoot.resolve("avro");
        Path manifestFile = avroDir.resolve(MANIFEST_FILENAME);
        if (!Files.isRegularFile(manifestFile)) {
            errors.add("Missing Apicurio registry manifest: avro/" + MANIFEST_FILENAME);
            return errors;
        }
        JsonNode manifest;
        try {
            manifest = jsonMapper.readTree(Files.readString(manifestFile, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            errors.add(MANIFEST_FILENAME + ": invalid JSON: " + ex.getMessage());
            return errors;
        }
        errors.addAll(validateManifest(avroDir, manifest, asyncApi));
        return errors;
    }

    /**
     * Validates a parsed Apicurio registry manifest node against {@code avroDir} and AsyncAPI.
     *
     * @param avroDir directory containing Avro {@code *.avsc} files
     * @param manifest parsed manifest root JSON node
     * @param asyncApi parsed AsyncAPI YAML root (nullable)
     * @return list of validation errors (empty when compliant)
     */
    public List<String> validateManifest(Path avroDir, JsonNode manifest, JsonNode asyncApi) {
        List<String> errors = new ArrayList<>();
        if (manifest == null || !manifest.isObject()) {
            return List.of(MANIFEST_FILENAME + ": root must be a JSON object");
        }
        if (!"apicurio".equals(manifest.path("registryVendor").asText(""))) {
            errors.add(MANIFEST_FILENAME + ": registryVendor must be 'apicurio'");
        }
        if (!"v7".equals(manifest.path("ccompatApiVersion").asText(""))) {
            errors.add(MANIFEST_FILENAME + ": ccompatApiVersion must be 'v7'");
        }
        if (!"TopicNameStrategy".equals(manifest.path("namingStrategy").asText(""))) {
            errors.add(MANIFEST_FILENAME + ": namingStrategy must be 'TopicNameStrategy'");
        }
        if (!"BACKWARD_TRANSITIVE".equals(manifest.path("defaultCompatibilityRule").asText(""))) {
            errors.add(MANIFEST_FILENAME + ": defaultCompatibilityRule must be 'BACKWARD_TRANSITIVE'");
        }

        Set<String> asyncTopics = collectAsyncTopics(asyncApi);
        JsonNode artifacts = manifest.path("artifacts");
        if (!artifacts.isArray() || artifacts.isEmpty()) {
            errors.add(MANIFEST_FILENAME + ": artifacts must be non-empty array");
            return errors;
        }

        Map<String, JsonNode> bySchemaFile = new HashMap<>();
        for (int i = 0; i < artifacts.size(); i++) {
            JsonNode art = artifacts.get(i);
            String schemaFile = art.path("schemaFile").asText("");
            bySchemaFile.put(schemaFile, art);
            validateArtifact(avroDir, art, asyncApi, asyncTopics, i, errors);
        }

        for (String reqFile : REQUIRED_SCHEMA_TOPICS.keySet()) {
            if (!bySchemaFile.containsKey(reqFile)) {
                errors.add(MANIFEST_FILENAME + ": Missing Apicurio artifact entry for '" + reqFile + "'");
            }
        }
        return errors;
    }

    /**
     * Posts every schema registered in {@code avro/apicurio-registry-manifest.json} (or the
     * canonical fallback map) to an Apicurio ccompat v7 compatibility endpoint
     * ({@code /compatibility/subjects/<subject>/versions/latest}).
     *
     * @param registryBaseUrl Apicurio ccompat v7 base URI
     * @param repoRoot repository root containing {@code avro/}
     * @return list of incompatibility, HTTP, or transport errors
     */
    public List<String> checkRemoteCompatibility(URI registryBaseUrl, Path repoRoot) {
        List<String> errors = new ArrayList<>();
        Path avroDir = repoRoot.resolve("avro");
        Map<String, String> subjectFiles = resolveRemoteSubjectMap(avroDir, errors);
        if (!errors.isEmpty()) {
            return errors;
        }
        String base = registryBaseUrl.toString().replaceAll("/+$", "");
        HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

        for (Map.Entry<String, String> entry : subjectFiles.entrySet()) {
            String subject = entry.getKey();
            String schemaFile = entry.getValue();
            Path file = avroDir.resolve(schemaFile);
            if (!Files.isRegularFile(file)) {
                errors.add("Missing Avro schema for remote compatibility check: " + schemaFile);
                continue;
            }
            checkSingleRemoteSubject(client, base, subject, file, errors);
        }
        return errors;
    }

    private Map<String, String> resolveRemoteSubjectMap(Path avroDir, List<String> errors) {
        Map<String, String> subjectFiles = new LinkedHashMap<>();
        Path manifestFile = avroDir.resolve(MANIFEST_FILENAME);
        if (Files.isRegularFile(manifestFile)) {
            try {
                JsonNode manifest = jsonMapper.readTree(Files.readString(manifestFile, StandardCharsets.UTF_8));
                JsonNode artifacts = manifest.path("artifacts");
                if (artifacts.isArray()) {
                    for (JsonNode art : artifacts) {
                        String artifactId = art.path("artifactId").asText("");
                        String schemaFile = art.path("schemaFile").asText("");
                        if (!artifactId.isBlank() && !schemaFile.isBlank()) {
                            subjectFiles.put(artifactId, schemaFile);
                        }
                    }
                }
            } catch (IOException ex) {
                errors.add(MANIFEST_FILENAME + ": unable to read for remote check: " + ex.getMessage());
                return subjectFiles;
            }
        }
        if (subjectFiles.isEmpty()) {
            for (Map.Entry<String, String> entry : REQUIRED_SCHEMA_TOPICS.entrySet()) {
                subjectFiles.put(entry.getValue() + "-value", entry.getKey());
            }
        }
        return subjectFiles;
    }

    private void validateArtifact(
        Path avroDir, JsonNode art, JsonNode asyncApi, Set<String> asyncTopics, int index, List<String> errors
    ) {
        String prefix = MANIFEST_FILENAME + " [" + index + "]";
        String artifactId = art.path("artifactId").asText("");
        String topic = art.path("topic").asText("");
        String schemaFile = art.path("schemaFile").asText("");

        if (!(topic + "-value").equals(artifactId)) {
            errors.add(prefix + ": artifactId '" + artifactId + "' must follow TopicNameStrategy '"
                + topic + "-value'");
        }
        if (asyncApi != null && !asyncTopics.contains(topic)) {
            errors.add(prefix + ": topic '" + topic + "' not declared in AsyncAPI");
        }
        if (!"AVRO".equals(art.path("artifactType").asText(""))) {
            errors.add(prefix + ": artifactType must be 'AVRO'");
        }
        if (!"BACKWARD_TRANSITIVE".equals(art.path("compatibilityRule").asText(""))) {
            errors.add(prefix + ": compatibilityRule must be 'BACKWARD_TRANSITIVE'");
        }
        if (!"FULL".equals(art.path("validityRule").asText(""))) {
            errors.add(prefix + ": validityRule must be 'FULL'");
        }

        Path schemaPath = avroDir.resolve(schemaFile);
        if (!Files.isRegularFile(schemaPath)) {
            errors.add(prefix + ": missing schemaFile '" + schemaFile + "'");
            return;
        }
        Schema current;
        try {
            current = new Schema.Parser().parse(Files.readString(schemaPath, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ex) {
            errors.add(prefix + ": unable to parse " + schemaFile + ": " + ex.getMessage());
            return;
        }
        String actualFp = sha256CanonicalFingerprint(current);
        String declaredFp = art.path("canonicalFingerprintSha256").asText("");
        if (!actualFp.equals(declaredFp)) {
            errors.add(prefix + ": canonicalFingerprintSha256 mismatch for '" + schemaFile
                + "' (expected " + actualFp + ", found " + declaredFp + ")");
        }

        List<Schema> priorWriters = new ArrayList<>();
        priorWriters.add(current);
        JsonNode baselines = art.path("baselineSchemas");
        if (baselines.isArray()) {
            for (JsonNode baseNode : baselines) {
                try {
                    priorWriters.add(new Schema.Parser().parse(baseNode.asText("")));
                } catch (RuntimeException ex) {
                    errors.add(prefix + ": invalid baseline Avro schema: " + ex.getMessage());
                }
            }
        }
        errors.addAll(compatibilityValidator.checkBackwardTransitive(current, priorWriters));
    }

    private void checkSingleRemoteSubject(
        HttpClient client, String base, String subject, Path schemaFile, List<String> errors
    ) {
        try {
            String rawSchema = Files.readString(schemaFile, StandardCharsets.UTF_8);
            ObjectNode payload = jsonMapper.createObjectNode();
            payload.put("schema", rawSchema);
            payload.put("schemaType", "AVRO");
            String encodedSubject = URLEncoder.encode(subject, StandardCharsets.UTF_8);
            URI uri = URI.create(base + "/compatibility/subjects/" + encodedSubject + "/versions/latest");
            HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/vnd.schemaregistry.v1+json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(payload)))
                .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = resp.statusCode();
            if (status == 404) {
                return;
            }
            if (status != 200) {
                errors.add("Apicurio remote check failed for '" + subject + "': HTTP " + status);
                return;
            }
            JsonNode respBody = jsonMapper.readTree(resp.body());
            if (!respBody.path("is_compatible").asBoolean(false)) {
                errors.add("Apicurio remote check reported incompatible schema for '" + subject + "'");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            errors.add("Apicurio remote check interrupted for '" + subject + "'");
        } catch (IOException | RuntimeException ex) {
            errors.add("Apicurio remote check error for '" + subject + "': " + ex.getMessage());
        }
    }

    private static Set<String> collectAsyncTopics(JsonNode asyncApi) {
        Set<String> topics = new HashSet<>();
        if (asyncApi == null) {
            return topics;
        }
        asyncApi.path("channels").properties().forEach(entry -> {
            String addr = entry.getValue().path("address").asText("");
            if (!addr.isBlank()) {
                topics.add(addr);
            }
        });
        return topics;
    }
}
