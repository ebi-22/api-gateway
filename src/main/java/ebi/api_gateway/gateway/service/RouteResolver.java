package ebi.api_gateway.gateway.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import ebi.api_gateway.config.ProxyProperties;
import ebi.api_gateway.gateway.entity.GatewayRoute;
import ebi.api_gateway.gateway.repository.GatewayRouteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import org.springframework.web.util.pattern.PatternParseException;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Finds the route for a request path. Routes are cached briefly: a change applies at once on
 * the instance that made it and within the cache lifetime on the others.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RouteResolver {

    private static final String ALL = "all";

    private final GatewayRouteRepository routeRepository;
    private final ProxyProperties properties;
    private final Cache<String, List<Route>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(10)).maximumSize(1).build();

    public record Route(String routeId, PathPattern pattern, String uri, int stripPrefix, boolean enabled) {
    }

    /**
     * Returns the most specific route whose path pattern matches. If none does, the first
     * segment after /proxy is tried as a route ID, which older clients rely on.
     */
    public Optional<Route> resolve(String path, String routeId) {
        PathContainer parsedPath = PathContainer.parsePath(path);
        List<Route> routes = cache.get(ALL, key -> loadRoutes());
        return routes.stream().filter(route -> route.pattern().matches(parsedPath)).findFirst()
                .or(() -> routes.stream().filter(route -> route.routeId().equals(routeId)).findFirst());
    }

    @TransactionalEventListener(RoutesChangedEvent.class)
    public void onRoutesChanged() {
        cache.invalidateAll();
    }

    private List<Route> loadRoutes() {
        return routeRepository.findAll().stream()
                .flatMap(this::toRoute)
                .sorted(Comparator.comparing(Route::pattern))
                .toList();
    }

    private Stream<Route> toRoute(GatewayRoute route) {
        try {
            PathPattern pattern = PathPatternParser.defaultInstance.parse(route.getPathPattern());
            String override = properties.routeUris().get(route.getRouteId());
            String uri = override == null || override.isBlank() ? route.getUri() : override;
            return Stream.of(new Route(route.getRouteId(), pattern, uri, route.getStripPrefix(), route.isEnabled()));
        } catch (PatternParseException e) {
            // One bad row must not take down every other route
            log.error("Ignoring route '{}' with invalid path pattern", route.getRouteId(), e);
            return Stream.empty();
        }
    }
}
