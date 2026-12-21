package com.darshil.guardrec

import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

/** Sends the one-time recovery code over the user's own SMTP account. */
object MailSender {

    fun sendOtp(
        host: String,
        port: Int,
        user: String,
        pass: String,
        to: String,
        code: String
    ) {
        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.host", host)
            put("mail.smtp.port", port.toString())
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "15000")
            put("mail.smtp.writetimeout", "15000")
        }
        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication =
                PasswordAuthentication(user, pass)
        })
        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(user))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to))
            subject = "GuardRec recovery code"
            setText(
                "Your GuardRec recovery code is $code.\n\n" +
                    "It expires in 10 minutes. If you did not request this, ignore this email."
            )
        }
        Transport.send(message)
    }
}
