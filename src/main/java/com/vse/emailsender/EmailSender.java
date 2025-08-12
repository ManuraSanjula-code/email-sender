package com.vse.emailsender;

import jakarta.mail.*;
import jakarta.mail.internet.*;

import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EmailSender {

    // SMTP Configuration
    private static final String SMTP_HOST = "mail.slt.com.lk";
    private static final int SMTP_PORT = 25;
    private static final String SMTP_USER = "vcnotifications";
    private static final String SMTP_PASS = "VCn0te#1@";
    private static final String FROM_EMAIL = "vcnotifications@slt.com.lk";
    private static final String FROM_NAME = "Visioncom Notifications";

    // Timeout settings (milliseconds)
    private static final int CONNECTION_TIMEOUT = 10_000;   // 10 seconds
    private static final int TIMEOUT = 15_000;              // 15 seconds

    // Thread pool for async sending (non-blocking)
    private static final ExecutorService executor = Executors.newFixedThreadPool(2);

    /**
     * Notifies employee when movement request is approved
     */
    public static void sendMovementApprovedEmail(String empEmail, String empName, String movementType, String date) {
        String subject = "Movement Request Approved";
        String body = buildMovementApprovedBody(empName, movementType, date);
        queueEmail(FROM_EMAIL, FROM_NAME, empEmail, empName, subject, body);
    }

    /**
     * Notifies employee when leave is approved and marked as No-Pay
     */
    public static void sendNoPayLeaveApprovedEmail(String empEmail, String empName,
                                                  String leaveType, String fromDate, String toDate) {
        String subject = "Leave Approved (No-Pay)";
        String body = buildNoPayLeaveApprovedBody(empName, leaveType, fromDate, toDate);
        queueEmail(FROM_EMAIL, FROM_NAME, empEmail, empName, subject, body);
    }

    // =============== Private Helpers ===============

    private static String buildMovementApprovedBody(String empName, String movementType, String date) {
        return "<h2>Movement Approved</h2>" +
                "<p>Dear " + htmlEncode(empName) + ",</p>" +
                "<p>Your movement request for <strong>" + htmlEncode(movementType) +
                "</strong> on <strong>" + date + "</strong> has been approved.</p>" +
                "<p>Thank you.</p>" +
                "<br><small>This is an automated notification. Please do not reply.</small>";
    }

    private static String buildNoPayLeaveApprovedBody(String empName, String leaveType, String fromDate, String toDate) {
        return "<h2>Unpaid Leave Approved</h2>" +
                "<p>Dear " + htmlEncode(empName) + ",</p>" +
                "<p>Your <strong>" + htmlEncode(leaveType) + "</strong> leave from <strong>" + fromDate +
                "</strong> to <strong>" + toDate + "</strong> has been approved as <strong>No-Pay Leave</strong>.</p>" +
                "<p>This may affect your salary. Contact HR if needed.</p>" +
                "<br><small>This is an automated notification. Please do not reply.</small>";
    }

    private static String htmlEncode(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                    .replace("<", "<")
                    .replace(">", ">")
                    .replace("\"", "&quot;")
                    .replace("'", "&#x27;");
    }

    // =============== Email Sending with Error Resilience ===============

    /**
     * Queues email to be sent asynchronously (non-blocking)
     */
    private static void queueEmail(String from, String fromName, String to, String toName,
                                   String subject, String body) {
        executor.submit(() -> sendEmail(from, fromName, to, toName, subject, body));
    }

    /**
     * Sends email with full error handling — never throws exception
     */
    private static void sendEmail(String from, String fromName, String to, String toName,
                                  String subject, String body) {
        // Validate recipient
        if (to == null || to.trim().isEmpty()) {
            System.err.println("Email skipped: Invalid recipient (null or empty)");
            return;
        }

        // Trim and validate email format (basic)
        to = to.trim();
        if (!to.matches("^[A-Za-z0-9+_.-]+@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})$")) {
            System.err.println("Invalid email format: " + to);
            return;
        }

        Properties props = new Properties();
        props.put("mail.smtp.host", SMTP_HOST);
        props.put("mail.smtp.port", SMTP_PORT);
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "false");
        props.put("mail.smtp.ssl.enable", "false");

        // Timeouts to prevent hanging
        props.put("mail.smtp.connectiontimeout", CONNECTION_TIMEOUT);
        props.put("mail.smtp.timeout", TIMEOUT);
        props.put("mail.smtp.writetimeout", TIMEOUT);

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(SMTP_USER, SMTP_PASS);
            }
        });

        // Optional: Enable debug output (set to true for troubleshooting)
        session.setDebug(false);

        try {
            MimeMessage message = new MimeMessage(session);

            // Set from
            message.setFrom(new InternetAddress(from, fromName));

            // Set reply-to
            message.setReplyTo(new Address[]{new InternetAddress(from, fromName)});

            // Set to
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(to, toName));

            // Subject
            message.setSubject(subject);

            // Create multipart email: HTML + Plain Text fallback
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(body, "text/html; charset=utf-8");

            MimeBodyPart textPart = new MimeBodyPart();
            textPart.setText("This is a plain-text version of the email.", "utf-8");

            MimeMultipart multipart = new MimeMultipart();
            multipart.addBodyPart(htmlPart);
            multipart.addBodyPart(textPart);

            message.setContent(multipart);
            message.saveChanges();

            // Send the email
            Transport.send(message);
            System.out.println("✅ Email successfully sent to: " + to);

        } catch (AddressException e) {
            System.err.println("❌ Invalid email address format: " + to + " | Error: " + e.getMessage());
        } catch (AuthenticationFailedException e) {
            System.err.println("❌ SMTP Authentication failed. Check username/password. | Error: " + e.getMessage());
        } catch (MessagingException e) {
            String msg = e.getMessage();

            if (msg != null && msg.contains("Connection timed out") || msg.contains("connect timed out")) {
                System.err.println("❌ Failed to connect to mail server: Timeout. Check network or firewall. | Host: " + SMTP_HOST);
            } else if (msg != null && msg.contains("Connection refused")) {
                System.err.println("❌ Connection refused. Mail server may be down or blocked by firewall.");
            } else if (msg != null && (msg.contains("Unknown SMTP host") || msg.contains("Host unknown"))) {
                System.err.println("❌ SMTP host not found: '" + SMTP_HOST + "'. Check DNS or hostname.");
            } else if (msg != null && msg.contains("EOF on socket")) {
                System.err.println("❌ Secure connection issue. Server may require SSL/TLS (not enabled).");
            } else {
                System.err.println("❌ Messaging error sending email to " + to + ": " + e.getMessage());
            }
        } catch (Exception e) {
            // Catch-all for any unexpected error (e.g., OOM, etc.)
            System.err.println("❌ Unexpected error sending email to " + to + ": " + e.getClass().getSimpleName() + " - " + e.getMessage());
            e.printStackTrace(); // Log full stack trace for debugging
        }
    }

    // =============== Graceful Shutdown ===============

    /**
     * Call this when shutting down the application
     */
    public static void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // =============== Test Main Method ===============

    public static void main(String[] args) {
        System.out.println("Sending test notifications...");

        // Test: Movement Approved
        sendMovementApprovedEmail("nhemapala@slt.com.lk", "Kamal Perera", "Official Travel", "2025-04-05");

        // Test: No-Pay Leave Approved
//        sendNoPayLeaveApprovedEmail("nimali@slt.com.lk", "Nimali Silva", "Annual Leave", "2025-04-10", "2025-04-14");

        // Simulate app continues running...
        System.out.println("Application continues running normally...");

        // Optional: shutdown gracefully when done
        // shutdown();
    }
}
