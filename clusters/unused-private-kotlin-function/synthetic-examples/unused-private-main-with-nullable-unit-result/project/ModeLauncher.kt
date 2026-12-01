fun main(args: Array<String>) {
    args.forEach(::println)
}

private fun main() = System.getProperty("app.mode")?.let { println(it) }
