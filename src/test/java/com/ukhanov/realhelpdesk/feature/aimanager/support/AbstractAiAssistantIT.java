package com.ukhanov.realhelpdesk.feature.aimanager.support;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.ukhanov.realhelpdesk.AbstractIntegrationTest;

/**
 * База AI-сценариев: поднимает SMTP GreenMail и направляет на него тестовый {@link JavaMailSenderImpl}, чтобы создание
 * портала и уведомления не падали на недоступном localhost:25.
 */
public abstract class AbstractAiAssistantIT extends AbstractIntegrationTest {

    private static GreenMail greenMail;

    @Autowired
    private JavaMailSenderImpl javaMailSender;

    @BeforeAll
    static void startSmtpServer() {
        greenMail = new GreenMail(new ServerSetup(0, "localhost", ServerSetup.PROTOCOL_SMTP));
        greenMail.start();
    }

    @AfterAll
    static void stopSmtpServer() {
        if (greenMail != null) {
            greenMail.stop();
        }
    }

    @BeforeEach
    void configureSmtp() {
        greenMail.reset();
        javaMailSender.setHost("localhost");
        javaMailSender.setPort(greenMail.getSmtp().getPort());
        javaMailSender.setUsername(null);
        javaMailSender.setPassword(null);
    }
}
