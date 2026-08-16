package ebi.api_gateway.gateway.controller;

import ebi.api_gateway.gateway.service.ProxyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Reverse-proxy controller. Forwards authenticated requests to downstream services.
 * Path: /api/v1/proxy/{routeId}/**
 */
@RestController
@RequestMapping("/api/v1/proxy")
@RequiredArgsConstructor
@Tag(name = "Reverse Proxy", description = "Transparent forwarding of requests to registered downstream services")
public class ProxyController {

    private final ProxyService proxyService;

    @RequestMapping(value = "/{routeId}/**", method = {
            RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT,
            RequestMethod.PATCH, RequestMethod.DELETE
    })
    @Operation(summary = "Proxy request to a downstream service",
               description = "Forwards the request to the microservice registered under the given routeId")
    public ResponseEntity<byte[]> proxy(
            @Parameter(description = "The route ID as registered in gateway routes")
            @PathVariable String routeId,
            HttpServletRequest request) {
        return proxyService.proxy(request, routeId);
    }
}
