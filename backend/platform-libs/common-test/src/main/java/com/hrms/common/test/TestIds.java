package com.hrms.common.test;

import com.hrms.common.web.id.UuidV7;
import java.util.UUID;

/** Fresh ids for tests, so tests never depend on each other's data. */
public final class TestIds {

    private TestIds() {}

    public static UUID tenant() {
        return UuidV7.generate();
    }

    public static UUID user() {
        return UuidV7.generate();
    }

    public static UUID id() {
        return UuidV7.generate();
    }
}
