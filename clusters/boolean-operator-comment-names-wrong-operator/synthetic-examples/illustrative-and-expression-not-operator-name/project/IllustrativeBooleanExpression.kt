fun isEarlierPreferred(a: Int, b: Int, current: Int?): Boolean {
    // If two values are equivalent (a <= b && a >= b), lookup()
    // has returned the first one.
    return current == null || current < b
}
