package org.kata.payment.configuration;

import io.cucumber.spring.CucumberContextConfiguration;
import org.kata.payment.infrastructure.PaymentApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@CucumberContextConfiguration
@SpringBootTest(classes = PaymentApplication.class, properties = "app.ai.enabled=true")
@Import(AssistantTestConfiguration.class)
public class CucumberSpringConfiguration {
}
