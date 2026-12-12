package com.evpnc.consent.contracts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.apache.avro.Schema;

/**
 * Deterministic Java 26 record and enum generator for Consent Apache Avro schemas.
 * Generates Checkstyle-compliant, {@code -Xlint:all -Werror}-clean immutable DTOs with
 * Apache Avro binary serialization round-trip methods and enforces zero drift in CI.
 */
public final class AvroJava26Codegen {

    private static final String SCHEMA_JSON_PREFIX = "    public static final String SCHEMA_JSON = \"";

    /**
     * Renders all Java 26 binding source files for {@code *.avsc} schemas under {@code avroDir}.
     *
     * @param avroDir directory containing {@code *.avsc} schema files
     * @return ordered map of relative source path (under {@code src/main/java}) to Java source text
     * @throws IOException if schemas cannot be listed or read
     */
    public Map<Path, String> renderAll(Path avroDir) throws IOException {
        if (!Files.isDirectory(avroDir)) {
            throw new IOException("Missing Avro directory: " + avroDir);
        }
        List<Path> schemaFiles;
        try (Stream<Path> stream = Files.list(avroDir)) {
            schemaFiles = stream
                .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".avsc"))
                .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                .toList();
        }
        Map<Path, String> rendered = new LinkedHashMap<>();
        for (Path schemaFile : schemaFiles) {
            String rawJson = Files.readString(schemaFile, StandardCharsets.UTF_8);
            Schema recordSchema = new Schema.Parser().parse(rawJson);
            if (recordSchema.getType() != Schema.Type.RECORD) {
                throw new IOException(schemaFile.getFileName() + ": top-level Avro schema must be a record");
            }
            String pkg = recordSchema.getNamespace();
            Path pkgDir = Path.of(pkg.replace('.', '/'));
            for (Schema.Field field : recordSchema.getFields()) {
                Schema baseType = unwrapNullable(field.schema());
                if (baseType.getType() == Schema.Type.ENUM) {
                    String enumPkg = baseType.getNamespace() != null ? baseType.getNamespace() : pkg;
                    Path enumRel = Path.of(enumPkg.replace('.', '/'), baseType.getName() + ".java");
                    rendered.put(enumRel, renderEnum(enumPkg, baseType));
                }
            }
            Path recordRel = pkgDir.resolve(recordSchema.getName() + ".java");
            rendered.put(recordRel, renderRecord(pkg, recordSchema));
        }
        return rendered;
    }

    /**
     * Generates and writes Java 26 Avro DTO/enum source files under {@code outputSourceRoot}.
     *
     * @param avroDir directory containing {@code *.avsc} files
     * @param outputSourceRoot target Java source root (e.g. {@code src/main/java})
     * @return list of written file paths in deterministic order
     * @throws IOException on read or write failure
     */
    public List<Path> generate(Path avroDir, Path outputSourceRoot) throws IOException {
        Map<Path, String> sources = renderAll(avroDir);
        List<Path> written = new ArrayList<>();
        for (Map.Entry<Path, String> entry : sources.entrySet()) {
            Path target = outputSourceRoot.resolve(entry.getKey());
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
            }
            Files.writeString(target, entry.getValue(), StandardCharsets.UTF_8);
            written.add(target);
        }
        return written;
    }

    /**
     * Verifies committed Java 26 Avro bindings under {@code repoRoot/src/main/java} match {@code repoRoot/avro}.
     *
     * @param repoRoot repository root path
     * @return list of drift or missing binding error messages (empty when up to date)
     */
    public List<String> verifyUpToDate(Path repoRoot) {
        List<String> errors = new ArrayList<>();
        Path avroDir = repoRoot.resolve("avro");
        if (!Files.isDirectory(avroDir)) {
            errors.add("Missing Avro directory for codegen check: " + avroDir);
            return errors;
        }
        Map<Path, String> expected;
        try {
            expected = renderAll(avroDir);
        } catch (IOException | RuntimeException ex) {
            errors.add("Avro Java 26 codegen failed: " + ex.getMessage());
            return errors;
        }
        if (expected.isEmpty()) {
            errors.add("No Avro schemas found under " + avroDir);
            return errors;
        }
        Path srcMain = repoRoot.resolve("src/main/java");
        for (Map.Entry<Path, String> entry : expected.entrySet()) {
            Path committed = srcMain.resolve(entry.getKey());
            if (!Files.isRegularFile(committed)) {
                errors.add("Missing generated Avro binding: " + entry.getKey());
                continue;
            }
            try {
                String actual = Files.readString(committed, StandardCharsets.UTF_8);
                if (!entry.getValue().equals(actual)) {
                    errors.add("Out-of-date generated Avro binding: " + entry.getKey()
                        + " (re-run AvroJava26Codegen)");
                }
            } catch (IOException ex) {
                errors.add("Unable to read generated Avro binding " + entry.getKey() + ": " + ex.getMessage());
            }
        }
        return errors;
    }

    /**
     * CLI entry point supporting {@code --generate <avroDir> <srcRoot>} and {@code --fingerprints <avroDir>}.
     *
     * @param args CLI arguments
     * @throws IOException on I/O failure
     */
    public static void main(String[] args) throws IOException {
        if (args.length == 3 && "--generate".equals(args[0])) {
            List<Path> paths = new AvroJava26Codegen().generate(Path.of(args[1]), Path.of(args[2]));
            for (Path p : paths) {
                System.out.println("Generated: " + p);
            }
            return;
        }
        if (args.length == 2 && "--fingerprints".equals(args[0])) {
            try (Stream<Path> stream = Files.list(Path.of(args[1]))) {
                stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".avsc"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .forEach(p -> printFingerprint(p));
            }
            return;
        }
        throw new IllegalArgumentException(
            "Usage: AvroJava26Codegen --generate <avroDir> <srcRoot> | --fingerprints <avroDir>");
    }

    private static void printFingerprint(Path file) {
        try {
            Schema schema = new Schema.Parser().parse(Files.readString(file, StandardCharsets.UTF_8));
            System.out.println(file.getFileName() + " -> "
                + ApicurioCompatibilityChecker.sha256CanonicalFingerprint(schema));
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String renderEnum(String pkg, Schema enumSchema) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n");
        sb.append("/** Generated from Apache Avro enum {@code ").append(enumSchema.getFullName()).append("}. */\n");
        sb.append("public enum ").append(enumSchema.getName()).append(" {\n");
        List<String> symbols = enumSchema.getEnumSymbols();
        for (int i = 0; i < symbols.size(); i++) {
            sb.append("    ").append(symbols.get(i));
            if (i + 1 < symbols.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("}\n");
        return sb.toString();
    }

    private static String renderRecord(String pkg, Schema recordSchema) {
        List<Schema.Field> fields = recordSchema.getFields();
        boolean hasArray = fields.stream().anyMatch(f -> unwrapNullable(f.schema()).getType() == Schema.Type.ARRAY);
        boolean hasNullableEnum = fields.stream()
            .anyMatch(f -> isNullable(f.schema()) && unwrapNullable(f.schema()).getType() == Schema.Type.ENUM);

        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n");
        appendImports(sb, hasArray);
        sb.append("/**\n");
        sb.append(" * Generated Java 26 Avro DTO for {@code ").append(recordSchema.getFullName()).append("}.\n");
        sb.append(" */\n");
        sb.append("public record ").append(recordSchema.getName()).append("(\n");
        for (int i = 0; i < fields.size(); i++) {
            Schema.Field f = fields.get(i);
            sb.append("    ").append(javaType(f.schema())).append(' ').append(f.name());
            if (i + 1 < fields.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append(") {\n\n");
        appendSchemaConstant(sb, recordSchema.toString());
        sb.append("\n    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);\n\n");
        appendCompactConstructor(sb, recordSchema.getName(), fields);
        appendToAvroRecord(sb, fields);
        if (hasNullableEnum) {
            appendNullableEnumHelper(sb);
        }
        appendFromAvroRecord(sb, recordSchema.getName(), fields);
        appendByteCodecs(sb, recordSchema.getName());
        sb.append("}\n");
        return sb.toString();
    }

    private static void appendImports(StringBuilder sb, boolean hasArray) {
        sb.append("import java.io.ByteArrayInputStream;\n");
        sb.append("import java.io.ByteArrayOutputStream;\n");
        sb.append("import java.io.IOException;\n");
        if (hasArray) {
            sb.append("import java.util.ArrayList;\n");
            sb.append("import java.util.List;\n");
        }
        sb.append("import java.util.Objects;\n");
        sb.append("import org.apache.avro.Schema;\n");
        sb.append("import org.apache.avro.generic.GenericData;\n");
        sb.append("import org.apache.avro.generic.GenericDatumReader;\n");
        sb.append("import org.apache.avro.generic.GenericDatumWriter;\n");
        sb.append("import org.apache.avro.generic.GenericRecord;\n");
        sb.append("import org.apache.avro.io.BinaryDecoder;\n");
        sb.append("import org.apache.avro.io.BinaryEncoder;\n");
        sb.append("import org.apache.avro.io.DecoderFactory;\n");
        sb.append("import org.apache.avro.io.EncoderFactory;\n\n");
    }

    private static void appendSchemaConstant(StringBuilder sb, String compactJson) {
        String escaped = compactJson
            .replace("\\", "\\\\")
            .replace("\"", "\\\"");
        int maxFirstChunk = 120 - SCHEMA_JSON_PREFIX.length() - 1;
        int maxContChunk = 120 - 10 - 3;
        sb.append(SCHEMA_JSON_PREFIX);
        int idx = 0;
        int firstEnd = findSafeSplit(escaped, idx, Math.min(escaped.length(), idx + maxFirstChunk));
        sb.append(escaped, idx, firstEnd).append('"');
        idx = firstEnd;
        while (idx < escaped.length()) {
            int nextEnd = findSafeSplit(escaped, idx, Math.min(escaped.length(), idx + maxContChunk));
            sb.append("\n        + \"").append(escaped, idx, nextEnd).append('"');
            idx = nextEnd;
        }
        sb.append(";\n");
    }

    private static int findSafeSplit(String escaped, int start, int candidateEnd) {
        if (candidateEnd >= escaped.length()) {
            return escaped.length();
        }
        int end = candidateEnd;
        while (end > start && escaped.charAt(end - 1) == '\\') {
            end--;
        }
        return end > start ? end : candidateEnd;
    }

    private static void appendCompactConstructor(StringBuilder sb, String recordName, List<Schema.Field> fields) {
        sb.append("    /** Validates required Avro fields and freezes collection fields. */\n");
        sb.append("    public ").append(recordName).append(" {\n");
        for (Schema.Field f : fields) {
            boolean nullable = isNullable(f.schema());
            Schema base = unwrapNullable(f.schema());
            if (base.getType() == Schema.Type.ARRAY) {
                sb.append("        ").append(f.name()).append(" = ").append(f.name())
                    .append(" == null ? List.of() : List.copyOf(").append(f.name()).append(");\n");
            } else if (!nullable && !isPrimitiveJava(base)) {
                sb.append("        Objects.requireNonNull(").append(f.name())
                    .append(", \"").append(f.name()).append(" must not be null\");\n");
            }
        }
        sb.append("    }\n\n");
    }

    private static void appendToAvroRecord(StringBuilder sb, List<Schema.Field> fields) {
        sb.append("    /** Serializes this DTO into an Avro {@link GenericRecord}. */\n");
        sb.append("    public GenericRecord toAvroRecord() {\n");
        sb.append("        GenericRecord rec = new GenericData.Record(SCHEMA);\n");
        for (Schema.Field f : fields) {
            Schema base = unwrapNullable(f.schema());
            if (base.getType() == Schema.Type.ENUM) {
                if (isNullable(f.schema())) {
                    String sym = "new GenericData.EnumSymbol(nullableEnumSchema(\"" + f.name()
                        + "\"), " + f.name() + ".name())";
                    sb.append("        rec.put(\"").append(f.name()).append("\", ")
                        .append(f.name()).append(" == null ? null : ").append(sym).append(");\n");
                } else {
                    String sym = "new GenericData.EnumSymbol(SCHEMA.getField(\"" + f.name()
                        + "\").schema(), " + f.name() + ".name())";
                    sb.append("        rec.put(\"").append(f.name()).append("\", ").append(sym).append(");\n");
                }
            } else {
                sb.append("        rec.put(\"").append(f.name()).append("\", ").append(f.name()).append(");\n");
            }
        }
        sb.append("        return rec;\n");
        sb.append("    }\n\n");
    }

    private static void appendNullableEnumHelper(StringBuilder sb) {
        sb.append("    private static Schema nullableEnumSchema(String fieldName) {\n");
        sb.append("        return SCHEMA.getField(fieldName).schema().getTypes().stream()\n");
        sb.append("            .filter(s -> s.getType() == Schema.Type.ENUM)\n");
        sb.append("            .findFirst()\n");
        sb.append("            .orElseThrow();\n");
        sb.append("    }\n\n");
    }

    private static void appendFromAvroRecord(StringBuilder sb, String recordName, List<Schema.Field> fields) {
        sb.append("    /** Reconstructs {@link ").append(recordName)
            .append("} from an Avro {@link GenericRecord}. */\n");
        sb.append("    public static ").append(recordName).append(" fromAvroRecord(GenericRecord record) {\n");
        sb.append("        Objects.requireNonNull(record, \"record must not be null\");\n");
        for (Schema.Field f : fields) {
            Schema base = unwrapNullable(f.schema());
            if (base.getType() == Schema.Type.ARRAY) {
                sb.append("        List<String> ").append(f.name()).append("List = new ArrayList<>();\n");
                sb.append("        Object ").append(f.name()).append("Raw = record.get(\"").append(f.name())
                    .append("\");\n");
                sb.append("        if (").append(f.name()).append("Raw instanceof Iterable<?> items) {\n");
                sb.append("            for (Object item : items) {\n");
                sb.append("                ").append(f.name()).append("List.add(item.toString());\n");
                sb.append("            }\n");
                sb.append("        }\n");
            }
        }
        sb.append("        return new ").append(recordName).append("(\n");
        for (int i = 0; i < fields.size(); i++) {
            Schema.Field f = fields.get(i);
            sb.append("            ").append(readFieldExpr(f));
            if (i + 1 < fields.size()) {
                sb.append(',');
            }
            sb.append('\n');
        }
        sb.append("        );\n");
        sb.append("    }\n\n");
    }

    private static String readFieldExpr(Schema.Field f) {
        boolean nullable = isNullable(f.schema());
        Schema base = unwrapNullable(f.schema());
        String raw = "record.get(\"" + f.name() + "\")";
        return switch (base.getType()) {
            case STRING -> nullable
                ? raw + " == null ? null : " + raw + ".toString()"
                : raw + ".toString()";
            case LONG -> nullable
                ? "(" + raw + " instanceof Number n ? n.longValue() : null)"
                : "((Number) " + raw + ").longValue()";
            case INT -> nullable
                ? "(" + raw + " instanceof Number n ? n.intValue() : null)"
                : "((Number) " + raw + ").intValue()";
            case BOOLEAN -> nullable
                ? "(Boolean) " + raw
                : "((Boolean) " + raw + ").booleanValue()";
            case ENUM -> nullable
                ? raw + " == null ? null : " + base.getName() + ".valueOf(" + raw + ".toString())"
                : base.getName() + ".valueOf(" + raw + ".toString())";
            case ARRAY -> f.name() + "List";
            default -> throw new IllegalStateException("Unsupported Avro field type: " + base.getType());
        };
    }

    private static void appendByteCodecs(StringBuilder sb, String recordName) {
        sb.append("    /** Encodes this DTO as Avro binary payload bytes. */\n");
        sb.append("    public byte[] toAvroBytes() throws IOException {\n");
        sb.append("        ByteArrayOutputStream out = new ByteArrayOutputStream();\n");
        sb.append("        BinaryEncoder encoder = EncoderFactory.get().binaryEncoder(out, null);\n");
        sb.append("        new GenericDatumWriter<GenericRecord>(SCHEMA).write(toAvroRecord(), encoder);\n");
        sb.append("        encoder.flush();\n");
        sb.append("        return out.toByteArray();\n");
        sb.append("    }\n\n");

        sb.append("    /** Decodes {@link ").append(recordName).append("} from Avro binary payload bytes. */\n");
        sb.append("    public static ").append(recordName)
            .append(" fromAvroBytes(byte[] bytes) throws IOException {\n");
        sb.append("        Objects.requireNonNull(bytes, \"bytes must not be null\");\n");
        sb.append("        BinaryDecoder decoder = DecoderFactory.get()\n");
        sb.append("            .binaryDecoder(new ByteArrayInputStream(bytes), null);\n");
        sb.append("        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);\n");
        sb.append("        return fromAvroRecord(rec);\n");
        sb.append("    }\n");
    }

    private static boolean isNullable(Schema schema) {
        if (schema.getType() != Schema.Type.UNION) {
            return false;
        }
        return schema.getTypes().stream().anyMatch(s -> s.getType() == Schema.Type.NULL);
    }

    private static Schema unwrapNullable(Schema schema) {
        if (schema.getType() != Schema.Type.UNION) {
            return schema;
        }
        return schema.getTypes().stream()
            .filter(s -> s.getType() != Schema.Type.NULL)
            .findFirst()
            .orElse(schema);
    }

    private static boolean isPrimitiveJava(Schema base) {
        return switch (base.getType()) {
            case LONG, INT, BOOLEAN -> true;
            default -> false;
        };
    }

    private static String javaType(Schema schema) {
        boolean nullable = isNullable(schema);
        Schema base = unwrapNullable(schema);
        return switch (base.getType()) {
            case STRING -> "String";
            case LONG -> nullable ? "Long" : "long";
            case INT -> nullable ? "Integer" : "int";
            case BOOLEAN -> nullable ? "Boolean" : "boolean";
            case ENUM -> base.getName();
            case ARRAY -> "List<String>";
            default -> throw new IllegalStateException("Unsupported Avro type: " + base.getType());
        };
    }
}
