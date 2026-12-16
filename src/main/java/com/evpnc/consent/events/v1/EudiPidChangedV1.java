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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.EudiPidChangedV1}.
 */
public record EudiPidChangedV1(
    String bindingId,
    String driverRef,
    String emaid,
    String pidIssuerId,
    String pidCredentialHash,
    String holderJwkThumbprint,
    String assuranceLevel,
    EudiLegalBasis legalBasis,
    EudiPidStatus status,
    String eventType,
    String rejectionReasonCode,
    String mandateId,
    long updatedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"EudiPidChangedV1\",\"namespace\":\"com.ev"
        + "pnc.consent.events.v1\",\"doc\":\"EUDI Wallet PID contract-onboarding identity verification event (EV-J1 / "
        + "EV-14 / eIDAS 2.0).\",\"fields\":[{\"name\":\"bindingId\",\"type\":\"string\"},{\"name\":\"driverRef\",\"ty"
        + "pe\":\"string\"},{\"name\":\"emaid\",\"type\":\"string\"},{\"name\":\"pidIssuerId\",\"type\":\"string\"},{"
        + "\"name\":\"pidCredentialHash\",\"type\":\"string\"},{\"name\":\"holderJwkThumbprint\",\"type\":\"string\"},"
        + "{\"name\":\"assuranceLevel\",\"type\":\"string\",\"default\":\"HIGH\"},{\"name\":\"legalBasis\",\"type\":{"
        + "\"type\":\"enum\",\"name\":\"EudiLegalBasis\",\"symbols\":[\"EIDAS_2_ARF_PID_ONBOARDING\"]}},{\"name\":\"st"
        + "atus\",\"type\":{\"type\":\"enum\",\"name\":\"EudiPidStatus\",\"symbols\":[\"BOUND\",\"REJECTED\",\"REVOKED"
        + "\"]}},{\"name\":\"eventType\",\"type\":\"string\",\"default\":\"EudiPidBound\"},{\"name\":\"rejectionReason"
        + "Code\",\"type\":[\"null\",\"string\"],\"default\":null},{\"name\":\"mandateId\",\"type\":[\"null\",\"string"
        + "\"],\"default\":null},{\"name\":\"updatedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public EudiPidChangedV1 {
        Objects.requireNonNull(bindingId, "bindingId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(emaid, "emaid must not be null");
        Objects.requireNonNull(pidIssuerId, "pidIssuerId must not be null");
        Objects.requireNonNull(pidCredentialHash, "pidCredentialHash must not be null");
        Objects.requireNonNull(holderJwkThumbprint, "holderJwkThumbprint must not be null");
        Objects.requireNonNull(assuranceLevel, "assuranceLevel must not be null");
        Objects.requireNonNull(legalBasis, "legalBasis must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("bindingId", bindingId);
        rec.put("driverRef", driverRef);
        rec.put("emaid", emaid);
        rec.put("pidIssuerId", pidIssuerId);
        rec.put("pidCredentialHash", pidCredentialHash);
        rec.put("holderJwkThumbprint", holderJwkThumbprint);
        rec.put("assuranceLevel", assuranceLevel);
        rec.put("legalBasis", new GenericData.EnumSymbol(SCHEMA.getField("legalBasis").schema(), legalBasis.name()));
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("eventType", eventType);
        rec.put("rejectionReasonCode", rejectionReasonCode);
        rec.put("mandateId", mandateId);
        rec.put("updatedAtEpochMillis", updatedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link EudiPidChangedV1} from an Avro {@link GenericRecord}. */
    public static EudiPidChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        return new EudiPidChangedV1(
            record.get("bindingId").toString(),
            record.get("driverRef").toString(),
            record.get("emaid").toString(),
            record.get("pidIssuerId").toString(),
            record.get("pidCredentialHash").toString(),
            record.get("holderJwkThumbprint").toString(),
            record.get("assuranceLevel").toString(),
            EudiLegalBasis.valueOf(record.get("legalBasis").toString()),
            EudiPidStatus.valueOf(record.get("status").toString()),
            record.get("eventType").toString(),
            record.get("rejectionReasonCode") == null ? null : record.get("rejectionReasonCode").toString(),
            record.get("mandateId") == null ? null : record.get("mandateId").toString(),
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

    /** Decodes {@link EudiPidChangedV1} from Avro binary payload bytes. */
    public static EudiPidChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
