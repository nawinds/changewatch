package live.changewatch.server.donation

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.content
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.web.client.RestClient
import java.net.SocketTimeoutException
import java.util.UUID
import kotlin.test.assertEquals

class ZBankPaymentGatewayTest {
    private val builder = RestClient.builder()
    private val server = MockRestServiceServer.bindTo(builder).build()
    private val gateway = ZBankPaymentGateway("https://bank.example/zbank/", "test-key", jacksonObjectMapper(), builder.build())
    private val request = DonationRequest(UUID.randomUUID(), "4000000000000002", 10, 2029, "007", 10001)
    private val bankRequestId = UUID.randomUUID()
    private val operationId = UUID.randomUUID()

    @Test
    fun `a timeout preserves the bank key and the exact payment body for a retry`() {
        expectPayment().andRespond(withException(SocketTimeoutException()))
        expectPayment().andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
            .body(operation("SUCCEEDED")))
        assertEquals(BankResult.Pending(), gateway.pay(bankRequestId, request))
        assertEquals(BankResult.Final(DonationStatus.SUCCEEDED, operationId, null), gateway.pay(bankRequestId, request))
        server.verify()
    }

    @Test
    fun `bank decline exposes only the documented reason and operation ID`() {
        expectPayment().andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
            .contentType(MediaType.APPLICATION_JSON).body(operation("DECLINED", "INSUFFICIENT_FUNDS")))
        assertEquals(
            BankResult.Final(DonationStatus.DECLINED, operationId, "INSUFFICIENT_FUNDS"),
            gateway.pay(bankRequestId, request),
        )
        server.verify()
    }

    @Test
    fun `a bank conflict leaves the payment unresolved`() {
        expectPayment().andRespond(withStatus(HttpStatus.CONFLICT))
        assertEquals(BankResult.Pending("CONFLICT"), gateway.pay(bankRequestId, request))
        server.verify()
    }

    @Test
    fun `an inconsistent success response leaves the payment unresolved`() {
        expectPayment().andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON)
            .body(operation("SUCCEEDED").replace("10001", "10002")))
        assertEquals(BankResult.Pending(), gateway.pay(bankRequestId, request))
        server.verify()
    }

    private fun expectPayment() = server.expect(requestTo("https://bank.example/zbank/api/partner/payments"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer test-key"))
        .andExpect(header("Idempotency-Key", bankRequestId.toString()))
        .andExpect(content().json(
            """{"number":"4000000000000002","expiryMonth":10,"expiryYear":2029,"cvv":"007","amountKopecks":10001}""",
            org.springframework.test.json.JsonCompareMode.STRICT,
        ))

    private fun operation(status: String, errorCode: String? = null) =
        jacksonObjectMapper().writeValueAsString(mapOf(
            "id" to operationId, "kind" to "PAYMENT", "status" to status,
            "amountKopecks" to 10001, "errorCode" to errorCode, "sourceAccountId" to UUID.randomUUID(),
        ))
}
