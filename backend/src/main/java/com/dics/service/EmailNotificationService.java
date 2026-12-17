package com.dics.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailNotificationService {

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public EmailNotificationService(JavaMailSender mailSender,
                                    @Value("${app.mail.from:no-reply@dics.local}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void sendPasswordResetCode(String email, String code) {
        SimpleMailMessage message = baseMessage(email, "DICS password reset code");
        message.setText("Your DICS password reset code is: " + code
                + "\n\nThis code expires in 10 minutes. If you did not request it, ignore this email.");
        mailSender.send(message);
    }

    public void sendDiagramShared(String email, String diagramName, String permission,
                                  String diagramUrl, String inviterName) {
        SimpleMailMessage message = baseMessage(email, "A diagram was shared with you");
        message.setText((inviterName == null || inviterName.isBlank() ? "Someone" : inviterName)
                + " shared the diagram '" + diagramName + "' with you as " + permission + "."
                + "\n\nOpen it here: " + diagramUrl
                + "\n\nYou can also find it under 'Shared with me' in your DICS workspace.");
        mailSender.send(message);
    }

    public void sendDiagramInvitation(String email, String diagramName, String permission,
                                      String invitationUrl, String inviterName) {
        SimpleMailMessage message = baseMessage(email, "You were invited to a diagram");
        message.setText((inviterName == null || inviterName.isBlank() ? "Someone" : inviterName)
                + " invited you to collaborate on the diagram '" + diagramName + "' as " + permission + "."
                + "\n\nAccept the invitation here: " + invitationUrl
                + "\n\nSign in or register with this email address, then open the invitation link again.");
        mailSender.send(message);
    }

    private SimpleMailMessage baseMessage(String to, String subject) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(to);
        message.setSubject(subject);
        return message;
    }
}
