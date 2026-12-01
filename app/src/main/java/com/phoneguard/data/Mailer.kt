package com.phoneguard.data

import java.io.File
import java.util.Date
import java.util.Properties
import javax.activation.DataHandler
import javax.activation.FileDataSource
import javax.mail.AuthenticationFailedException
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

class WrongLoginException(message: String) : Exception(message)

/** Sends mail through the user's own Gmail (SMTP + App Password). Free, no third-party service. */
object Mailer {

    fun send(gmail: String, appPassword: String, to: String, subject: String, body: String, attachment: File?) {
        val props = Properties().apply {
            put("mail.smtp.host", "smtp.gmail.com")
            put("mail.smtp.port", "465")
            put("mail.smtp.auth", "true")
            put("mail.smtp.ssl.enable", "true")
            put("mail.smtp.connectiontimeout", "20000")
            put("mail.smtp.timeout", "30000")
            put("mail.smtp.writetimeout", "30000")
        }
        val session = Session.getInstance(props, object : javax.mail.Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(gmail, appPassword)
        })
        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(gmail, "PhoneGuard"))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to))
            setSubject(subject, "UTF-8")
            val parts = MimeMultipart()
            parts.addBodyPart(MimeBodyPart().apply { setText(body, "UTF-8") })
            if (attachment != null && attachment.exists()) {
                parts.addBodyPart(
                    MimeBodyPart().apply {
                        dataHandler = DataHandler(FileDataSource(attachment))
                        fileName = attachment.name
                    },
                )
            }
            setContent(parts)
            sentDate = Date()
        }
        try {
            Transport.send(message)
        } catch (e: AuthenticationFailedException) {
            throw WrongLoginException("Gmail rejected the login. Check the Gmail address and the 16-letter App Password.")
        }
    }
}
