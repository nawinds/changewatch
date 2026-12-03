package live.changewatch.server.http.monitoring

import jakarta.validation.Valid
import live.changewatch.monitoring.application.CheckService
import live.changewatch.monitoring.application.MonitorService
import live.changewatch.monitoring.domain.monitor.Rule
import live.changewatch.server.auth.AuthenticatedAccountResolver
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.net.URI
import java.util.UUID

@RestController
@RequestMapping("/api/v1")
class MonitorController(
    private val monitors: MonitorService,
    private val checks: CheckService,
    private val accounts: AuthenticatedAccountResolver,
) {
    @PostMapping("/monitors")
    fun create(
        @RequestHeader("Authorization", required = false) auth: String?,
        @Valid @RequestBody request: MonitorRequest,
    ): ResponseEntity<MonitorResponse> {
        val monitor =
            monitors.create(
                accounts.requireAccount(auth).id,
                request.sourceId,
                request.name,
                request.rowKey,
                request.rowValue,
                request.columns,
                Rule.valueOf(request.rule.name),
            )
        return ResponseEntity.created(URI("/api/v1/monitors/${monitor.id}")).body(MonitorResponse.from(monitor))
    }

    @GetMapping("/monitors")
    fun list(
        @RequestHeader("Authorization", required = false) auth: String?,
        @RequestParam(defaultValue = "50") limit: Int,
        @RequestParam(defaultValue = "0") offset: Int,
    ) = monitors.list(accounts.requireAccount(auth).id, limit, offset).map(MonitorResponse::from)

    @GetMapping("/monitors/{id}")
    fun get(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable id: UUID,
    ) = MonitorResponse.from(monitors.get(accounts.requireAccount(auth).id, id))

    @PatchMapping("/monitors/{id}")
    fun active(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable id: UUID,
        @RequestBody request: ActiveRequest,
    ) = MonitorResponse.from(monitors.active(accounts.requireAccount(auth).id, id, request.active))

    @DeleteMapping("/monitors/{id}")
    fun delete(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable id: UUID,
    ): ResponseEntity<Void> {
        monitors.delete(accounts.requireAccount(auth).id, id)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/monitors/{id}/changes")
    fun history(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable id: UUID,
        @RequestParam(defaultValue = "50") limit: Int,
        @RequestParam(defaultValue = "0") offset: Int,
        @RequestParam(defaultValue = "false") matchedOnly: Boolean,
    ) = monitors.history(accounts.requireAccount(auth).id, id, limit, offset, matchedOnly).map(ChangeResponse::from)

    @PostMapping("/monitors/{id}/check")
    fun check(
        @RequestHeader("Authorization", required = false) auth: String?,
        @PathVariable id: UUID,
    ) = CheckResponse.from(checks.checkFor(accounts.requireAccount(auth).id, id))
}
