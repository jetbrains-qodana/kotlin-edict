class User(val name: String)

/** Returns `true` when the [user] has an empty name. */
fun hasEmptyName(user: User): Boolean = user.name.isEmpty()
