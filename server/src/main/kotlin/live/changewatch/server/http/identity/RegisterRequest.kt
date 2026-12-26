package live.changewatch.server.http.identity

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

class RegisterRequest(
    @field:NotBlank @field:Size(max = 100) val name: String,
    @field:Size(max = 32) val login: String? = null,
    @field:Size(max = 256) val password: String? = null,
)
