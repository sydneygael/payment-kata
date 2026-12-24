import { useRef, useState, type FormEvent } from "react";
import {
  createPaymentWithTargetStatus,
  PaymentApiError,
  type PaymentDraft,
  type PaymentResponse,
  type PaymentStatus,
  type PaymentType,
} from "./api/payments";

interface ItemFields {
  id: number;
  name: string;
  price: string;
  quantity: string;
}

interface PaymentResult {
  payment: PaymentResponse;
  partial: boolean;
}

const paymentTypes: { value: PaymentType; label: string }[] = [
  { value: "CREDIT_CARD", label: "Credit card" },
  { value: "GIFT_CARD", label: "Gift card" },
  { value: "PAYPAL", label: "PayPal" },
];

const paymentStatuses: { value: PaymentStatus; label: string }[] = [
  { value: "NEW", label: "New" },
  { value: "AUTHORIZED", label: "Authorized" },
  { value: "CAPTURED", label: "Captured" },
  { value: "CANCELED", label: "Canceled" },
];

export function App() {
  const [paymentType, setPaymentType] = useState<PaymentType>("CREDIT_CARD");
  const [targetStatus, setTargetStatus] = useState<PaymentStatus>("NEW");
  const [items, setItems] = useState<ItemFields[]>([
    { id: 1, name: "", price: "", quantity: "1" },
  ]);
  const [formError, setFormError] = useState<string | null>(null);
  const [requestError, setRequestError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<PaymentResult | null>(null);
  const [copyMessage, setCopyMessage] = useState<string | null>(null);
  const nextItemId = useRef(2);

  function updateItem(id: number, field: "name" | "price" | "quantity", value: string) {
    setItems((current) => current.map((item) => item.id === id ? { ...item, [field]: value } : item));
    setFormError(null);
  }

  function addItem() {
    setItems((current) => [
      ...current,
      { id: nextItemId.current++, name: "", price: "", quantity: "1" },
    ]);
  }

  function removeItem(id: number) {
    setItems((current) => current.length > 1 ? current.filter((item) => item.id !== id) : current);
  }

  async function submitPayment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setRequestError(null);
    setResult(null);
    setCopyMessage(null);

    const validationMessage = validateItems(items);
    if (validationMessage) {
      setFormError(validationMessage);
      return;
    }

    setFormError(null);
    setSubmitting(true);
    const draft: PaymentDraft = {
      paymentType,
      items: items.map((item) => ({
        name: item.name.trim(),
        price: Number(item.price),
        quantity: Number(item.quantity),
      })),
    };

    try {
      const payment = await createPaymentWithTargetStatus(draft, targetStatus);
      setResult({ payment, partial: false });
    } catch (error) {
      if (error instanceof PaymentApiError && error.payment) {
        setResult({ payment: error.payment, partial: true });
      }
      setRequestError(
        error instanceof PaymentApiError
          ? error.message
          : "The payment could not be completed. Please try again.",
      );
    } finally {
      setSubmitting(false);
    }
  }

  async function copyPaymentId() {
    if (!result) return;

    try {
      if (!navigator.clipboard?.writeText) throw new Error("Clipboard is unavailable");
      await navigator.clipboard.writeText(result.payment.id);
      setCopyMessage("Payment ID copied.");
    } catch {
      setCopyMessage("Copy is unavailable; select the ID above to copy it.");
    }
  }

  return (
    <main className="page-shell">
      <header className="page-header">
        <p className="eyebrow">PAYMENT KATA · LOCAL WORKBENCH</p>
        <h1>Create a synthetic payment</h1>
        <p>
          Prepare sample data for read-only payment investigations. This page does not run the
          assistant or make real payments.
        </p>
      </header>

      <section className="form-card" aria-labelledby="form-title">
        <div className="section-heading">
          <div>
            <h2 id="form-title">Payment details</h2>
            <p>All item prices are in euros (€).</p>
          </div>
          <span className="local-badge">LOCAL · SYNTHETIC</span>
        </div>

        <form noValidate onSubmit={submitPayment}>
          <fieldset className="payment-fields" disabled={submitting}>
            <div className="form-grid">
              <label className="field" htmlFor="payment-type">
                <span>Payment type</span>
                <select
                  id="payment-type"
                  value={paymentType}
                  onChange={(event) => setPaymentType(event.target.value as PaymentType)}
                >
                  {paymentTypes.map((type) => (
                    <option key={type.value} value={type.value}>{type.label}</option>
                  ))}
                </select>
              </label>

              <label className="field" htmlFor="target-status">
                <span>Target status</span>
                <select
                  id="target-status"
                  value={targetStatus}
                  onChange={(event) => setTargetStatus(event.target.value as PaymentStatus)}
                >
                  {paymentStatuses.map((status) => (
                    <option key={status.value} value={status.value}>{status.label}</option>
                  ))}
                </select>
              </label>
            </div>

            <p className="helper-text">
              Every payment starts as NEW. Allowed transitions are applied in order; CAPTURED
              requires authorization first.
            </p>

            <div className="items-heading">
              <h3>Items</h3>
              <button className="secondary-button" type="button" onClick={addItem}>
                Add item
              </button>
            </div>

            <div className="item-list" aria-label="Payment items">
              {items.map((item, index) => (
                <fieldset className="item-row" key={item.id}>
                  <legend>Item {index + 1}</legend>
                  <label className="field" htmlFor={`item-${item.id}-name`}>
                    <span>Item {index + 1} name</span>
                    <input
                      id={`item-${item.id}-name`}
                      type="text"
                      autoComplete="off"
                      value={item.name}
                      onChange={(event) => updateItem(item.id, "name", event.target.value)}
                    />
                  </label>
                  <label className="field" htmlFor={`item-${item.id}-price`}>
                    <span>Item {index + 1} price</span>
                    <input
                      id={`item-${item.id}-price`}
                      type="number"
                      min="0.01"
                      step="0.01"
                      inputMode="decimal"
                      value={item.price}
                      onChange={(event) => updateItem(item.id, "price", event.target.value)}
                    />
                  </label>
                  <label className="field" htmlFor={`item-${item.id}-quantity`}>
                    <span>Item {index + 1} quantity</span>
                    <input
                      id={`item-${item.id}-quantity`}
                      type="number"
                      min="1"
                      step="1"
                      inputMode="numeric"
                      value={item.quantity}
                      onChange={(event) => updateItem(item.id, "quantity", event.target.value)}
                    />
                  </label>
                  <button
                    className="remove-button"
                    type="button"
                    aria-label={`Remove item ${index + 1}`}
                    disabled={items.length === 1}
                    onClick={() => removeItem(item.id)}
                  >
                    Remove
                  </button>
                </fieldset>
              ))}
            </div>
          </fieldset>

          {formError && <p className="error-message" role="alert">{formError}</p>}
          {requestError && <p className="error-message" role="alert">{requestError}</p>}

          <div className="form-actions">
            <button className="primary-button" type="submit" disabled={submitting}>
              {submitting ? "Creating payment…" : "Create payment"}
            </button>
            <span className="submission-status" role="status" aria-live="polite">
              {submitting ? "Creating payment…" : ""}
            </span>
          </div>
        </form>
      </section>

      {result && (
        <section
          className={`result-card${result.partial ? " result-card-partial" : ""}`}
          aria-labelledby="result-title"
          aria-live="polite"
        >
          <h2 id="result-title">
            {result.partial
              ? "Payment was created, but the target status was not reached."
              : "Payment created"}
          </h2>
          <p>Use this ID with the read-only payment investigator when available.</p>
          <dl className="payment-summary">
            <div>
              <dt>Payment ID</dt>
              <dd><code>{result.payment.id}</code></dd>
            </div>
            <div>
              <dt>Payment status</dt>
              <dd>Payment status: {result.payment.paymentStatus}</dd>
            </div>
          </dl>
          <button className="secondary-button" type="button" onClick={copyPaymentId}>
            Copy payment ID
          </button>
          {copyMessage && <p className="copy-message" role="status">{copyMessage}</p>}
        </section>
      )}
    </main>
  );
}

function validateItems(items: ItemFields[]): string | null {
  if (items.some((item) => item.name.trim() === "")) {
    return "Enter a name for every item.";
  }
  if (items.some((item) => item.price.trim() === "" || !Number.isFinite(Number(item.price)) || Number(item.price) <= 0)) {
    return "Enter a price greater than €0.00 for every item.";
  }
  if (items.some((item) => !Number.isInteger(Number(item.quantity)) || Number(item.quantity) <= 0)) {
    return "Enter a whole quantity of at least 1 for every item.";
  }
  return null;
}