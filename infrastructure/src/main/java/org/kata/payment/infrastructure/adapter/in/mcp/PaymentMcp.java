package org.kata.payment.infrastructure.adapter.in.mcp;

import org.kata.payment.domain.model.PaymentId;
import org.kata.payment.domain.usecase.ReadPayment;
import org.kata.payment.domain.usecase.investigation.InvestigationRequest;
import org.kata.payment.domain.usecase.investigation.PaymentSnapshot;
import org.kata.payment.domain.usecase.investigation.TransitionPolicy;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.List;
import java.util.Map;

/** One stdio connection, one operator-selected payment. */
public final class PaymentMcp {
    private static final List<String> TOOLS = List.of("getPaymentSnapshot", "getAllowedTransitions");
    private final ReadPayment reader;
    private final PaymentId scope;
    private final ObjectMapper json;
    private boolean initialized;
    private boolean ready;
    private int remaining = 20;

    public PaymentMcp(ReadPayment reader, String paymentId, ObjectMapper json) {
        this.reader = reader;
        this.scope = new PaymentId(new InvestigationRequest(paymentId, "Read snapshot").paymentId());
        this.json = json;
    }

    public void serve(Reader input, Writer output) throws IOException {
        var in = new BufferedReader(input);
        var line = new StringBuilder();
        for (int c; (c = in.read()) != -1;) {
            if (c != '\n') {
                if (line.length() >= 16384) {
                    return;
                }
                line.append((char) c);
                continue;
            }
            Object response;
            try {
                response = dispatch(json.readTree(line.toString()));
            } catch (tools.jackson.core.JacksonException e) {
                response = error(json.nullNode(), -32700, "Parse error");
            }
            line.setLength(0);
            if (response != null) {
                output.write(json.writeValueAsString(response) + "\n");
                output.flush();
            }
        }
    }

    private Object dispatch(JsonNode request) {
        var id = request.path("id");
        var method = request.path("method").asString("");
        if (!"2.0".equals(request.path("jsonrpc").asString("")) || method.isEmpty()
                || (!id.isMissingNode() && !id.isString() && !id.isIntegralNumber())) {
            return error(json.nullNode(), -32600, "Invalid request");
        }
        if (id.isMissingNode()) {
            if (initialized && method.equals("notifications/initialized")) {
                ready = true;
            }
            return null;
        }
        if (method.equals("ping")) {
            return result(id, Map.of());
        }
        if (!initialized && method.equals("initialize")) {
            initialized = true;
            return result(id, Map.of("protocolVersion", "2025-11-25",
                    "capabilities", Map.of("tools", Map.of()),
                    "serverInfo", Map.of("name", "payment-investigator", "version", "1.0")));
        }
        if (!ready) {
            return error(id, -32600, "Initialization required");
        }
        return switch (method) {
            case "tools/list" -> result(id, Map.of("tools", TOOLS.stream().map(name -> Map.of(
                    "name", name, "annotations", Map.of("readOnlyHint", true),
                    "inputSchema", Map.of("type", "object", "properties", Map.of(),
                            "additionalProperties", false))).toList()));
            case "tools/call" -> call(id, request.path("params"));
            default -> error(id, -32601, "Method not found");
        };
    }

    private Object call(JsonNode id, JsonNode params) {
        var args = params.path("arguments");
        var name = params.path("name").asString("");
        if (!TOOLS.contains(name) || (!args.isMissingNode() && (!args.isObject() || !args.isEmpty()))) {
            return error(id, -32602, "Invalid tool or arguments");
        }
        if (remaining == 0) {
            return error(id, -32000, "Tool limit reached");
        }
        remaining--;
        try {
            var snapshot = PaymentSnapshot.from(reader.execute(scope));
            Object data = name.equals("getPaymentSnapshot") ? snapshot : TransitionPolicy.allowedFrom(snapshot.status());
            return result(id, Map.of("content", List.of(Map.of("type", "text", "text", json.writeValueAsString(data)))));
        } catch (RuntimeException e) {
            return result(id, Map.of("isError", true, "content",
                    List.of(Map.of("type", "text", "text", "Payment unavailable"))));
        }
    }

    private static Object result(JsonNode id, Object value) {
        return Map.of("jsonrpc", "2.0", "id", id, "result", value);
    }

    private static Object error(JsonNode id, int code, String message) {
        return Map.of("jsonrpc", "2.0", "id", id, "error", Map.of("code", code, "message", message));
    }
}
