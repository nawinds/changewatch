package live.changewatch.server.http.monitoring

import jakarta.validation.Valid
import live.changewatch.monitoring.application.SourceService
import live.changewatch.server.auth.AuthenticatedAccountResolver
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.util.UUID

@RestController
@RequestMapping("/api/v1")
class SourceController(
    private val sources: SourceService,
    private val accounts: AuthenticatedAccountResolver,
) {
    @PostMapping("/sources")
    fun createOrGet(
        @RequestHeader("Authorization", required = false) auth: String?,
        @Valid @RequestBody request: SourceRequest,
    ): ResponseEntity<SourceResponse> {
        accounts.requireAccount(auth)
        val source = sources.createOrGet(request.spreadsheetId, request.sheetId, request.intervalSeconds)
        return ResponseEntity.ok().location(URI("/api/v1/sources/${source.id}")).body(SourceResponse.from(source))
    }

    @GetMapping("/sources/{id}")
    fun get(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable id: UUID,
    ): SourceResponse {
        accounts.requireAccount(auth)
        return SourceResponse.from(sources.get(id))
    }
}
