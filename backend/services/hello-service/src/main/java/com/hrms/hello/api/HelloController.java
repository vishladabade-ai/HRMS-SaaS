package com.hrms.hello.api;

import com.hrms.common.web.ApiResponse;
import com.hrms.hello.application.HelloService;
import com.hrms.hello.application.HelloService.ServiceInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/hello")
@Tag(name = "Hello", description = "Pipeline smoke test")
public class HelloController {

    private final HelloService helloService;

    public HelloController(HelloService helloService) {
        this.helloService = helloService;
    }

    @GetMapping
    @Operation(summary = "Return service identity and server time")
    public ApiResponse<HelloResponse> hello() {
        ServiceInfo info = helloService.hello();
        return ApiResponse.of(new HelloResponse(
                info.service(), info.version(), info.status(), info.database(), info.greeting(), info.serverTime()));
    }
}
