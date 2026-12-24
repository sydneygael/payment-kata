package org.kata.payment.infrastructure;

import org.kata.payment.domain.usecase.ReadPayment;
import org.kata.payment.infrastructure.adapter.in.mcp.PaymentMcp;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.ComponentScan;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

@SpringBootApplication
@ComponentScan(basePackages = {
        "org.kata.payment.infrastructure"
})
public class PaymentApplication {

    public static void main(String[] args) throws IOException {
        if (!Arrays.asList(args).contains("--mcp-stdio")) {
            SpringApplication.run(PaymentApplication.class, args);
            return;
        }
        var protocol = System.out;
        System.setOut(System.err);
        try (var app = new SpringApplicationBuilder(PaymentApplication.class).profiles("ai-mcp").run(args)) {
            new PaymentMcp(app.getBean(ReadPayment.class),
                    app.getEnvironment().getRequiredProperty("app.ai.mcp.payment-id"), app.getBean(ObjectMapper.class))
                    .serve(new InputStreamReader(System.in, StandardCharsets.UTF_8),
                            new OutputStreamWriter(protocol, StandardCharsets.UTF_8));
        }
    }
}
