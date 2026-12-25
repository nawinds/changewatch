package live.changewatch.server.push

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import live.changewatch.monitoring.application.error.Conflict
import live.changewatch.server.auth.AuthenticatedAccountResolver
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/push/installations")
class PushInstallationsController(
    private val accounts: AuthenticatedAccountResolver,
    private val jdbc: JdbcTemplate,
) {
    @PutMapping("/{installationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun register(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable installationId: UUID,
        @Valid @RequestBody request: PushInstallationRequest,
    ) {
        val owner = accounts.requireAccount(auth).id
        val updated =
            jdbc.update(
                """
                INSERT INTO push_installations (id, owner_id, firebase_installation_id)
                VALUES (?, ?, ?)
                ON CONFLICT (id) DO UPDATE
                SET firebase_installation_id = excluded.firebase_installation_id, refreshed_at = now()
                WHERE push_installations.owner_id = excluded.owner_id
                """.trimIndent(),
                installationId,
                owner,
                request.firebaseInstallationId,
            )
        if (updated == 0) throw Conflict("Push installation is already registered")
    }

    @DeleteMapping("/{installationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unregister(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable installationId: UUID,
    ) {
        val owner = accounts.requireAccount(auth).id
        jdbc.update("DELETE FROM push_installations WHERE id = ? AND owner_id = ?", installationId, owner)
    }
}

data class PushInstallationRequest(
    @field:NotBlank @field:Size(max = 256) val firebaseInstallationId: String,
    @field:Pattern(regexp = "ru|en") val locale: String = "ru",
)
