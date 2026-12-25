package live.changewatch.server.http.error

import jakarta.servlet.http.HttpServletRequest
import live.changewatch.monitoring.application.error.Conflict
import live.changewatch.monitoring.application.error.Missing
import live.changewatch.monitoring.application.error.UpstreamFailure
import live.changewatch.monitoring.domain.InvalidInput
import live.changewatch.server.auth.IdentityFailure
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException
import java.net.URI

@RestControllerAdvice
class ApiExceptionHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(Exception::class)
    fun error(
        error: Exception,
        request: HttpServletRequest,
    ): ResponseEntity<ProblemDetail> {
        val status =
            when (error) {
                is InvalidInput, is MethodArgumentNotValidException, is HttpMessageNotReadableException,
                is MethodArgumentTypeMismatchException, is MissingServletRequestParameterException,
                -> HttpStatus.BAD_REQUEST

                is IdentityFailure -> error.status
                is Missing, is NoResourceFoundException -> HttpStatus.NOT_FOUND
                is Conflict -> HttpStatus.CONFLICT
                is UpstreamFailure -> HttpStatus.BAD_GATEWAY
                is HttpRequestMethodNotSupportedException -> HttpStatus.METHOD_NOT_ALLOWED
                is HttpMediaTypeNotSupportedException -> HttpStatus.UNSUPPORTED_MEDIA_TYPE
                else -> HttpStatus.INTERNAL_SERVER_ERROR
            }
        val detail =
            when (error) {
                is MethodArgumentNotValidException ->
                    error.bindingResult.fieldErrors.joinToString(
                        "; ",
                    ) { "${it.field}: ${it.defaultMessage}" }
                is HttpMessageNotReadableException -> "Malformed JSON, missing required field, unknown field or invalid enum value"
                is MethodArgumentTypeMismatchException -> "Invalid parameter: ${error.name}"
                else ->
                    if (status == HttpStatus.INTERNAL_SERVER_ERROR) {
                        "Internal server error"
                    } else {
                        error.message
                            ?: status.reasonPhrase
                    }
            }
        if (status == HttpStatus.INTERNAL_SERVER_ERROR) {
            log.error("request_failed path={}", request.requestURI, error)
        } else {
            log.info("request_rejected path={} status={}", request.requestURI, status.value())
        }
        val problem = ProblemDetail.forStatusAndDetail(status, detail)
        problem.instance = URI(request.requestURI)
        val response = ResponseEntity.status(status)
        if (status == HttpStatus.UNAUTHORIZED) response.header("WWW-Authenticate", "Bearer")
        return response.body(problem)
    }
}
