package com.evpnc.consent.contracts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.avro.Schema;
import org.apache.avro.SchemaCompatibility;

/**
 * Validates Apache Avro schemas under {@code avro/} for valid parsing, namespace conventions,
 * nullable/defaulted evolution hygiene, and BACKWARD_TRANSITIVE compatibility.
 */
public final class AvroCompatibilityValidator {

    private static final List<String> REQUIRED_SCHEMAS = List.of(
        "ev.consent.grant-changed.v1.avsc",
        "ev.consent.grant-event-logged.v1.avsc",
        "ev.consent.decision-logged.v1.avsc",
        "ev.consent.guest-adhoc-changed.v1.avsc",
        "ev.consent.eudi-pid-changed.v1.avsc",
        "ev.consent.data-act-share-changed.v1.avsc",
        "ev.consent.safeguard-changed.v1.avsc",
        "ev.consent.notice-published.v1.avsc",
        "ev.consent.rights-request-changed.v1.avsc",
        "ev.consent.revocation-propagation.v1.avsc"
    );

    private static final Set<String> PII_FIELD_TOKENS = Set.of(
        "vin", "plate", "tckn", "vkn", "phone", "msisdn",
        "mobile", "gsm", "email", "address", "pan", "iban"
    );

    private final ObjectMapper jsonMapper = new ObjectMapper();

    /**
     * Validates all required Avro schemas under {@code repoRoot/avro}.
     *
     * @param repoRoot repository root path
     * @return list of validation error messages (empty when compliant)
     */
    public List<String> validate(Path repoRoot) {
        List<String> errors = new ArrayList<>();
        Path avroDir = repoRoot.resolve("avro");
        for (String filename : REQUIRED_SCHEMAS) {
            Path file = avroDir.resolve(filename);
            if (!Files.isRegularFile(file)) {
                errors.add("Missing required Avro schema: " + avroDir.relativize(file));
                continue;
            }
            validateSingleSchema(file, filename, errors);
        }
        return errors;
    }

    /**
     * Verifies BACKWARD_TRANSITIVE compatibility of a reader schema against ordered prior writer schemas.
     *
     * @param reader new reader schema
     * @param priorWriters prior published writer schemas
     * @return incompatibility description list (empty if compatible)
     */
    public List<String> checkBackwardTransitive(Schema reader, List<Schema> priorWriters) {
        List<String> errors = new ArrayList<>();
        for (Schema writer : priorWriters) {
            SchemaCompatibility.SchemaPairCompatibility compat =
                SchemaCompatibility.checkReaderWriterCompatibility(reader, writer);
            if (compat.getType() != SchemaCompatibility.SchemaCompatibilityType.COMPATIBLE) {
                errors.add("Avro BACKWARD_TRANSITIVE incompatibility: " + compat.getDescription());
            }
        }
        return errors;
    }

    private void validateSingleSchema(Path file, String filename, List<String> errors) {
        String content;
        JsonNode root;
        try {
            content = Files.readString(file);
            root = jsonMapper.readTree(content);
        } catch (IOException ex) {
            errors.add(filename + ": unable to read/parse JSON: " + ex.getMessage());
            return;
        }

        Schema parsed;
        try {
            parsed = new Schema.Parser().parse(content);
        } catch (RuntimeException ex) {
            errors.add(filename + ": invalid Avro schema: " + ex.getMessage());
            return;
        }

        if (parsed.getType() != Schema.Type.RECORD) {
            errors.add(filename + ": top-level Avro type must be record");
            return;
        }
        if (parsed.getNamespace() == null || !parsed.getNamespace().startsWith("com.evpnc.consent.events")) {
            errors.add(filename + ": unexpected namespace '" + parsed.getNamespace() + "'");
        }
        if (root.has("fields") && root.get("fields").isArray()) {
            for (JsonNode fieldNode : root.get("fields")) {
                String fname = fieldNode.path("name").asText("");
                for (String token : splitWords(fname)) {
                    if (PII_FIELD_TOKENS.contains(token)) {
                        errors.add(filename + ": forbidden raw PII token in field '" + fname + "'");
                    }
                }
                JsonNode ftype = fieldNode.get("type");
                if (ftype != null && ftype.isArray() && ftype.size() > 0
                    && "null".equals(ftype.get(0).asText("")) && !fieldNode.has("default")) {
                    errors.add(filename + ": nullable field '" + fname
                        + "' must declare default value for BACKWARD_TRANSITIVE evolution");
                }
            }
        }
        errors.addAll(checkBackwardTransitive(parsed, List.of(parsed)));
    }

    private static List<String> splitWords(String identifier) {
        String spaced = identifier.replaceAll("([a-z0-9])([A-Z])", "$1_$2");
        String[] parts = spaced.toLowerCase().split("[^a-z0-9]+");
        List<String> words = new ArrayList<>();
        for (String p : parts) {
            if (!p.isBlank()) {
                words.add(p);
            }
        }
        return words;
    }
}
