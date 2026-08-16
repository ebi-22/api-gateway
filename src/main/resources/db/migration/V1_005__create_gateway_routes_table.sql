-- V1_005: Create gateway_routes table for dynamic route management
CREATE TABLE gateway_routes (
    id              BIGINT                      NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    route_id        VARCHAR(100)                NOT NULL,
    service_name    VARCHAR(100)                NOT NULL,
    -- Target URI of the downstream service (no trailing slash)
    uri             VARCHAR(500)                NOT NULL,
    -- Ant-style path pattern, e.g. /api/v1/proxy/orders/**
    path_pattern    VARCHAR(500)                NOT NULL,
    enabled         BOOLEAN                     NOT NULL DEFAULT TRUE,
    -- Number of path segments to strip before forwarding (0 = forward as-is)
    strip_prefix    SMALLINT                    NOT NULL DEFAULT 0,
    description     VARCHAR(500),
    created_by          VARCHAR(100),
    created_date_time   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT clock_timestamp(),
    updated_by          VARCHAR(100),
    updated_date_time   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT clock_timestamp(),

    CONSTRAINT uq_gateway_routes_route_id           UNIQUE (route_id),
    CONSTRAINT uq_gateway_routes_path_pattern       UNIQUE (path_pattern),
    CONSTRAINT chk_gateway_routes_strip_prefix      CHECK (strip_prefix >= 0),
    CONSTRAINT chk_gateway_routes_uri_no_slash      CHECK (uri NOT LIKE '%/'),
    CONSTRAINT chk_gateway_routes_route_id_format   CHECK (route_id ~ '^[a-z0-9][a-z0-9\-]*[a-z0-9]$')
);

COMMENT ON TABLE  gateway_routes               IS 'Dynamic reverse-proxy route registry. Admin-managed at runtime.';
COMMENT ON COLUMN gateway_routes.uri           IS 'Base URI of the downstream service. No trailing slash.';
COMMENT ON COLUMN gateway_routes.path_pattern  IS 'Incoming path pattern to match. Must be unique across all routes.';
COMMENT ON COLUMN gateway_routes.strip_prefix  IS 'Path segments to strip before forwarding to the downstream service.';

-- Fast lookup when matching an incoming request to a route
CREATE INDEX idx_gateway_routes_enabled ON gateway_routes (enabled) WHERE enabled = TRUE;

-- Seed routes use placeholder URIs — override with env vars in production
INSERT INTO gateway_routes (route_id, service_name, uri, path_pattern, strip_prefix, description) VALUES
    ('user-service',  'User Service',  'http://localhost:8081', '/api/v1/proxy/users/**',  3,
     'Routes to user management service. Override URI with USER_SERVICE_URL env var.'),
    ('order-service', 'Order Service', 'http://localhost:8082', '/api/v1/proxy/orders/**', 3,
     'Routes to order management service. Override URI with ORDER_SERVICE_URL env var.');
