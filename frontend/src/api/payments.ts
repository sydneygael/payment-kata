export type PaymentType = "CREDIT_CARD" | "GIFT_CARD" | "PAYPAL";

export type PaymentStatus = "NEW" | "AUTHORIZED" | "CAPTURED" | "CANCELED";

export interface PaymentItem {
  name: string;
  price: number;
  quantity: number;
}

export interface PaymentDraft {
  paymentType: PaymentType;
  items: PaymentItem[];
}

export interface PaymentResponse extends PaymentDraft {
  id: string;
  paymentStatus: PaymentStatus;
}

interface PaymentRequest extends PaymentDraft {
  paymentStatus: PaymentStatus;
}

type Fetcher = (input: RequestInfo | URL, init?: RequestInit) => Promise<Response>;

const transitions: Record<PaymentStatus, readonly PaymentStatus[]> = {
  NEW: [],
  AUTHORIZED: ["AUTHORIZED"],
  CAPTURED: ["AUTHORIZED", "CAPTURED"],
  CANCELED: ["CANCELED"],
};

export class PaymentApiError extends Error {
  constructor(
    message: string,
    readonly status?: number,
    readonly payment?: PaymentResponse,
  ) {
    super(message);
    this.name = "PaymentApiError";
  }
}

export async function createPaymentWithTargetStatus(
  draft: PaymentDraft,
  targetStatus: PaymentStatus,
  fetcher: Fetcher = fetch,
): Promise<PaymentResponse> {
  let payment = await requestPayment(
    fetcher,
    "/payments",
    "POST",
    { ...draft, paymentStatus: "NEW" },
  );

  for (const paymentStatus of transitions[targetStatus]) {
    try {
      payment = await requestPayment(
        fetcher,
        `/payments/${encodeURIComponent(payment.id)}`,
        "PUT",
        {
          paymentType: payment.paymentType,
          paymentStatus,
          items: payment.items,
        },
      );
    } catch (error) {
      if (error instanceof PaymentApiError) {
        throw new PaymentApiError(error.message, error.status, payment);
      }
      throw error;
    }
  }

  return payment;
}

async function requestPayment(
  fetcher: Fetcher,
  url: string,
  method: "POST" | "PUT",
  body: PaymentRequest,
): Promise<PaymentResponse> {
  let response: Response;
  try {
    response = await fetcher(url, {
      method,
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  } catch {
    throw new PaymentApiError("The payment service could not be reached.");
  }

  if (!response.ok) {
    const message = method === "POST" ? "Could not create the payment." : "Could not update the payment.";
    throw new PaymentApiError(message, response.status);
  }

  let result: unknown;
  try {
    result = await response.json();
  } catch {
    throw new PaymentApiError("The payment service returned an invalid response.", response.status);
  }

  if (!isPaymentResponse(result) || result.paymentStatus !== body.paymentStatus) {
    throw new PaymentApiError("The payment service returned an invalid response.", response.status);
  }

  return result;
}

function isPaymentResponse(value: unknown): value is PaymentResponse {
  if (typeof value !== "object" || value === null) return false;

  const payment = value as Record<string, unknown>;
  return typeof payment.id === "string"
    && payment.id.length > 0
    && isPaymentType(payment.paymentType)
    && isPaymentStatus(payment.paymentStatus)
    && Array.isArray(payment.items)
    && payment.items.every(isPaymentItem);
}

function isPaymentType(value: unknown): value is PaymentType {
  return value === "CREDIT_CARD" || value === "GIFT_CARD" || value === "PAYPAL";
}

function isPaymentStatus(value: unknown): value is PaymentStatus {
  return value === "NEW" || value === "AUTHORIZED" || value === "CAPTURED" || value === "CANCELED";
}

function isPaymentItem(value: unknown): value is PaymentItem {
  if (typeof value !== "object" || value === null) return false;

  const item = value as Record<string, unknown>;
  return typeof item.name === "string"
    && typeof item.price === "number"
    && Number.isFinite(item.price)
    && Number.isInteger(item.quantity)
    && Number(item.quantity) > 0;
}