private class Handler

private class CommandHandlers(
    val getCommand: Handler,
    val setCommand: Handler,
)

private fun handlerFor(commandName: String, handlers: CommandHandlers): Handler {
    val isGetCommand = commandName.startsWith("GET")
    return if (isGetCommand) handlers.getCommand else handlers.setCommand
}
