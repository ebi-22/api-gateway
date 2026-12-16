package ebi.api_gateway.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "client-ip")
public class ClientIpProperties {

    /** IPs or CIDR ranges of load balancers whose X-Forwarded-For header is believed. */
    private List<String> trustedProxies = List.of("127.0.0.1", "::1");
}
