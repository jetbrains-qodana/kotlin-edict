package edict.examples.propertycomment

internal class MailSettings(val fromAddressForNotifications: String)

internal class NotificationMailer(mailConfig: MailSettings) {
    // Reads the mail config's From address.
    val senderAddress = mailConfig.fromAddressForNotifications
}
