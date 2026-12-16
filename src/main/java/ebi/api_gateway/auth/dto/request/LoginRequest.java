package ebi.api_gateway.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    private String email;

    @NotBlank(message = "Password is required")
    private String password;

    // Trimmed before validation, so that padding cannot satisfy a minimum length
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }
}
