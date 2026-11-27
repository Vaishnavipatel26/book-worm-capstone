import { useCallback, useEffect, useRef, useState } from 'react'
import { paymentsApi } from '../api'
import {
  BANKS,
  formatCardNumber,
  formatDate,
  formatPrice,
  getErrorMessage,
  paymentMethodLabel,
  validatePaymentDetails,
} from '../utils/format'
import styles from './PaymentModal.module.css'

const PROCESSING_DELAY_MS = 2000
const REDIRECT_DELAY_MS = 5000
const EMPTY_DETAILS = { cardName: '', cardNumber: '', expiry: '', cvv: '', upiId: '', bankName: '' }

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

/**
 * Simulated payment gateway. Steps: details -> processing -> receipt (or failed).
 * Calls POST /payments/initiate then POST /payments/confirm. Only the card number / UPI id / bank name is sent;
 * name, expiry and CVV never leave the browser, and nothing is kept in localStorage.
 *
 * Props: order (OrderResponse), method (PaymentMethod), onClose() (dismissed without paying),
 * onPaid(payment) (called when the receipt is dismissed or the redirect timer fires).
 */
export default function PaymentModal({ order, method, onClose, onPaid }) {
  const [stage, setStage] = useState('details')
  const [details, setDetails] = useState(EMPTY_DETAILS)
  const [error, setError] = useState('')
  const [result, setResult] = useState(null)
  const redirectTimer = useRef(null)
  const stageRef = useRef(stage)

  useEffect(() => {
    stageRef.current = stage
  }, [stage])

  useEffect(() => () => clearTimeout(redirectTimer.current), [])

  const close = useCallback(() => {
    if (stageRef.current !== 'processing') onClose()
  }, [onClose])

  useEffect(() => {
    const onKey = (e) => {
      if (e.key === 'Escape' && stageRef.current !== 'success') close()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [close])

  const set = (changes) => setDetails((d) => ({ ...d, ...changes }))

  const finish = (payment) => {
    clearTimeout(redirectTimer.current)
    onPaid(payment)
  }

  const pay = async (e) => {
    e.preventDefault()
    const problem = validatePaymentDetails(method, details)
    if (problem) {
      setError(problem)
      return
    }
    setError('')
    setStage('processing')
    try {
      const intent = await paymentsApi.initiate(order.id, method)
      const body = { transactionId: intent.transactionId }
      if (method === 'CARD') body.cardNumber = details.cardNumber.replace(/\D/g, '')
      if (method === 'UPI') body.upiId = details.upiId.trim()
      if (method === 'NET_BANKING') body.bankName = details.bankName
      // Keep the spinner visible for a moment so the simulated gateway feels real.
      const [payment] = await Promise.all([paymentsApi.confirm(body), wait(PROCESSING_DELAY_MS)])
      setDetails(EMPTY_DETAILS)
      setResult(payment)
      if (payment.status === 'SUCCESS') {
        setStage('success')
        redirectTimer.current = setTimeout(() => onPaid(payment), REDIRECT_DELAY_MS)
      } else {
        setStage('failed')
      }
    } catch (err) {
      setError(getErrorMessage(err))
      setStage('details')
    }
  }

  const retry = () => {
    setResult(null)
    setError('')
    setStage('details')
  }

  return (
    <div className={styles.overlay} onMouseDown={(e) => e.target === e.currentTarget && close()}>
      <div className={styles.modal} role="dialog" aria-modal="true" aria-labelledby="payment-title">
        {stage === 'details' && (
          <form onSubmit={pay} noValidate className={styles.body}>
            <h2 id="payment-title">Secure payment</h2>
            <dl className={styles.summary}>
              <dt>Order</dt>
              <dd>#{order.id}</dd>
              <dt>Items</dt>
              <dd>{order.items.reduce((n, i) => n + i.quantity, 0)}</dd>
              <dt>Method</dt>
              <dd>{paymentMethodLabel(method)}</dd>
              <dt className={styles.grand}>Amount payable</dt>
              <dd className={styles.grand}>{formatPrice(order.totalAmount)}</dd>
            </dl>

            {method === 'CARD' && (
              <>
                <label className="field">
                  <span>Name on card</span>
                  <input
                    value={details.cardName}
                    onChange={(e) => set({ cardName: e.target.value })}
                    autoComplete="cc-name"
                    maxLength={60}
                  />
                </label>
                <label className="field">
                  <span>Card number</span>
                  <input
                    value={details.cardNumber}
                    onChange={(e) => set({ cardNumber: formatCardNumber(e.target.value) })}
                    inputMode="numeric"
                    autoComplete="cc-number"
                    placeholder="1234 5678 9012 3456"
                    maxLength={23}
                  />
                </label>
                <div className="field-row">
                  <label className="field">
                    <span>Expiry (MM/YY)</span>
                    <input
                      value={details.expiry}
                      onChange={(e) => set({ expiry: e.target.value.replace(/[^\d/]/g, '').slice(0, 5) })}
                      inputMode="numeric"
                      autoComplete="cc-exp"
                      placeholder="08/29"
                    />
                  </label>
                  <label className="field">
                    <span>CVV</span>
                    <input
                      type="password"
                      value={details.cvv}
                      onChange={(e) => set({ cvv: e.target.value.replace(/\D/g, '').slice(0, 4) })}
                      inputMode="numeric"
                      autoComplete="cc-csc"
                      placeholder="•••"
                    />
                  </label>
                </div>
                <p className={styles.hint}>Demo gateway: a card number ending in 0000 is declined.</p>
              </>
            )}

            {method === 'UPI' && (
              <label className="field">
                <span>UPI ID</span>
                <input
                  value={details.upiId}
                  onChange={(e) => set({ upiId: e.target.value })}
                  placeholder="name@bank"
                  maxLength={130}
                  autoComplete="off"
                />
              </label>
            )}

            {method === 'NET_BANKING' && (
              <label className="field">
                <span>Select your bank</span>
                <select value={details.bankName} onChange={(e) => set({ bankName: e.target.value })}>
                  <option value="">Choose a bank</option>
                  {BANKS.map((b) => (
                    <option key={b} value={b}>
                      {b}
                    </option>
                  ))}
                </select>
              </label>
            )}

            {method === 'COD' && (
              <p className={styles.hint}>
                You will pay {formatPrice(order.totalAmount)} in cash when the order is delivered.
              </p>
            )}

            {error && (
              <p className="alert alert-error" role="alert">
                {error}
              </p>
            )}
            <div className={styles.actions}>
              <button type="button" className="btn btn-outline" onClick={close}>
                Pay later
              </button>
              <button type="submit" className="btn btn-primary">
                {method === 'COD' ? 'Confirm order' : `Pay ${formatPrice(order.totalAmount)}`}
              </button>
            </div>
          </form>
        )}

        {stage === 'processing' && (
          <div className={`${styles.body} ${styles.center}`} role="status" aria-live="polite">
            <span className={`spinner ${styles.bigSpinner}`} aria-hidden="true" />
            <h2 id="payment-title">Processing Payment...</h2>
            <p className={styles.hint}>Please do not close or refresh this page.</p>
          </div>
        )}

        {stage === 'success' && result && (
          <div className={`${styles.body} ${styles.center}`}>
            <span className={`${styles.badge} ${styles.badgeOk}`} aria-hidden="true">
              ✓
            </span>
            <h2 id="payment-title">{result.paymentMethod === 'COD' ? 'Order confirmed' : 'Payment successful'}</h2>
            <dl className={`${styles.summary} ${styles.receipt}`}>
              <dt>Transaction ID</dt>
              <dd className={styles.mono}>{result.transactionId}</dd>
              <dt>Order</dt>
              <dd>#{result.orderId}</dd>
              <dt>Method</dt>
              <dd>{paymentMethodLabel(result.paymentMethod)}</dd>
              <dt>Amount</dt>
              <dd>{formatPrice(result.amount)}</dd>
              <dt>Date</dt>
              <dd>{formatDate(result.createdAt)}</dd>
              <dt>Payment status</dt>
              <dd>
                <span className={`${styles.pill} ${styles.pillOk}`}>{result.orderPaymentStatus}</span>
              </dd>
            </dl>
            <p className={styles.hint}>Redirecting to your orders…</p>
            <button type="button" className="btn btn-primary" onClick={() => finish(result)}>
              View my orders
            </button>
          </div>
        )}

        {stage === 'failed' && result && (
          <div className={`${styles.body} ${styles.center}`}>
            <span className={`${styles.badge} ${styles.badgeFail}`} aria-hidden="true">
              ✕
            </span>
            <h2 id="payment-title">Payment failed</h2>
            <p className="alert alert-error" role="alert">
              {result.failureReason || 'Your payment could not be completed.'}
            </p>
            <p className={styles.hint}>
              Reference {result.transactionId}. You have not been charged. Try again with another method or card.
            </p>
            <div className={styles.actions}>
              <button type="button" className="btn btn-outline" onClick={close}>
                Pay later
              </button>
              <button type="button" className="btn btn-primary" onClick={retry}>
                Try again
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
