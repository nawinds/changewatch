package live.changewatch.identity.domain

class Unauthenticated : RuntimeException("Valid Bearer token required")
