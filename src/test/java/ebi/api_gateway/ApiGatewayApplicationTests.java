package ebi.api_gateway;

import ebi.api_gateway.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;

class ApiGatewayApplicationTests extends PostgresIntegrationTest {

    @Test
    void startsAgainstMigratedPostgresSchema() {
        // Fails if any Flyway migration is broken or any entity does not match the schema
    }
}
