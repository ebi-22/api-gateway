package ebi.api_gateway.gateway.controller;

import ebi.api_gateway.common.response.ApiResponse;
import ebi.api_gateway.gateway.dto.request.CreateRouteRequest;
import ebi.api_gateway.gateway.dto.request.UpdateRouteRequest;
import ebi.api_gateway.gateway.dto.response.RouteResponse;
import ebi.api_gateway.gateway.service.GatewayRouteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Admin-only REST controller for managing dynamic gateway routes.
 */
@RestController
@RequestMapping("/api/v1/routes")
@RequiredArgsConstructor
@Tag(name = "Gateway Routes", description = "Manage dynamic reverse-proxy routing configuration")
public class GatewayRouteController {

    private final GatewayRouteService routeService;

    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "List all gateway routes")
    public ResponseEntity<ApiResponse<List<RouteResponse>>> getAllRoutes() {
        return ResponseEntity.ok(ApiResponse.success(routeService.getAllRoutes()));
    }

    @GetMapping("/active")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "List active (enabled) gateway routes")
    public ResponseEntity<ApiResponse<List<RouteResponse>>> getActiveRoutes() {
        return ResponseEntity.ok(ApiResponse.success(routeService.getActiveRoutes()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Get a single route by ID")
    public ResponseEntity<ApiResponse<RouteResponse>> getRouteById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(routeService.getRouteById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Create a new gateway route")
    public ResponseEntity<ApiResponse<RouteResponse>> createRoute(
            @Valid @RequestBody CreateRouteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(routeService.createRoute(request), "Route created successfully"));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Update a gateway route", description = "Replaces everything except the route ID")
    public ResponseEntity<ApiResponse<RouteResponse>> updateRoute(
            @PathVariable Long id,
            @Valid @RequestBody UpdateRouteRequest request) {
        return ResponseEntity.ok(ApiResponse.success(routeService.updateRoute(id, request),
                "Route updated successfully"));
    }

    @PatchMapping("/{id}/toggle")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Enable or disable a gateway route")
    public ResponseEntity<ApiResponse<RouteResponse>> toggleRoute(
            @PathVariable Long id,
            @RequestParam boolean enabled) {
        return ResponseEntity.ok(ApiResponse.success(routeService.toggleRoute(id, enabled),
                "Route " + (enabled ? "enabled" : "disabled") + " successfully"));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Delete a gateway route")
    public ResponseEntity<ApiResponse<Void>> deleteRoute(@PathVariable Long id) {
        routeService.deleteRoute(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Route deleted successfully"));
    }
}
