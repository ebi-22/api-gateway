package ebi.api_gateway.filter;

import ebi.api_gateway.config.ClientIpProperties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver(properties());

    @ParameterizedTest(name = "{0} with \"{1}\" resolves to {2}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
            // Untrusted peers cannot influence the result
            "203.0.113.9 | 1.1.1.1                | 203.0.113.9",
            "10.0.0.1    | -                      | 10.0.0.1",
            "10.0.0.1    | 203.0.113.9            | 203.0.113.9",
            "10.0.0.1    | 203.0.113.9, 10.0.0.2  | 203.0.113.9",
            // The left-most entry is whatever the client sent
            "10.0.0.1    | 1.1.1.1, 203.0.113.9   | 203.0.113.9",
            "10.0.0.1    | 2001:db8::1            | 2001:db8::1",
            "10.0.0.1    | evil.example.com       | 10.0.0.1",
            "10.0.0.1    | 203.0.113.9, garbage   | 10.0.0.1",
            "10.0.0.1    | 999.1.1.1              | 10.0.0.1",
    })
    void resolvesClientIp(String peer, String forwardedFor, String expected) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(peer);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        assertThat(resolver.resolve(request)).isEqualTo(expected);
    }

    private static ClientIpProperties properties() {
        ClientIpProperties properties = new ClientIpProperties();
        properties.setTrustedProxies(List.of("10.0.0.0/8"));
        return properties;
    }
}
