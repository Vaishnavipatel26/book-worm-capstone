import { PAYMENT_METHODS, WALLET_PROVIDERS } from '../utils/format'
import styles from './PaymentFields.module.css'

/** Controlled payment-method picker. `value` = { method, upiId, walletProvider }. */
export default function PaymentFields({ value, onChange }) {
  const set = (changes) => onChange({ ...value, ...changes })
  return (
    <div className={styles.wrap}>
      <div className={styles.methods} role="radiogroup" aria-label="Payment method">
        {PAYMENT_METHODS.map((m) => (
          <label key={m.value} className={`${styles.method} ${value.method === m.value ? styles.selected : ''}`}>
            <input
              type="radio"
              name="paymentMethod"
              value={m.value}
              checked={value.method === m.value}
              onChange={() => set({ method: m.value })}
            />
            {m.label}
          </label>
        ))}
      </div>
      {(value.method === 'CREDIT_CARD' || value.method === 'DEBIT_CARD') && (
        <p className={styles.note}>
          Card details are never sent to our servers. Your card is tokenised securely by the payment gateway.
        </p>
      )}
      {value.method === 'UPI' && (
        <label className="field">
          <span>UPI ID</span>
          <input
            value={value.upiId}
            onChange={(e) => set({ upiId: e.target.value })}
            placeholder="name@bank"
            maxLength={130}
            autoComplete="off"
          />
        </label>
      )}
      {value.method === 'WALLET' && (
        <label className="field">
          <span>Wallet provider</span>
          <select value={value.walletProvider} onChange={(e) => set({ walletProvider: e.target.value })}>
            <option value="">Select a wallet</option>
            {WALLET_PROVIDERS.map((w) => (
              <option key={w} value={w}>
                {w}
              </option>
            ))}
          </select>
        </label>
      )}
    </div>
  )
}
