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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.RightsRequestChangedV1}.
 */
public record RightsRequestChangedV1(
    String requestId,
    String tenantId,
    long version,
    String driverRef,
    RightsRequestType rightType,
    RightsRequestStatus status,
    List<String> revokedGrantIds,
    long targetDueAtEpochMillis,
    long legalDueAtEpochMillis,
    long changedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"RightsRequestChangedV1\",\"namespace\":\""
        + "com.evpnc.consent.events.v1\",\"doc\":\"Compacted state event for KVKK Art. 11 / GDPR data-subject rights r"
        + "equests.\",\"fields\":[{\"name\":\"requestId\",\"type\":\"string\"},{\"name\":\"tenantId\",\"type\":\"strin"
        + "g\"},{\"name\":\"version\",\"type\":\"long\",\"default\":1},{\"name\":\"driverRef\",\"type\":\"string\"},{"
        + "\"name\":\"rightType\",\"type\":{\"type\":\"enum\",\"name\":\"RightsRequestType\",\"symbols\":[\"ACCESS\","
        + "\"EXPORT\",\"RECTIFICATION\",\"ERASURE\",\"WITHDRAWAL\",\"OBJECTION\",\"RESTRICTION\"]}},{\"name\":\"status"
        + "\",\"type\":{\"type\":\"enum\",\"name\":\"RightsRequestStatus\",\"symbols\":[\"OPEN\",\"IN_PROGRESS\",\"RES"
        + "OLVED\",\"SUBMITTED\",\"IN_REVIEW\",\"FULFILLED\",\"PARTIALLY_FULFILLED\",\"REJECTED\"]}},{\"name\":\"revok"
        + "edGrantIds\",\"type\":{\"type\":\"array\",\"items\":\"string\"},\"default\":[]},{\"name\":\"targetDueAtEpoc"
        + "hMillis\",\"type\":\"long\",\"default\":0},{\"name\":\"legalDueAtEpochMillis\",\"type\":\"long\",\"default"
        + "\":0},{\"name\":\"changedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public RightsRequestChangedV1 {
        Objects.requireNonNull(requestId, "requestId must not be null");
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(rightType, "rightType must not be null");
        Objects.requireNonNull(status, "status must not be null");
        revokedGrantIds = revokedGrantIds == null ? List.of() : List.copyOf(revokedGrantIds);
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("requestId", requestId);
        rec.put("tenantId", tenantId);
        rec.put("version", version);
        rec.put("driverRef", driverRef);
        rec.put("rightType", new GenericData.EnumSymbol(SCHEMA.getField("rightType").schema(), rightType.name()));
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("revokedGrantIds", revokedGrantIds);
        rec.put("targetDueAtEpochMillis", targetDueAtEpochMillis);
        rec.put("legalDueAtEpochMillis", legalDueAtEpochMillis);
        rec.put("changedAtEpochMillis", changedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link RightsRequestChangedV1} from an Avro {@link GenericRecord}. */
    public static RightsRequestChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        List<String> revokedGrantIdsList = new ArrayList<>();
        Object revokedGrantIdsRaw = record.get("revokedGrantIds");
        if (revokedGrantIdsRaw instanceof Iterable<?> items) {
            for (Object item : items) {
                revokedGrantIdsList.add(item.toString());
            }
        }
        return new RightsRequestChangedV1(
            record.get("requestId").toString(),
            record.get("tenantId").toString(),
            ((Number) record.get("version")).longValue(),
            record.get("driverRef").toString(),
            RightsRequestType.valueOf(record.get("rightType").toString()),
            RightsRequestStatus.valueOf(record.get("status").toString()),
            revokedGrantIdsList,
            ((Number) record.get("targetDueAtEpochMillis")).longValue(),
            ((Number) record.get("legalDueAtEpochMillis")).longValue(),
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

    /** Decodes {@link RightsRequestChangedV1} from Avro binary payload bytes. */
    public static RightsRequestChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
