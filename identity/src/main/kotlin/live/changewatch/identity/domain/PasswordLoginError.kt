package live.changewatch.identity.domain

class InvalidPasswordLogin(
    message: String,
) : RuntimeException(message)

class PasswordLoginConflict(
    message: String,
) : RuntimeException(message)

class PasswordLoginBusy : RuntimeException()

data class PasswordAccount(
    val account: Account,
    val passwordHash: String,
)
