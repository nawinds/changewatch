package live.changewatch.monitoring.application.error

class Missing(
    message: String = "Resource not found",
) : RuntimeException(message)
