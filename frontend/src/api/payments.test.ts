import { describe, expect, it, vi } from "vitest";
import {
  createPaymentWithTargetStatus,
  type PaymentDraft,
  type PaymentResponse,
} from "./payments";

type Fetcher = (input: RequestInfo | URL, init?: RequestInit) => Promise<Response>;

const draft: PaymentDraft = {
  paymentType: "CREDIT_CARD",
  items: [{ name: "Notebook", price: 12.5, quantity: 2 }],
};

function payment(paymentStatus: PaymentResponse["paymentStatus"]): PaymentResponse {
  return {
    id: "payment-123",
    ...draft,
    paymentStatus,
  };
}

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response;
}

function requestBody(fetcher: ReturnType<typeof vi.fn<Fetcher>>, call: number) {
  return JSON.parse(String(fetcher.mock.calls[call]?.[1]?.body));
}

describe("createPaymentWithTargetStatus", () => {
  it("creates a payment in NEW when NEW is the target", async () => {
    const fetcher = vi.fn<Fetcher>().mockResolvedValueOnce(jsonResponse(payment("NEW")));

    const result = await createPaymentWithTargetStatus(draft, "NEW", fetcher);

    expect(fetcher).toHaveBeenCalledTimes(1);
    expect(fetcher.mock.calls[0]?.[0]).toBe("/payments");
    expect(requestBody(fetcher, 0)).toEqual({ ...draft, paymentStatus: "NEW" });
    expect(result.paymentStatus).toBe("NEW");
  });

  it("creates in NEW and then authorizes when AUTHORIZED is the target", async () => {
    const fetcher = vi
      .fn<Fetcher>()
      .mockResolvedValueOnce(jsonResponse(payment("NEW")))
      .mockResolvedValueOnce(jsonResponse(payment("AUTHORIZED")));

    const result = await createPaymentWithTargetStatus(draft, "AUTHORIZED", fetcher);

    expect(fetcher).toHaveBeenCalledTimes(2);
    expect(fetcher.mock.calls[1]?.[0]).toBe("/payments/payment-123");
    expect(fetcher.mock.calls[1]?.[1]?.method).toBe("PUT");
    expect(requestBody(fetcher, 1)).toEqual({ ...draft, paymentStatus: "AUTHORIZED" });
    expect(result.paymentStatus).toBe("AUTHORIZED");
  });

  it("authorizes before capture", async () => {
    const fetcher = vi
      .fn<Fetcher>()
      .mockResolvedValueOnce(jsonResponse(payment("NEW")))
      .mockResolvedValueOnce(jsonResponse(payment("AUTHORIZED")))
      .mockResolvedValueOnce(jsonResponse(payment("CAPTURED")));

    const result = await createPaymentWithTargetStatus(draft, "CAPTURED", fetcher);

    expect(fetcher).toHaveBeenCalledTimes(3);
    expect(requestBody(fetcher, 1)).toEqual({ ...draft, paymentStatus: "AUTHORIZED" });
    expect(requestBody(fetcher, 2)).toEqual({ ...draft, paymentStatus: "CAPTURED" });
    expect(result.paymentStatus).toBe("CAPTURED");
  });

  it("cancels directly from NEW", async () => {
    const fetcher = vi
      .fn<Fetcher>()
      .mockResolvedValueOnce(jsonResponse(payment("NEW")))
      .mockResolvedValueOnce(jsonResponse(payment("CANCELED")));

    const result = await createPaymentWithTargetStatus(draft, "CANCELED", fetcher);

    expect(fetcher).toHaveBeenCalledTimes(2);
    expect(requestBody(fetcher, 1)).toEqual({ ...draft, paymentStatus: "CANCELED" });
    expect(result.paymentStatus).toBe("CANCELED");
  });

  it("stops after a failed intermediate transition", async () => {
    const fetcher = vi
      .fn<Fetcher>()
      .mockResolvedValueOnce(jsonResponse(payment("NEW")))
      .mockResolvedValueOnce(jsonResponse({ message: "internal detail" }, 503));

    await expect(createPaymentWithTargetStatus(draft, "CAPTURED", fetcher)).rejects.toThrow();

    expect(fetcher).toHaveBeenCalledTimes(2);
    expect(requestBody(fetcher, 1)).toEqual({ ...draft, paymentStatus: "AUTHORIZED" });
  });

  it("preserves the latest confirmed payment when a target transition fails", async () => {
    const fetcher = vi
      .fn<Fetcher>()
      .mockResolvedValueOnce(jsonResponse(payment("NEW")))
      .mockResolvedValueOnce(jsonResponse(payment("AUTHORIZED")))
      .mockResolvedValueOnce(jsonResponse({ message: "internal detail" }, 503));
    let failure: unknown;

    try {
      await createPaymentWithTargetStatus(draft, "CAPTURED", fetcher);
    } catch (error) {
      failure = error;
    }

    expect(failure).toMatchObject({
      status: 503,
      payment: payment("AUTHORIZED"),
    });
    expect(fetcher).toHaveBeenCalledTimes(3);
  });
});