package com.hrms.hello.api;

import java.time.Instant;

public record HelloResponse(
        String service, String version, String status, String database, String greeting, Instant serverTime) {}
