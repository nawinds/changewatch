package live.changewatch.server.auth

import org.springframework.http.HttpStatus

internal class IdentityFailure(
    val status: HttpStatus,
    detail: String,
    cause: Throwable? = null,
) : RuntimeException(detail, cause)
