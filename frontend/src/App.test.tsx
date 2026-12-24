import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { App } from "./App";
import {
  createPaymentWithTargetStatus,
  PaymentApiError,
  type PaymentResponse,
} from "./api/payments";

vi.mock("./api/payments", async (importOriginal) => {
  const actual = await importOriginal<typeof import("./api/payments")>();
  return {
    ...actual,
    createPaymentWithTargetStatus: vi.fn(),
  };
});

const createPayment = vi.mocked(createPaymentWithTargetStatus);

function payment(paymentStatus: PaymentResponse["paymentStatus"]): PaymentResponse {
  return {
    id: "payment-123",
    paymentType: "PAYPAL",
    paymentStatus,
    items: [{ name: "Notebook", price: 12.5, quantity: 2 }],
  };
}

async function fillFirstItem(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText("Item 1 name"), "Notebook");
  await user.type(screen.getByLabelText("Item 1 price"), "12.50");
  await user.clear(screen.getByLabelText("Item 1 quantity"));
  await user.type(screen.getByLabelText("Item 1 quantity"), "2");
}

describe("payment creation form", () => {
  beforeEach(() => vi.resetAllMocks());
  afterEach(cleanup);

  it("creates a synthetic payment with the selected type, target, and items", async () => {
    const user = userEvent.setup();
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "clipboard", {
      configurable: true,
      value: { writeText },
    });
    createPayment.mockResolvedValue(payment("CAPTURED"));
    render(<App />);

    await user.selectOptions(screen.getByLabelText("Payment type"), "PAYPAL");
    await user.selectOptions(screen.getByLabelText("Target status"), "CAPTURED");
    await fillFirstItem(user);
    await user.click(screen.getByRole("button", { name: "Add item" }));
    await user.type(screen.getByLabelText("Item 2 name"), "Pencil");
    await user.type(screen.getByLabelText("Item 2 price"), "1.25");

    await user.click(screen.getByRole("button", { name: "Create payment" }));

    expect(createPayment).toHaveBeenCalledWith(
      {
        paymentType: "PAYPAL",
        items: [
          { name: "Notebook", price: 12.5, quantity: 2 },
          { name: "Pencil", price: 1.25, quantity: 1 },
        ],
      },
      "CAPTURED",
    );
    expect(screen.getByRole("heading", { name: "Payment created" })).toBeTruthy();
    expect(screen.getByText("payment-123")).toBeTruthy();
    expect(screen.getByText("Payment status: CAPTURED")).toBeTruthy();
    await user.click(screen.getByRole("button", { name: "Copy payment ID" }));
    expect(writeText).toHaveBeenCalledWith("payment-123");
    expect(screen.getByText("Payment ID copied.")).toBeTruthy();
  });

  it("shows validation feedback without calling the API for an invalid item", async () => {
    const user = userEvent.setup();
    render(<App />);

    await user.click(screen.getByRole("button", { name: "Create payment" }));

    expect(screen.getByRole("alert").textContent).toContain("Enter a name for every item");
    expect(createPayment).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText("Item 1 name"), "Notebook");
    await user.type(screen.getByLabelText("Item 1 price"), "0");
    await user.click(screen.getByRole("button", { name: "Create payment" }));

    expect(screen.getByRole("alert").textContent).toContain("price greater than €0.00");
    expect(createPayment).not.toHaveBeenCalled();

    await user.clear(screen.getByLabelText("Item 1 price"));
    await user.type(screen.getByLabelText("Item 1 price"), "1.25");
    await user.clear(screen.getByLabelText("Item 1 quantity"));
    await user.type(screen.getByLabelText("Item 1 quantity"), "1.5");
    await user.click(screen.getByRole("button", { name: "Create payment" }));

    expect(screen.getByRole("alert").textContent).toContain("whole quantity of at least 1");
    expect(createPayment).not.toHaveBeenCalled();
  });

  it("does not expose unexpected error details", async () => {
    const user = userEvent.setup();
    createPayment.mockRejectedValue(new Error("internal provider detail"));
    render(<App />);
    await fillFirstItem(user);

    await user.click(screen.getByRole("button", { name: "Create payment" }));

    expect(screen.getByRole("alert").textContent).toContain("Please try again");
    expect(screen.getByRole("alert").textContent).not.toContain("internal provider detail");
  });

  it("shows the created payment and confirmed status after a transition error", async () => {
    const user = userEvent.setup();
    const failure = Object.assign(
      new PaymentApiError("Could not update the payment.", 503),
      { payment: payment("NEW") },
    );
    createPayment.mockRejectedValue(failure);
    render(<App />);
    await fillFirstItem(user);
    await user.selectOptions(screen.getByLabelText("Target status"), "CAPTURED");

    await user.click(screen.getByRole("button", { name: "Create payment" }));

    expect(screen.getByRole("alert").textContent).toContain("Could not update the payment");
    expect(screen.getByText("payment-123")).toBeTruthy();
    expect(screen.getByText("Payment status: NEW")).toBeTruthy();
    expect(screen.getByRole("heading", {
      name: "Payment was created, but the target status was not reached.",
    })).toBeTruthy();
  });
});