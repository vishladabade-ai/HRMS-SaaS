package com.hrms.common.events.outbox;

import java.nio.ByteBuffer;
import java.util.UUID;

/** UUID ↔ BINARY(16) for JDBC. */
final class Uuids {

    private Uuids() {}

    static byte[] toBytes(UUID id) {
        if (id == null) {
            return null;
        }
        return ByteBuffer.allocate(16)
                .putLong(id.getMostSignificantBits())
                .putLong(id.getLeastSignificantBits())
                .array();
    }

    static UUID fromBytes(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
