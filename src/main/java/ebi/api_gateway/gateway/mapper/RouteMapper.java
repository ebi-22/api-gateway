package ebi.api_gateway.gateway.mapper;

import ebi.api_gateway.gateway.dto.response.RouteResponse;
import ebi.api_gateway.gateway.entity.GatewayRoute;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface RouteMapper {

    RouteResponse toResponse(GatewayRoute route);
}
