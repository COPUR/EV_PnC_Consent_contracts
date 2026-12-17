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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.SafeguardChangedV1}.
 */
public record SafeguardChangedV1(
    String safeguardId,
    String tenantId,
    long version,
    String hubId,
    String destinationCountry,
    SafeguardMechanism mechanism,
    SafeguardStatus status,
    SafeguardChangeType changeType,
    String boardNotificationRef,
    String boardNotificationDate,
    long effectiveFromEpochMillis,
    Long expiresAtEpochMillis,
    long changedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"SafeguardChangedV1\",\"namespace\":\"com."
        + "evpnc.consent.events.v1\",\"doc\":\"Compacted state event for KVKK Art. 9 cross-border transfer safeguards."
        + "\",\"fields\":[{\"name\":\"safeguardId\",\"type\":\"string\"},{\"name\":\"tenantId\",\"type\":\"string\"},{"
        + "\"name\":\"version\",\"type\":\"long\",\"default\":1},{\"name\":\"hubId\",\"type\":\"string\"},{\"name\":\""
        + "destinationCountry\",\"type\":\"string\"},{\"name\":\"mechanism\",\"type\":{\"type\":\"enum\",\"name\":\"Sa"
        + "feguardMechanism\",\"symbols\":[\"KVKK_ADEQUACY_DECISION\",\"KVKK_STANDARD_CONTRACT\",\"KVKK_BINDING_CORPOR"
        + "ATE_RULES\",\"KVKK_BOARD_AUTHORIZATION\"]}},{\"name\":\"status\",\"type\":{\"type\":\"enum\",\"name\":\"Saf"
        + "eguardStatus\",\"symbols\":[\"ACTIVE\",\"PENDING_NOTIFICATION\",\"SUSPENDED\",\"EXPIRED\",\"REVOKED\"]}},{"
        + "\"name\":\"changeType\",\"type\":{\"type\":\"enum\",\"name\":\"SafeguardChangeType\",\"symbols\":[\"CREATED"
        + "\",\"ACTIVATED\",\"SUSPENDED\",\"EXPIRED\",\"REVOKED\",\"NOTIFICATION_UPDATED\"]}},{\"name\":\"boardNotific"
        + "ationRef\",\"type\":[\"null\",\"string\"],\"default\":null},{\"name\":\"boardNotificationDate\",\"type\":["
        + "\"null\",\"string\"],\"default\":null},{\"name\":\"effectiveFromEpochMillis\",\"type\":\"long\",\"default\""
        + ":0},{\"name\":\"expiresAtEpochMillis\",\"type\":[\"null\",\"long\"],\"default\":null},{\"name\":\"changedAt"
        + "EpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public SafeguardChangedV1 {
        Objects.requireNonNull(safeguardId, "safeguardId must not be null");
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(hubId, "hubId must not be null");
        Objects.requireNonNull(destinationCountry, "destinationCountry must not be null");
        Objects.requireNonNull(mechanism, "mechanism must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(changeType, "changeType must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("safeguardId", safeguardId);
        rec.put("tenantId", tenantId);
        rec.put("version", version);
        rec.put("hubId", hubId);
        rec.put("destinationCountry", destinationCountry);
        rec.put("mechanism", new GenericData.EnumSymbol(SCHEMA.getField("mechanism").schema(), mechanism.name()));
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("changeType", new GenericData.EnumSymbol(SCHEMA.getField("changeType").schema(), changeType.name()));
        rec.put("boardNotificationRef", boardNotificationRef);
        rec.put("boardNotificationDate", boardNotificationDate);
        rec.put("effectiveFromEpochMillis", effectiveFromEpochMillis);
        rec.put("expiresAtEpochMillis", expiresAtEpochMillis);
        rec.put("changedAtEpochMillis", changedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link SafeguardChangedV1} from an Avro {@link GenericRecord}. */
    public static SafeguardChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new SafeguardChangedV1(
            record.get("safeguardId").toString(),
            record.get("tenantId").toString(),
            ((Number) record.get("version")).longValue(),
            record.get("hubId").toString(),
            record.get("destinationCountry").toString(),
            SafeguardMechanism.valueOf(record.get("mechanism").toString()),
            SafeguardStatus.valueOf(record.get("status").toString()),
            SafeguardChangeType.valueOf(record.get("changeType").toString()),
            record.get("boardNotificationRef") == null ? null : record.get("boardNotificationRef").toString(),
            record.get("boardNotificationDate") == null ? null : record.get("boardNotificationDate").toString(),
            ((Number) record.get("effectiveFromEpochMillis")).longValue(),
            (record.get("expiresAtEpochMillis") instanceof Number n ? n.longValue() : null),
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

    /** Decodes {@link SafeguardChangedV1} from Avro binary payload bytes. */
    public static SafeguardChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
