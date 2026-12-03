package live.changewatch.monitoring.adapter.googlesheets

import live.changewatch.monitoring.application.error.UpstreamFailure
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.util.concurrent.Flow

internal class LimitedBodySubscriber(
    private val maxBytes: Int,
) : HttpResponse.BodySubscriber<ByteArray> {
    private val delegate = HttpResponse.BodySubscribers.ofByteArray()
    private var received = 0L
    private lateinit var subscription: Flow.Subscription

    override fun getBody() = delegate.body

    override fun onSubscribe(s: Flow.Subscription) {
        subscription = s
        delegate.onSubscribe(s)
    }

    override fun onNext(items: List<ByteBuffer>) {
        received += items.sumOf { it.remaining().toLong() }
        if (received > maxBytes) {
            subscription.cancel()
            delegate.onError(UpstreamFailure("Google sheet exceeds $maxBytes bytes"))
        } else {
            delegate.onNext(items)
        }
    }

    override fun onError(t: Throwable) = delegate.onError(t)

    override fun onComplete() = delegate.onComplete()
}
