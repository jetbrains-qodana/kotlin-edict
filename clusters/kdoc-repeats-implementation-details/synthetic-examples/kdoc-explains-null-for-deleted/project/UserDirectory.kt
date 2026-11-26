data class UserId(val value: String)
data class User(val id: UserId, val deleted: Boolean)

class UserDirectory(private val users: Map<UserId, User>) {
    /** Finds the [User] for [id], or null when the user is deleted. */
    fun findUser(id: UserId): User? = users[id]?.takeUnless { it.deleted }
}
