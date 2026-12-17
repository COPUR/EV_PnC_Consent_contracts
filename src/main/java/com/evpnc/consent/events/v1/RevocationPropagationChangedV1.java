package com.evpnc.consent.events.v1;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.RevocationPropagationChangedV1}.
 */
public record RevocationPropagationChangedV1(
    String taskId,
    String tenantId,
    String grantId,
    long grantVersion,
    String driverRef,
    String hubId,
    String purposeCode,
    String reasonCode,
    PropagationStatus status,
    int attemptCount,
    long dueAtEpochMillis,
    Long deliveredAtEpochMillis,
    long changedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"RevocationPropagationChangedV1\",\"namesp"
        + "ace\":\"com.evpnc.consent.events.v1\",\"doc\":\"Compacted state event tracking revocation propagation deliv"
        + "ery within the 15-minute SLA.\",\"fields\":[{\"name\":\"taskId\",\"type\":\"string\"},{\"name\":\"tenantId"
        + "\",\"type\":\"string\"},{\"name\":\"grantId\",\"type\":\"string\"},{\"name\":\"grantVersion\",\"type\":\"lo"
        + "ng\",\"default\":2},{\"name\":\"driverRef\",\"type\":\"string\"},{\"name\":\"hubId\",\"type\":\"string\"},{"
        + "\"name\":\"purposeCode\",\"type\":\"string\"},{\"name\":\"reasonCode\",\"type\":\"string\"},{\"name\":\"sta"
        + "tus\",\"type\":{\"type\":\"enum\",\"name\":\"PropagationStatus\",\"symbols\":[\"PENDING\",\"DELIVERED\",\"F"
        + "AILED_RETRYABLE\",\"DEAD_LETTER\"]}},{\"name\":\"attemptCount\",\"type\":\"int\",\"default\":0},{\"name\":"
        + "\"dueAtEpochMillis\",\"type\":\"long\",\"default\":0},{\"name\":\"deliveredAtEpochMillis\",\"type\":[\"null"
        + "\",\"long\"],\"default\":null},{\"name\":\"changedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public RevocationPropagationChangedV1 {
        Objects.requireNonNull(taskId, "taskId must not be null");
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(grantId, "grantId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(hubId, "hubId must not be null");
        Objects.requireNonNull(purposeCode, "purposeCode must not be null");
        Objects.requireNonNull(reasonCode, "reasonCode must not be null");
        Objects.requireNonNull(status, "status must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("taskId", taskId);
        rec.put("tenantId", tenantId);
        rec.put("grantId", grantId);
        rec.put("grantVersion", grantVersion);
        rec.put("driverRef", driverRef);
        rec.put("hubId", hubId);
        rec.put("purposeCode", purposeCode);
        rec.put("reasonCode", reasonCode);
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("attemptCount", attemptCount);
        rec.put("dueAtEpochMillis", dueAtEpochMillis);
        rec.put("deliveredAtEpochMillis", deliveredAtEpochMillis);
        rec.put("changedAtEpochMillis", changedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link RevocationPropagationChangedV1} from an Avro {@link GenericRecord}. */
    public static RevocationPropagationChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new RevocationPropagationChangedV1(
            record.get("taskId").toString(),
            record.get("tenantId").toString(),
            record.get("grantId").toString(),
            ((Number) record.get("grantVersion")).longValue(),
            record.get("driverRef").toString(),
            record.get("hubId").toString(),
            record.get("purposeCode").toString(),
            record.get("reasonCode").toString(),
            PropagationStatus.valueOf(record.get("status").toString()),
            ((Number) record.get("attemptCount")).intValue(),
            ((Number) record.get("dueAtEpochMillis")).longValue(),
            (record.get("deliveredAtEpochMillis") instanceof Number n ? n.longValue() : null),
            ((Number) record.get("changedAtEpochMillis")).longValue()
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

    /** Decodes {@link RevocationPropagationChangedV1} from Avro binary payload bytes. */
    public static RevocationPropagationChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
