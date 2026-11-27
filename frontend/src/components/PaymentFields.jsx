import { PAYMENT_METHODS } from '../utils/format'
import styles from './PaymentFields.module.css'

const HINTS = {
  CARD: 'You will enter your card details securely in the next step.',
  UPI: 'You will enter your UPI ID in the next step.',
  NET_BANKING: 'You will choose your bank in the next step.',
  COD: 'Pay in cash when your order is delivered.',
}

/** Controlled payment-method picker. `value` is one of PAYMENT_METHODS[].value. */
export default function PaymentFields({ value, onChange }) {
  return (
    <div className={styles.wrap}>
      <div className={styles.methods} role="radiogroup" aria-label="Payment method">
        {PAYMENT_METHODS.map((m) => (
          <label key={m.value} className={`${styles.method} ${value === m.value ? styles.selected : ''}`}>
            <input
              type="radio"
              name="paymentMethod"
              value={m.value}
              checked={value === m.value}
              onChange={() => onChange(m.value)}
            />
            {m.label}
          </label>
        ))}
      </div>
      <p className={styles.note}>{HINTS[value]}</p>
    </div>
  )
}
