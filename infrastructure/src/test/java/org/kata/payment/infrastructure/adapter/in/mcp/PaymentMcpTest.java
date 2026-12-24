package org.kata.payment.infrastructure.adapter.in.mcp;

import org.junit.jupiter.api.Test;
import org.kata.payment.domain.model.*;
import org.kata.payment.domain.usecase.ReadPayment;
import tools.jackson.databind.ObjectMapper;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PaymentMcpTest {
    @Test
    void stdioExposesOnlyArgumentFreeReadsOfTheConfiguredPayment() throws Exception {
        var reader = mock(ReadPayment.class);
        var id = new PaymentId("1");
        when(reader.execute(id)).thenReturn(Payment.builder().id(id).status(Payment.PaymentStatus.NEW)
                .paymentType(Payment.PaymentType.PAYPAL).items(List.of(new Item("secret", new Money(2), 1))).build());
        var requests = """
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25"}}
                {"jsonrpc":"2.0","method":"notifications/initialized"}
                {"jsonrpc":"2.0","id":2,"method":"tools/list"}
                {"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"getPaymentSnapshot","arguments":{"paymentId":"2"}}}
                {"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"refundPayment"}}
                {"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"getPaymentSnapshot"}}
                {"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"getAllowedTransitions","arguments":{}}}
                """;
        var out = new StringWriter();
        var mapper = new ObjectMapper();
        new PaymentMcp(reader, "1", mapper).serve(new StringReader(requests), out);
        var replies = out.toString().lines().map(mapper::readTree).toList();
        assertThat(replies).hasSize(6);
        assertThat(replies.get(1).at("/result/tools").size()).isEqualTo(2);
        assertThat(replies.get(2).has("error")).isTrue();
        assertThat(replies.get(3).has("error")).isTrue();
        assertThat(replies.get(4).toString()).contains("NEW").doesNotContain("secret");
        assertThat(replies.get(5).toString()).contains("AUTHORIZED", "CANCELED");
        verify(reader, times(2)).execute(id);
        verifyNoMoreInteractions(reader);
    }
}
