package ebi.api_gateway.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * A request that could not be relayed to, or completed by, a downstream service.
 * The message is returned to the client and must not contain internal addresses.
 */
@Getter
public class GatewayException extends RuntimeException {

    private final HttpStatus status;

    public GatewayException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public GatewayException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }
}
