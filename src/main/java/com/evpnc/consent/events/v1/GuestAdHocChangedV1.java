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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.GuestAdHocChangedV1}.
 */
public record GuestAdHocChangedV1(
    String preauthId,
    String quoteId,
    String evseUid,
    String paymentId,
    GuestAdHocStatus status,
    long authorizedAmountMinor,
    long capturedAmountMinor,
    String currency,
    String legalBasis,
    boolean accountRequired,
    String eventType,
    long updatedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"GuestAdHocChangedV1\",\"namespace\":\"com"
        + ".evpnc.consent.events.v1\",\"doc\":\"AFIR guest ad-hoc non-account charging preauth and capture state event"
        + " (EV-J3 / EV-06 / EV-07).\",\"fields\":[{\"name\":\"preauthId\",\"type\":\"string\"},{\"name\":\"quoteId\","
        + "\"type\":\"string\"},{\"name\":\"evseUid\",\"type\":\"string\"},{\"name\":\"paymentId\",\"type\":\"string\""
        + "},{\"name\":\"status\",\"type\":{\"type\":\"enum\",\"name\":\"GuestAdHocStatus\",\"symbols\":[\"AUTHORIZED"
        + "\",\"CAPTURED\",\"RELEASED\",\"DECLINED\"]}},{\"name\":\"authorizedAmountMinor\",\"type\":\"long\",\"defaul"
        + "t\":0},{\"name\":\"capturedAmountMinor\",\"type\":\"long\",\"default\":0},{\"name\":\"currency\",\"type\":"
        + "\"string\",\"default\":\"TRY\"},{\"name\":\"legalBasis\",\"type\":\"string\",\"default\":\"AFIR_AD_HOC_STAT"
        + "UTORY\"},{\"name\":\"accountRequired\",\"type\":\"boolean\",\"default\":false},{\"name\":\"eventType\",\"ty"
        + "pe\":\"string\",\"default\":\"GuestPreauthAuthorized\"},{\"name\":\"updatedAtEpochMillis\",\"type\":\"long"
        + "\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public GuestAdHocChangedV1 {
        Objects.requireNonNull(preauthId, "preauthId must not be null");
        Objects.requireNonNull(quoteId, "quoteId must not be null");
        Objects.requireNonNull(evseUid, "evseUid must not be null");
        Objects.requireNonNull(paymentId, "paymentId must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(legalBasis, "legalBasis must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("preauthId", preauthId);
        rec.put("quoteId", quoteId);
        rec.put("evseUid", evseUid);
        rec.put("paymentId", paymentId);
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("authorizedAmountMinor", authorizedAmountMinor);
        rec.put("capturedAmountMinor", capturedAmountMinor);
        rec.put("currency", currency);
        rec.put("legalBasis", legalBasis);
        rec.put("accountRequired", accountRequired);
        rec.put("eventType", eventType);
        rec.put("updatedAtEpochMillis", updatedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link GuestAdHocChangedV1} from an Avro {@link GenericRecord}. */
    public static GuestAdHocChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new GuestAdHocChangedV1(
            record.get("preauthId").toString(),
            record.get("quoteId").toString(),
            record.get("evseUid").toString(),
            record.get("paymentId").toString(),
            GuestAdHocStatus.valueOf(record.get("status").toString()),
            ((Number) record.get("authorizedAmountMinor")).longValue(),
            ((Number) record.get("capturedAmountMinor")).longValue(),
            record.get("currency").toString(),
            record.get("legalBasis").toString(),
            ((Boolean) record.get("accountRequired")).booleanValue(),
            record.get("eventType").toString(),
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

    /** Decodes {@link GuestAdHocChangedV1} from Avro binary payload bytes. */
    public static GuestAdHocChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
