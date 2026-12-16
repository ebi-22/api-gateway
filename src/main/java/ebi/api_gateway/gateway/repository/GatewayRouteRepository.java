package ebi.api_gateway.gateway.repository;

import ebi.api_gateway.gateway.entity.GatewayRoute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GatewayRouteRepository extends JpaRepository<GatewayRoute, Long> {

    List<GatewayRoute> findAllByEnabledTrue();


    boolean existsByRouteId(String routeId);

    Optional<GatewayRoute> findByPathPattern(String pathPattern);
}
