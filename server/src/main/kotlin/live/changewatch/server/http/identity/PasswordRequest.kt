package live.changewatch.server.http.identity

import jakarta.validation.constraints.Size

class PasswordRequest(
    @field:Size(max = 32) val login: String,
    @field:Size(max = 256) val password: String,
)
