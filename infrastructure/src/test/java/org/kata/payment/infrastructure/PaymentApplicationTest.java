package org.kata.payment.infrastructure;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kata.payment.infrastructure.adapter.in.rest.dto.PaymentResponse;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class PaymentApplicationTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void startsWithBatchAndHealth(@Autowired JobRepository jobs) throws Exception {
        assertThat(jobs).isNotNull();
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void keepsAiDisabledByDefaultAndPaymentApiAvailable(@Autowired Environment environment) throws Exception {
        assertThat(environment.getProperty("app.ai.enabled")).isEqualTo("false");
        assertThat(environment.getProperty("spring.ai.model.chat")).isEqualTo("none");
        assertThat(environment.getProperty("spring.ai.model.embedding")).isEqualTo("none");

        mvc.perform(post("/ai/investigations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":\"" + java.util.UUID.randomUUID()
                                + "\",\"question\":\"Why is this payment pending?\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("AI investigations are unavailable."));
        mvc.perform(get("/payments")).andExpect(status().isOk());
    }

    @Test
    void linksTechnicalGuideFromOpenApi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.externalDocs.url").value("/docs/index.html"));
    }

    @Test
    void documentsSpringAiAndItsVerificationStrategy() throws Exception {
        mvc.perform(get("/docs/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ChatClient")))
                .andExpect(content().string(containsString("@Tool")))
                .andExpect(content().string(containsString("VectorStore")))
                .andExpect(content().string(containsString("SpringAiInvestigationModelTest")))
                .andExpect(content().string(containsString("assistant.feature")))
                .andExpect(content().string(containsString(":infrastructure:aiEval")));
    }

    @Test
    void servesTechnicalGuideWithApiReference() throws Exception {
        mvc.perform(get("/docs/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("../swagger-ui/index.html")))
                .andExpect(content().string(containsString("PUT /payments/{id}")))
                .andExpect(content().string(containsString("POST /ai/investigations")));
    }

    @Test
    void publishesPaymentOperations() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/payments'].get").exists())
                .andExpect(jsonPath("$.paths['/payments'].post").exists())
                .andExpect(jsonPath("$.paths['/payments/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/payments/{id}'].put").exists());
    }

    @Test
    void servesSwaggerUi() throws Exception {
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }

    @Test
    void reportsMissingPayment() throws Exception {
        mvc.perform(get("/payments/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void preservesDecimalPricesAcrossRequests(@Autowired ObjectMapper mapper) throws Exception {
        var request = """
                {"paymentType":"CREDIT_CARD","paymentStatus":"%s",
                 "items":[{"name":"Book","price":19.985,"quantity":2}]}
                """;
        var response = mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON)
                        .content(request.formatted("NEW")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andReturn().getResponse();

        var created = mapper.readValue(response.getContentAsByteArray(), PaymentResponse.class);
        var read = mvc.perform(get("/payments/{id}", created.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentType").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.paymentStatus").value("NEW"))
                .andExpect(jsonPath("$.items[0].price").isNumber())
                .andReturn().getResponse();

        assertThat(mapper.readValue(read.getContentAsByteArray(), PaymentResponse.class)).isEqualTo(created);
        assertThat(created.items()).containsExactly(
                new PaymentResponse.ItemResponse("Book", new BigDecimal("19.98"), 2));

        var updated = mvc.perform(put("/payments/{id}", created.id()).contentType(MediaType.APPLICATION_JSON)
                        .content(request.formatted("AUTHORIZED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("AUTHORIZED"))
                .andReturn().getResponse();
        var authorized = mapper.readValue(updated.getContentAsByteArray(), PaymentResponse.class);
        assertThat(authorized.id()).isEqualTo(created.id());
        assertThat(authorized.items()).isEqualTo(created.items());

        var list = mvc.perform(get("/payments"))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        assertThat(mapper.readValue(list.getContentAsByteArray(), PaymentResponse[].class)).contains(authorized);
    }
}

@SpringBootTest(properties = "app.payment.storage.type=jpa")
class JpaPaymentApplicationTest extends PaymentApplicationTest {
}
