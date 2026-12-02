package org.jetbrains.kotlin.showcase.feedback.privateHelperBeforeFirstCaller

class PortFormatter {
    fun displayPort(port: Int): String = formatPort(port)

    private fun formatPort(rawPort: String): String = rawPort.trim()

    fun displayConfiguredPort(rawPort: String): String = formatPort(rawPort)

    fun formatPort(port: Int): String = port.toString()
}
