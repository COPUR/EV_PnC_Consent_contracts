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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.NoticePublishedV1}.
 */
public record NoticePublishedV1(
    String noticeId,
    String tenantId,
    String purposeCode,
    String noticeVersion,
    String language,
    String contentHash,
    NoticeStatus status,
    long publishedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"NoticePublishedV1\",\"namespace\":\"com.e"
        + "vpnc.consent.events.v1\",\"doc\":\"Compacted state event for versioned privacy notices published via consen"
        + "t registry.\",\"fields\":[{\"name\":\"noticeId\",\"type\":\"string\"},{\"name\":\"tenantId\",\"type\":\"str"
        + "ing\"},{\"name\":\"purposeCode\",\"type\":\"string\"},{\"name\":\"noticeVersion\",\"type\":\"string\"},{\"n"
        + "ame\":\"language\",\"type\":\"string\"},{\"name\":\"contentHash\",\"type\":\"string\"},{\"name\":\"status\""
        + ",\"type\":{\"type\":\"enum\",\"name\":\"NoticeStatus\",\"symbols\":[\"ACTIVE\",\"SUPERSEDED\",\"WITHDRAWN\""
        + "]}},{\"name\":\"publishedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public NoticePublishedV1 {
        Objects.requireNonNull(noticeId, "noticeId must not be null");
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(purposeCode, "purposeCode must not be null");
        Objects.requireNonNull(noticeVersion, "noticeVersion must not be null");
        Objects.requireNonNull(language, "language must not be null");
        Objects.requireNonNull(contentHash, "contentHash must not be null");
        Objects.requireNonNull(status, "status must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("noticeId", noticeId);
        rec.put("tenantId", tenantId);
        rec.put("purposeCode", purposeCode);
        rec.put("noticeVersion", noticeVersion);
        rec.put("language", language);
        rec.put("contentHash", contentHash);
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("publishedAtEpochMillis", publishedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link NoticePublishedV1} from an Avro {@link GenericRecord}. */
    public static NoticePublishedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new NoticePublishedV1(
            record.get("noticeId").toString(),
            record.get("tenantId").toString(),
            record.get("purposeCode").toString(),
            record.get("noticeVersion").toString(),
            record.get("language").toString(),
            record.get("contentHash").toString(),
            NoticeStatus.valueOf(record.get("status").toString()),
            ((Number) record.get("publishedAtEpochMillis")).longValue()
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

    /** Decodes {@link NoticePublishedV1} from Avro binary payload bytes. */
    public static NoticePublishedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
