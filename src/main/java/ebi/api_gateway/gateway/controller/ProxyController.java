package ebi.api_gateway.gateway.controller;

import ebi.api_gateway.gateway.service.ProxyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Reverse-proxy controller. Forwards authenticated requests to downstream services.
 */
@RestController
@RequestMapping("/api/v1/proxy")
@RequiredArgsConstructor
@Tag(name = "Reverse Proxy", description = "Transparent forwarding of requests to registered downstream services")
public class ProxyController {

    private final ProxyService proxyService;

    @RequestMapping(value = "/{service}/**", method = {
            RequestMethod.GET, RequestMethod.HEAD, RequestMethod.POST, RequestMethod.PUT,
            RequestMethod.PATCH, RequestMethod.DELETE
    })
    @Operation(summary = "Proxy request to a downstream service",
               description = "Forwards the request to the route whose path pattern matches, " +
                             "or else to the route whose ID equals the first path segment")
    public void proxy(
            @Parameter(description = "First path segment, e.g. 'users' for /api/v1/proxy/users/**")
            @PathVariable String service,
            HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        proxyService.proxy(request, response, service);
    }
}
