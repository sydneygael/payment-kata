package org.kata.simulation;

import io.gatling.javaapi.core.*;
import io.gatling.javaapi.http.*;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.*;

public class InvestigationSimulation extends Simulation {

    HttpProtocolBuilder httpProtocol = http
            .baseUrl("http://localhost:9090")
            .acceptHeader("application/json");

    String createPaymentBody = """
            {
                "paymentType": "CREDIT_CARD",
                "paymentStatus": "NEW",
                "items": [
                    {
                        "name": "Item1",
                        "price": 100.0,
                        "quantity": 1
                    }
                ]
            }
            """;

    ScenarioBuilder investigationScenario = scenario("Investigation Smoke Scenario")
            .exec(http("Create Payment")
                    .post("/payments")
                    .body(StringBody(createPaymentBody)).asJson()
                    .check(status().is(200))
                    .check(jsonPath("$.id").saveAs("paymentId")))
            .repeat(5).on(
                    exec(http("Investigate Payment")
                            .post("/ai/investigations")
                            .body(StringBody("""
                                    {"paymentId":"#{paymentId}","question":"Is this payment immediately capturable?"}
                                    """)).asJson()
                            .check(status().is(200)))
                            .pause(Duration.ofSeconds(1)));

    {
        setUp(investigationScenario.injectOpen(atOnceUsers(1))).protocols(httpProtocol);
    }
}
