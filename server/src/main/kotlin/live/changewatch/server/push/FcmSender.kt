package live.changewatch.server.push

import com.fasterxml.jackson.databind.ObjectMapper
import com.google.auth.oauth2.GoogleCredentials
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@Component
@ConditionalOnProperty(name = ["changewatch.push.enabled"], havingValue = "true")
class FcmSender(
    private val json: ObjectMapper,
    @Value("\${GOOGLE_CLOUD_PROJECT}") project: String,
) {
    private val endpoint = URI.create("https://fcm.googleapis.com/v1/projects/$project/messages:send")
    private val credentials by lazy {
        GoogleCredentials.getApplicationDefault().createScoped("https://www.googleapis.com/auth/firebase.messaging")
    }
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    fun send(
        fid: String,
        data: Map<String, String>,
        ttlSeconds: Long,
    ): FcmResult {
        require(ttlSeconds > 0)
        credentials.refreshIfExpired()
        val body =
            json.writeValueAsString(
                mapOf(
                    "message" to
                        mapOf(
                            "fid" to fid,
                            "data" to data,
                            "android" to mapOf("priority" to "high", "ttl" to "${ttlSeconds}s"),
                        ),
                ),
            )
        val request =
            HttpRequest
                .newBuilder(endpoint)
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer ${credentials.accessToken.tokenValue}")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        val status = response.statusCode()
        if (status in 200..299) return FcmResult.Sent
        val errorCode =
            runCatching {
                json
                    .readTree(response.body())
                    .path("error")
                    .path("details")
                    .firstOrNull { it.path("@type").asText() == "type.googleapis.com/google.firebase.fcm.v1.FcmError" }
                    ?.path("errorCode")
                    ?.asText()
            }.getOrNull()
        if (errorCode == "UNREGISTERED") return FcmResult.Unregistered
        if (status == 400) return FcmResult.Rejected(status)
        val retryAt =
            response.headers().firstValue("Retry-After").orElse(null)?.let { retry ->
                retry.toLongOrNull()?.coerceIn(0, 86_400)?.let { Instant.now().plusSeconds(it) }
                    ?: runCatching { ZonedDateTime.parse(retry, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }.getOrNull()
            }
        return FcmResult.Retry(status, retryAt)
    }
}

sealed interface FcmResult {
    data object Sent : FcmResult

    data object Unregistered : FcmResult

    data class Rejected(
        val status: Int,
    ) : FcmResult

    data class Retry(
        val status: Int,
        val retryAt: Instant?,
    ) : FcmResult
}
