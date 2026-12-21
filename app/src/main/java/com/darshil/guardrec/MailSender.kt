package com.darshil.guardrec

import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

object MailSender {

    fun sendOtp(
        host: String,
        port: Int,
        user: String,
        pass: String,
        to: String,
        code: String
    ) {
        val cleanHost = host.trim()
        val cleanUser = user.trim()
        val cleanPass = pass.replace(" ", "").trim()
        val cleanTo = to.trim()

        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", cleanHost)
            put("mail.smtp.port", port.toString())
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "15000")
            put("mail.smtp.writetimeout", "15000")
            put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
            put("mail.smtp.ssl.trust", cleanHost)
            if (port == 465) {
                put("mail.smtp.ssl.enable", "true")
                put("mail.smtp.socketFactory.port", "465")
                put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory")
                put("mail.smtp.socketFactory.fallback", "false")
            } else {
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.starttls.required", "true")
            }
        }
        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication =
                PasswordAuthentication(cleanUser, cleanPass)
        })
        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(cleanUser))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(cleanTo))
            subject = "GuardRec recovery code"
            setText(
                "Your GuardRec recovery code is $code.\n\n" +
                    "It expires in 10 minutes. If you did not request this, ignore this email."
            )
        }
        Transport.send(message)
    }
}
