package com.hrms.common.tenant.testapp;

import com.hrms.common.tenant.TenantContext;
import com.hrms.common.web.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NoteController {

    private final NoteRepository notes;

    NoteController(NoteRepository notes) {
        this.notes = notes;
    }

    @GetMapping("/api/v1/notes/count")
    ApiResponse<Long> count() {
        return ApiResponse.of(notes.count());
    }

    @GetMapping("/api/v1/whoami")
    ApiResponse<String> whoami() {
        return ApiResponse.of(TenantContext.require().toString());
    }

    @GetMapping("/api/public/ping")
    ApiResponse<String> ping() {
        return ApiResponse.of(TenantContext.current().map(Object::toString).orElse("no-tenant"));
    }
}
