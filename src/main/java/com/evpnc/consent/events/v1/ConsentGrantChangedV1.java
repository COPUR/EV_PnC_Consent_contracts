package com.evpnc.consent.events.v1;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.BinaryDecoder;
import org.apache.avro.io.BinaryEncoder;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;

/**
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.ConsentGrantChangedV1}.
 */
public record ConsentGrantChangedV1(
    String grantId,
    String driverRef,
    String hubId,
    String purposeKey,
    GrantStatus status,
    List<String> allowedCategories,
    long version,
    Long expiresAtEpochMillis,
    long updatedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"ConsentGrantChangedV1\",\"namespace\":\"c"
        + "om.evpnc.consent.events.v1\",\"doc\":\"Compacted state event for roaming consent grants (Apicurio BACKWARD_"
        + "TRANSITIVE).\",\"fields\":[{\"name\":\"grantId\",\"type\":\"string\"},{\"name\":\"driverRef\",\"type\":\"st"
        + "ring\"},{\"name\":\"hubId\",\"type\":\"string\"},{\"name\":\"purposeKey\",\"type\":\"string\"},{\"name\":\""
        + "status\",\"type\":{\"type\":\"enum\",\"name\":\"GrantStatus\",\"symbols\":[\"ACTIVE\",\"REVOKED\",\"EXPIRED"
        + "\"]}},{\"name\":\"allowedCategories\",\"type\":{\"type\":\"array\",\"items\":\"string\"},\"default\":[]},{"
        + "\"name\":\"version\",\"type\":\"long\",\"default\":1},{\"name\":\"expiresAtEpochMillis\",\"type\":[\"null\""
        + ",\"long\"],\"default\":null},{\"name\":\"updatedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public ConsentGrantChangedV1 {
        Objects.requireNonNull(grantId, "grantId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(hubId, "hubId must not be null");
        Objects.requireNonNull(purposeKey, "purposeKey must not be null");
        Objects.requireNonNull(status, "status must not be null");
        allowedCategories = allowedCategories == null ? List.of() : List.copyOf(allowedCategories);
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("grantId", grantId);
        rec.put("driverRef", driverRef);
        rec.put("hubId", hubId);
        rec.put("purposeKey", purposeKey);
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("allowedCategories", allowedCategories);
        rec.put("version", version);
        rec.put("expiresAtEpochMillis", expiresAtEpochMillis);
        rec.put("updatedAtEpochMillis", updatedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link ConsentGrantChangedV1} from an Avro {@link GenericRecord}. */
    public static ConsentGrantChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        List<String> allowedCategoriesList = new ArrayList<>();
        Object allowedCategoriesRaw = record.get("allowedCategories");
        if (allowedCategoriesRaw instanceof Iterable<?> items) {
            for (Object item : items) {
                allowedCategoriesList.add(item.toString());
            }
        }
        return new ConsentGrantChangedV1(
            record.get("grantId").toString(),
            record.get("driverRef").toString(),
            record.get("hubId").toString(),
            record.get("purposeKey").toString(),
            GrantStatus.valueOf(record.get("status").toString()),
            allowedCategoriesList,
            ((Number) record.get("version")).longValue(),
            (record.get("expiresAtEpochMillis") instanceof Number n ? n.longValue() : null),
            ((Number) record.get("updatedAtEpochMillis")).longValue()
        );
    }

    /** Encodes this DTO as Avro binary payload bytes. */
    public byte[] toAvroBytes() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryEncoder encoder = EncoderFactory.get().binaryEncoder(out, null);
        new GenericDatumWriter<GenericRecord>(SCHEMA).write(toAvroRecord(), encoder);
        encoder.flush();
        return out.toByteArray();
    }

    /** Decodes {@link ConsentGrantChangedV1} from Avro binary payload bytes. */
    public static ConsentGrantChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
