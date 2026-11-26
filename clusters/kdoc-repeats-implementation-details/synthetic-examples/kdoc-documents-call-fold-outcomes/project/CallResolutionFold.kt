sealed interface CallResolutionAttempt
class SimpleCall(val resolvedCalls: List<SimpleCall>) : CallResolutionAttempt
class SimpleError(val errors: List<SimpleError>) : CallResolutionAttempt
class MultiCall(
    val successfulCalls: List<SimpleCall>,
    val errors: List<SimpleError>,
    val allSucceeded: Boolean,
) : CallResolutionAttempt

/**
 * Folds over a [CallResolutionAttempt] depending on whether the resolution succeeded.
 *
 * - [SimpleCall]: invokes [onSuccess] with the resolved call.
 * - [SimpleError]: invokes [onFailure] with the error wrapped in a single-element list.
 * - [MultiCall]: if all sub-calls succeeded, invokes [onSuccess] with the assembled calls; otherwise invokes [onFailure] with only
 *   the errors of the failed sub-calls. Successful sub-calls are not passed to [onFailure].
 */
inline fun <T> CallResolutionAttempt.fold(
    onSuccess: (List<SimpleCall>) -> T,
    onFailure: (List<SimpleError>) -> T,
): T = when (this) {
    is SimpleCall -> onSuccess(resolvedCalls)
    is SimpleError -> onFailure(errors)
    is MultiCall -> if (allSucceeded) onSuccess(successfulCalls) else onFailure(errors)
}
