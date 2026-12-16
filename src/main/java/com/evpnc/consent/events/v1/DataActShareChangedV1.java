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
 * Generated Java 26 Avro DTO for {@code com.evpnc.consent.events.v1.DataActShareChangedV1}.
 */
public record DataActShareChangedV1(
    String shareId,
    String driverRef,
    String vehicleRef,
    String recipientId,
    String grantId,
    DataActShareStatus status,
    String eventType,
    List<String> dataCategories,
    String mandateId,
    long updatedAtEpochMillis
) {

    public static final String SCHEMA_JSON = "{\"type\":\"record\",\"name\":\"DataActShareChangedV1\",\"namespace\":\"c"
        + "om.evpnc.consent.events.v1\",\"doc\":\"EU Data Act (EU 2023/2854) vehicle and charging third-party data-sha"
        + "re state event (EV-J4 / EV-13).\",\"fields\":[{\"name\":\"shareId\",\"type\":\"string\"},{\"name\":\"driver"
        + "Ref\",\"type\":\"string\"},{\"name\":\"vehicleRef\",\"type\":\"string\"},{\"name\":\"recipientId\",\"type\""
        + ":\"string\"},{\"name\":\"grantId\",\"type\":\"string\"},{\"name\":\"status\",\"type\":{\"type\":\"enum\",\""
        + "name\":\"DataActShareStatus\",\"symbols\":[\"PENDING_CONFIRMATION\",\"ACTIVE\",\"REVOKED\",\"EXPIRED\"]}},{"
        + "\"name\":\"eventType\",\"type\":\"string\",\"default\":\"DataActShareCreated\"},{\"name\":\"dataCategories"
        + "\",\"type\":{\"type\":\"array\",\"items\":\"string\"},\"default\":[]},{\"name\":\"mandateId\",\"type\":[\"n"
        + "ull\",\"string\"],\"default\":null},{\"name\":\"updatedAtEpochMillis\",\"type\":\"long\",\"default\":0}]}";

    public static final Schema SCHEMA = new Schema.Parser().parse(SCHEMA_JSON);

    /** Validates required Avro fields and freezes collection fields. */
    public DataActShareChangedV1 {
        Objects.requireNonNull(shareId, "shareId must not be null");
        Objects.requireNonNull(driverRef, "driverRef must not be null");
        Objects.requireNonNull(vehicleRef, "vehicleRef must not be null");
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        Objects.requireNonNull(grantId, "grantId must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        dataCategories = dataCategories == null ? List.of() : List.copyOf(dataCategories);
    }

    /** Serializes this DTO into an Avro {@link GenericRecord}. */
    public GenericRecord toAvroRecord() {
        GenericRecord rec = new GenericData.Record(SCHEMA);
        rec.put("shareId", shareId);
        rec.put("driverRef", driverRef);
        rec.put("vehicleRef", vehicleRef);
        rec.put("recipientId", recipientId);
        rec.put("grantId", grantId);
        rec.put("status", new GenericData.EnumSymbol(SCHEMA.getField("status").schema(), status.name()));
        rec.put("eventType", eventType);
        rec.put("dataCategories", dataCategories);
        rec.put("mandateId", mandateId);
        rec.put("updatedAtEpochMillis", updatedAtEpochMillis);
        return rec;
    }

    /** Reconstructs {@link DataActShareChangedV1} from an Avro {@link GenericRecord}. */
    public static DataActShareChangedV1 fromAvroRecord(GenericRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        List<String> dataCategoriesList = new ArrayList<>();
        Object dataCategoriesRaw = record.get("dataCategories");
        if (dataCategoriesRaw instanceof Iterable<?> items) {
            for (Object item : items) {
                dataCategoriesList.add(item.toString());
            }
        }
        return new DataActShareChangedV1(
            record.get("shareId").toString(),
            record.get("driverRef").toString(),
            record.get("vehicleRef").toString(),
            record.get("recipientId").toString(),
            record.get("grantId").toString(),
            DataActShareStatus.valueOf(record.get("status").toString()),
            record.get("eventType").toString(),
            dataCategoriesList,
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

    /** Decodes {@link DataActShareChangedV1} from Avro binary payload bytes. */
    public static DataActShareChangedV1 fromAvroBytes(byte[] bytes) throws IOException {
        Objects.requireNonNull(bytes, "bytes must not be null");
        BinaryDecoder decoder = DecoderFactory.get()
            .binaryDecoder(new ByteArrayInputStream(bytes), null);
        GenericRecord rec = new GenericDatumReader<GenericRecord>(SCHEMA).read(null, decoder);
        return fromAvroRecord(rec);
    }
}
