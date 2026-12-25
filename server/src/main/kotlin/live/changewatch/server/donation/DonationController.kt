package live.changewatch.server.donation

import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Pattern
import live.changewatch.server.auth.AuthenticatedAccountResolver
import org.springframework.http.CacheControl
import org.springframework.http.HttpHeaders
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/donations/z-bank")
class DonationController(
    private val accounts: AuthenticatedAccountResolver,
    private val bank: ZBankPaymentGateway,
    private val jdbc: JdbcTemplate,
) {
    @GetMapping
    fun current(
        @RequestHeader(HttpHeaders.AUTHORIZATION, required = false) authorization: String?,
    ): ResponseEntity<DonationState> {
        val owner = accounts.requireAccount(authorization).id
        if (!bank.enabled) return state(503, DonationState(available = false))
        return state(200, DonationState(available = true, attempt = latest(owner)?.attempt))
    }

    @PostMapping
    fun pay(
        @RequestHeader(HttpHeaders.AUTHORIZATION, required = false) authorization: String?,
        @Valid @RequestBody request: DonationRequest,
    ): ResponseEntity<DonationState> {
        val owner = accounts.requireAccount(authorization).id
        if (!bank.enabled) return state(503, DonationState(available = false))

        // Commit the bank idempotency key before crossing the network. The partial unique index
        // prevents a second unresolved donation for this account, including from another device.
        jdbc.update(
            """
            INSERT INTO zbank_donation (id, owner_id, bank_request_id, amount_kopecks, status)
            VALUES (?, ?, ?, ?, 'PENDING') ON CONFLICT DO NOTHING
            """.trimIndent(),
            request.attemptId, owner, UUID.randomUUID(), request.amountKopecks,
        )
        val stored = find(owner, request.attemptId)
            ?: return state(409, DonationState(true, latest(owner)?.attempt, "PENDING_ELSEWHERE"))
        if (stored.attempt.amountKopecks != request.amountKopecks) {
            return state(409, DonationState(true, stored.attempt, "CONFLICT"))
        }
        if (stored.attempt.status != DonationStatus.PENDING) return result(stored.attempt)

        when (val response = bank.pay(stored.bankRequestId, request)) {
            is BankResult.Pending -> {
                val current = find(owner, request.attemptId)?.attempt ?: stored.attempt
                if (current.status != DonationStatus.PENDING) return result(current)
                return state(if (response.errorCode == "CONFLICT") 409 else 503,
                    DonationState(true, current, response.errorCode))
            }
            is BankResult.Final -> {
                jdbc.update(
                    """
                    UPDATE zbank_donation SET status = ?, operation_id = ?, error_code = ?
                    WHERE id = ? AND owner_id = ? AND status = 'PENDING'
                    """.trimIndent(),
                    response.status.name, response.operationId, response.errorCode, request.attemptId, owner,
                )
                return result(checkNotNull(find(owner, request.attemptId)).attempt)
            }
        }
    }

    private fun latest(owner: UUID): StoredDonation? = jdbc.query(
        """
        $select WHERE owner_id = ?
        ORDER BY (status = 'PENDING') DESC, created_at DESC, id DESC LIMIT 1
        """.trimIndent(), mapper, owner,
    ).singleOrNull()

    private fun find(owner: UUID, id: UUID): StoredDonation? =
        jdbc.query("$select WHERE owner_id = ? AND id = ?", mapper, owner, id).singleOrNull()

    private fun result(attempt: DonationAttempt): ResponseEntity<DonationState> =
        state(if (attempt.status == DonationStatus.DECLINED) 422 else 200, DonationState(true, attempt))

    private fun state(code: Int, body: DonationState): ResponseEntity<DonationState> =
        ResponseEntity.status(code).cacheControl(CacheControl.noStore()).body(body)

    private companion object {
        const val select = "SELECT id, bank_request_id, amount_kopecks, status, operation_id, error_code FROM zbank_donation"
        val mapper = RowMapper { row, _ ->
            StoredDonation(
                row.getObject("bank_request_id", UUID::class.java),
                DonationAttempt(
                    row.getObject("id", UUID::class.java),
                    row.getLong("amount_kopecks"),
                    DonationStatus.valueOf(row.getString("status")),
                    row.getObject("operation_id", UUID::class.java),
                    row.getString("error_code"),
                ),
            )
        }
    }

    private data class StoredDonation(val bankRequestId: UUID, val attempt: DonationAttempt)
}

class DonationRequest(
    val attemptId: UUID,
    @field:Pattern(regexp = "[0-9]{16}") val cardNumber: String,
    @field:Min(1) @field:Max(12) val expiryMonth: Int,
    @field:Min(2000) @field:Max(9999) val expiryYear: Int,
    @field:Pattern(regexp = "[0-9]{3}") val cvv: String,
    @field:Min(1) @field:Max(100_000_000_000_000) val amountKopecks: Long,
)

enum class DonationStatus { PENDING, SUCCEEDED, DECLINED }

data class DonationAttempt(
    val id: UUID,
    val amountKopecks: Long,
    val status: DonationStatus,
    val operationId: UUID?,
    val errorCode: String?,
)

data class DonationState(val available: Boolean, val attempt: DonationAttempt? = null, val errorCode: String? = null)
