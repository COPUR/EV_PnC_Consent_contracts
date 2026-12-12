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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.ConsentDecisionLoggedV1}.
 */
public record ConsentDecisionLoggedV1(
    String decisionId,
    String driverRef,
    String hubId,
    String purposeKey,
    DecisionVerdict verdict,
    String reasonCode,
    long latencyMicros,
    long evaluatedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"ConsentDecisionLoggedV1\",\"namespace\":"
        + "\"com.evpnc.consent.events.v1\",\"doc\":\"Asynchronous PDP decision audit stream (BACKWARD_TRANSITIVE).\","
        + "\"fields\":[{\"name\":\"decisionId\",\"type\":\"string\"},{\"name\":\"driverRef\",\"type\":\"string\"},{\"n"
        + "ame\":\"hubId\",\"type\":\"string\"},{\"name\":\"purposeKey\",\"type\":\"string\"},{\"name\":\"verdict\",\""
        + "type\":{\"type\":\"enum\",\"name\":\"DecisionVerdict\",\"symbols\":[\"ALLOW\",\"DENY\"]}},{\"name\":\"reaso"
        + "nCode\",\"type\":\"string\",\"default\":\"UNSPECIFIED\"},{\"name\":\"latencyMicros\",\"type\":\"long\",\"de"
        + "fault\":0},{\"name\":\"evaluatedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public ConsentDecisionLoggedV1 {
        Objects.requireNonNull(decisionId, "decisionId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(hubId, "hubId must not be null");
        Objects.requireNonNull(purposeKey, "purposeKey must not be null");
        Objects.requireNonNull(verdict, "verdict must not be null");
        Objects.requireNonNull(reasonCode, "reasonCode must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("decisionId", decisionId);
        rec.put("driverRef", driverRef);
        rec.put("hubId", hubId);
        rec.put("purposeKey", purposeKey);
        rec.put("verdict", new GenericData.EnumSymbol(SCHEMA.getField("verdict").schema(), verdict.name()));
        rec.put("reasonCode", reasonCode);
        rec.put("latencyMicros", latencyMicros);
        rec.put("evaluatedAtEpochMillis", evaluatedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link ConsentDecisionLoggedV1} from an Avro {@link GenericRecord}. */
    public static ConsentDecisionLoggedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new ConsentDecisionLoggedV1(
            record.get("decisionId").toString(),
            record.get("driverRef").toString(),
            record.get("hubId").toString(),
            record.get("purposeKey").toString(),
            DecisionVerdict.valueOf(record.get("verdict").toString()),
            record.get("reasonCode").toString(),
            ((Number) record.get("latencyMicros")).longValue(),
            ((Number) record.get("evaluatedAtEpochMillis")).longValue()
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

    /** Decodes {@link ConsentDecisionLoggedV1} from Avro binary payload bytes. */
    public static ConsentDecisionLoggedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
