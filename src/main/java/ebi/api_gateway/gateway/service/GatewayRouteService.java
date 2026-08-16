package ebi.api_gateway.gateway.service;

import ebi.api_gateway.exception.ConflictException;
import ebi.api_gateway.exception.ResourceNotFoundException;
import ebi.api_gateway.gateway.dto.request.CreateRouteRequest;
import ebi.api_gateway.gateway.dto.response.RouteResponse;
import ebi.api_gateway.gateway.entity.GatewayRoute;
import ebi.api_gateway.gateway.mapper.RouteMapper;
import ebi.api_gateway.gateway.repository.GatewayRouteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Manages dynamic gateway route CRUD operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GatewayRouteService {

    private final GatewayRouteRepository routeRepository;
    private final RouteMapper routeMapper;

    @Transactional(readOnly = true)
    public List<RouteResponse> getAllRoutes() {
        return routeRepository.findAll().stream()
                .map(routeMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<RouteResponse> getActiveRoutes() {
        return routeRepository.findAllByEnabledTrue().stream()
                .map(routeMapper::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public RouteResponse getRouteById(Long id) {
        return routeMapper.toResponse(findRouteById(id));
    }

    @Transactional
    public RouteResponse createRoute(CreateRouteRequest request) {
        if (routeRepository.existsByRouteId(request.getRouteId())) {
            throw new ConflictException("Route with ID '" + request.getRouteId() + "' already exists");
        }

        GatewayRoute route = GatewayRoute.builder()
                .routeId(request.getRouteId())
                .serviceName(request.getServiceName())
                .uri(request.getUri())
                .pathPattern(request.getPathPattern())
                .stripPrefix(request.getStripPrefix())
                .description(request.getDescription())
                .enabled(true)
                .build();

        GatewayRoute saved = routeRepository.save(route);
        log.info("Gateway route created: {}", saved.getRouteId());
        return routeMapper.toResponse(saved);
    }

    @Transactional
    public RouteResponse toggleRoute(Long id, boolean enabled) {
        GatewayRoute route = findRouteById(id);
        route.setEnabled(enabled);
        GatewayRoute saved = routeRepository.save(route);
        log.info("Gateway route '{}' {}", saved.getRouteId(), enabled ? "enabled" : "disabled");
        return routeMapper.toResponse(saved);
    }

    @Transactional
    public void deleteRoute(Long id) {
        GatewayRoute route = findRouteById(id);
        routeRepository.delete(route);
        log.info("Gateway route deleted: {}", route.getRouteId());
    }

    private GatewayRoute findRouteById(Long id) {
        return routeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Gateway route", "id", id));
    }
}
