import kotlin.coroutines.Continuation
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn as startWithoutInterceptor

/**
 * Starts an unintercepted coroutine with receiver type [R] and result type [T] and executes it until its first suspension.
 * Returns the result of the coroutine or throws its exception if it does not suspend or [COROUTINE_SUSPENDED] if it suspends.
 * In the latter case, the [completion] continuation is invoked when the coroutine completes with a result or an exception.
 *
 * The coroutine is started directly in the invoker's thread without going through the [ContinuationInterceptor] that might
 * be present in the completion's [CoroutineContext]. It is the invoker's responsibility to ensure that a proper invocation
 * context is established.
 *
 * This function is designed to be used from inside of [suspendCoroutineUninterceptedOrReturn] to resume the execution of the suspended
 * coroutine using a reference to the suspending function.
 */
@Suppress("UNCHECKED_CAST")
internal fun <R, T> (suspend R.() -> T).startCoroutineUninterceptedOrReturn(
    receiver: R,
    completion: Continuation<T>,
): Any? {
    val wrappedCompletion = wrapWithContinuationImpl(completion)
    val function = this as? ((R, Continuation<T>) -> Any?)
    return if (function == null)
        startCoroutineUninterceptedOrReturnFallback(this, receiver, wrappedCompletion)
    else
        function(receiver, wrappedCompletion)
}

private fun <T> wrapWithContinuationImpl(completion: Continuation<T>): Continuation<T> =
    object : Continuation<T> {
        override val context: CoroutineContext get() = completion.context
        override fun resumeWith(result: Result<T>) = completion.resumeWith(result)
    }

private fun <R, T> startCoroutineUninterceptedOrReturnFallback(
    function: suspend R.() -> T,
    receiver: R,
    completion: Continuation<T>,
): Any? = function.startWithoutInterceptor(receiver, completion)
