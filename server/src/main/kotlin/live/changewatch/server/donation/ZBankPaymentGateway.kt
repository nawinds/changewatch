package live.changewatch.server.donation

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import java.net.URI
import java.net.http.HttpClient
import java.time.Duration
import java.util.UUID

@Component
class ZBankPaymentGateway(
    @Value("\${changewatch.donations.zbank.base-url:}") baseUrl: String,
    @Value("\${changewatch.donations.zbank.api-key:}") private val apiKey: String,
    private val json: ObjectMapper,
    @Qualifier("zBankRestClient") private val bank: RestClient,
) {
    private val payments = baseUrl.trim().takeIf(String::isNotEmpty)?.let { configured ->
        val uri = URI.create(configured)
        require(
            uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
                uri.query == null && uri.fragment == null,
        ) { "ZBANK_BASE_URL must be an HTTPS API base URL" }
        URI.create(configured.trimEnd('/') + "/api/partner/payments")
    }
    val enabled: Boolean get() = payments != null && apiKey.isNotBlank()

    fun pay(bankRequestId: UUID, request: DonationRequest): BankResult {
        return try {
            bank.post().uri(requireNotNull(payments))
                .headers {
                    it.setBearerAuth(apiKey)
                    it.set("Idempotency-Key", bankRequestId.toString())
                }
                .contentType(MediaType.APPLICATION_JSON)
                .body(BankRequest(request.cardNumber, request.expiryMonth, request.expiryYear, request.cvv, request.amountKopecks))
                .exchange { _, response ->
                    val status = response.statusCode.value()
                    if (status !in setOf(200, 422)) {
                        return@exchange BankResult.Pending(if (status == 409) "CONFLICT" else null)
                    }

                    val body = try {
                        json.readValue(response.body, BankResponse::class.java)
                    } catch (_: java.io.IOException) {
                        return@exchange BankResult.Pending()
                    }
                    if (body.kind != "PAYMENT" || body.amountKopecks != request.amountKopecks) {
                        return@exchange BankResult.Pending()
                    }
                    when {
                        status == 200 && body.status == "SUCCEEDED" ->
                            BankResult.Final(DonationStatus.SUCCEEDED, body.id, null)
                        status == 422 && body.status == "DECLINED" ->
                            BankResult.Final(DonationStatus.DECLINED, body.id, body.errorCode?.takeIf(knownDeclines::contains))
                        else -> BankResult.Pending()
                    }
                } ?: BankResult.Pending()
        } catch (_: RestClientException) {
            BankResult.Pending()
        }
    }

    private companion object {
        val knownDeclines = setOf(
            "INSUFFICIENT_FUNDS", "CARD_UNAVAILABLE", "INVALID_CARD_DETAILS",
            "CVV_REISSUE_REQUIRED", "CVV_ENDPOINT_UNAVAILABLE", "CHECK_STATUS",
        )
    }

    private class BankRequest(
        val number: String,
        val expiryMonth: Int,
        val expiryYear: Int,
        val cvv: String,
        val amountKopecks: Long,
    )

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private class BankResponse(
        val id: UUID,
        val kind: String,
        val status: String,
        val amountKopecks: Long,
        val errorCode: String? = null,
    )
}

@Configuration(proxyBeanMethods = false)
class ZBankHttpConfiguration {
    @Bean
    fun zBankRestClient(builder: RestClient.Builder): RestClient {
        val http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build()
        val factory = JdkClientHttpRequestFactory(http).apply { setReadTimeout(Duration.ofSeconds(12)) }
        return builder.requestFactory(factory).build()
    }
}

sealed interface BankResult {
    data class Pending(val errorCode: String? = null) : BankResult
    data class Final(val status: DonationStatus, val operationId: UUID, val errorCode: String?) : BankResult
}
