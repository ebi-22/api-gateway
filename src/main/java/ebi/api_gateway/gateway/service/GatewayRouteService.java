package ebi.api_gateway.gateway.service;

import ebi.api_gateway.exception.BusinessException;
import ebi.api_gateway.exception.ConflictException;
import ebi.api_gateway.exception.ResourceNotFoundException;
import ebi.api_gateway.gateway.dto.request.CreateRouteRequest;
import ebi.api_gateway.gateway.dto.request.UpdateRouteRequest;
import ebi.api_gateway.gateway.dto.response.RouteResponse;
import ebi.api_gateway.gateway.entity.GatewayRoute;
import ebi.api_gateway.gateway.mapper.RouteMapper;
import ebi.api_gateway.gateway.repository.GatewayRouteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.pattern.PathPatternParser;
import org.springframework.web.util.pattern.PatternParseException;

import java.net.URI;
import java.net.URISyntaxException;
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
    private final ApplicationEventPublisher events;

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

        GatewayRoute route = GatewayRoute.builder().routeId(request.getRouteId()).enabled(true).build();
        apply(request, route);
        GatewayRoute saved = routeRepository.save(route);
        log.info("Gateway route created: {}", saved.getRouteId());
        events.publishEvent(new RoutesChangedEvent());
        return routeMapper.toResponse(saved);
    }

    @Transactional
    public RouteResponse updateRoute(Long id, UpdateRouteRequest request) {
        GatewayRoute route = findRouteById(id);
        apply(request, route);
        GatewayRoute saved = routeRepository.save(route);
        log.info("Gateway route updated: {}", saved.getRouteId());
        events.publishEvent(new RoutesChangedEvent());
        return routeMapper.toResponse(saved);
    }

    @Transactional
    public RouteResponse toggleRoute(Long id, boolean enabled) {
        GatewayRoute route = findRouteById(id);
        route.setEnabled(enabled);
        GatewayRoute saved = routeRepository.save(route);
        log.info("Gateway route '{}' {}", saved.getRouteId(), enabled ? "enabled" : "disabled");
        events.publishEvent(new RoutesChangedEvent());
        return routeMapper.toResponse(saved);
    }

    @Transactional
    public void deleteRoute(Long id) {
        GatewayRoute route = findRouteById(id);
        routeRepository.delete(route);
        log.info("Gateway route deleted: {}", route.getRouteId());
        events.publishEvent(new RoutesChangedEvent());
    }

    private void apply(UpdateRouteRequest request, GatewayRoute route) {
        String pathPattern = validPathPattern(request.getPathPattern().trim());
        routeRepository.findByPathPattern(pathPattern)
                .filter(existing -> !existing.getId().equals(route.getId()))
                .ifPresent(existing -> {
                    throw new ConflictException("Path pattern is already used by route '" + existing.getRouteId() + "'");
                });
        route.setServiceName(request.getServiceName().trim());
        route.setUri(validBaseUri(request.getUri().trim()));
        route.setPathPattern(pathPattern);
        route.setStripPrefix(request.getStripPrefix());
        route.setDescription(request.getDescription());
    }

    private static String validPathPattern(String pathPattern) {
        try {
            PathPatternParser.defaultInstance.parse(pathPattern);
            return pathPattern;
        } catch (PatternParseException e) {
            throw new BusinessException("Path pattern is invalid: " + e.getMessage());
        }
    }

    /** The request path and query are appended to this URI, so it may not contain its own query. */
    private static String validBaseUri(String value) {
        String uri = value.replaceAll("/+$", "");
        try {
            URI parsed = new URI(uri);
            boolean http = "http".equalsIgnoreCase(parsed.getScheme()) || "https".equalsIgnoreCase(parsed.getScheme());
            if (http && parsed.getHost() != null && parsed.getUserInfo() == null
                    && parsed.getQuery() == null && parsed.getFragment() == null) {
                return uri;
            }
        } catch (URISyntaxException e) {
            log.debug("Rejected route URI", e);
        }
        throw new BusinessException("URI must be an absolute http(s) URL without credentials, query or fragment");
    }

    private GatewayRoute findRouteById(Long id) {
        return routeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Gateway route", "id", id));
    }
}
