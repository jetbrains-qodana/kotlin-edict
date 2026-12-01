private enum class Reply { ACCEPTED, REJECTED }
private enum class DeliveryStatus { ACCEPTED, REJECTED }

private class Delivery(private val reply: Reply) {
    /**
     * Implications of the peer's reply:
     * - For [Reply.ACCEPTED], the peer has stored the payload durably.
     * - For [Reply.REJECTED], the caller must keep the original payload for a later attempt.
     */
    private val status: DeliveryStatus
        get() = when (reply) {
            Reply.ACCEPTED -> DeliveryStatus.ACCEPTED
            Reply.REJECTED -> DeliveryStatus.REJECTED
        }
}
