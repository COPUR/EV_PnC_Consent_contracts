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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.ConsentGrantEventLoggedV1}.
 */
public record ConsentGrantEventLoggedV1(
    String eventId,
    String grantId,
    String driverRef,
    String transition,
    String receiptSha256,
    long occurredAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"ConsentGrantEventLoggedV1\",\"namespace\""
        + ":\"com.evpnc.consent.events.v1\",\"doc\":\"Append-only 30d transition audit stream feeding WORM archive (BA"
        + "CKWARD_TRANSITIVE).\",\"fields\":[{\"name\":\"eventId\",\"type\":\"string\"},{\"name\":\"grantId\",\"type\""
        + ":\"string\"},{\"name\":\"driverRef\",\"type\":\"string\"},{\"name\":\"transition\",\"type\":\"string\"},{\""
        + "name\":\"receiptSha256\",\"type\":[\"null\",\"string\"],\"default\":null},{\"name\":\"occurredAtEpochMillis"
        + "\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public ConsentGrantEventLoggedV1 {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(grantId, "grantId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(transition, "transition must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("eventId", eventId);
        rec.put("grantId", grantId);
        rec.put("driverRef", driverRef);
        rec.put("transition", transition);
        rec.put("receiptSha256", receiptSha256);
        rec.put("occurredAtEpochMillis", occurredAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link ConsentGrantEventLoggedV1} from an Avro {@link GenericRecord}. */
    public static ConsentGrantEventLoggedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new ConsentGrantEventLoggedV1(
            record.get("eventId").toString(),
            record.get("grantId").toString(),
            record.get("driverRef").toString(),
            record.get("transition").toString(),
            record.get("receiptSha256") == null ? null : record.get("receiptSha256").toString(),
            ((Number) record.get("occurredAtEpochMillis")).longValue()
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

    /** Decodes {@link ConsentGrantEventLoggedV1} from Avro binary payload bytes. */
    public static ConsentGrantEventLoggedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
