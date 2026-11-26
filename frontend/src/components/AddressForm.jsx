import { useState } from 'react'
import { userApi } from '../api'
import { getErrorMessage } from '../utils/format'
import styles from './AddressForm.module.css'

const EMPTY = {
  firstName: '',
  lastName: '',
  addressLine: '',
  email: '',
  phone: '',
  city: '',
  state: '',
  pin: '',
  country: 'India',
}

export default function AddressForm({ onCreated, onCancel }) {
  const [form, setForm] = useState(EMPTY)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const onChange = (e) => setForm((f) => ({ ...f, [e.target.name]: e.target.value }))

  const onSubmit = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      const created = await userApi.createAddress(
        Object.fromEntries(Object.entries(form).map(([k, v]) => [k, v.trim()])),
      )
      onCreated(created)
    } catch (err) {
      setError(getErrorMessage(err))
      setBusy(false)
    }
  }

  return (
    <form className={styles.form} onSubmit={onSubmit}>
      <h3>New shipping address</h3>
      {error && (
        <p className="alert alert-error" role="alert">
          {error}
        </p>
      )}
      <div className="field-row">
        <label className="field">
          <span>First name</span>
          <input name="firstName" required maxLength={100} value={form.firstName} onChange={onChange} />
        </label>
        <label className="field">
          <span>Last name</span>
          <input name="lastName" required maxLength={100} value={form.lastName} onChange={onChange} />
        </label>
      </div>
      <label className="field">
        <span>Address</span>
        <input name="addressLine" required maxLength={500} value={form.addressLine} onChange={onChange} />
      </label>
      <div className="field-row">
        <label className="field">
          <span>City</span>
          <input name="city" required maxLength={100} value={form.city} onChange={onChange} />
        </label>
        <label className="field">
          <span>State</span>
          <input name="state" required maxLength={100} value={form.state} onChange={onChange} />
        </label>
      </div>
      <div className="field-row">
        <label className="field">
          <span>PIN / postal code</span>
          <input
            name="pin"
            required
            pattern="^[A-Za-z0-9 \-]{3,20}$"
            title="3-20 letters, digits, spaces or hyphens"
            value={form.pin}
            onChange={onChange}
          />
        </label>
        <label className="field">
          <span>Country</span>
          <input name="country" maxLength={100} value={form.country} onChange={onChange} />
        </label>
      </div>
      <div className="field-row">
        <label className="field">
          <span>Email (optional)</span>
          <input name="email" type="email" maxLength={150} value={form.email} onChange={onChange} />
        </label>
        <label className="field">
          <span>Phone (optional)</span>
          <input
            name="phone"
            type="tel"
            pattern="^\+?[0-9]{10,15}$"
            title="10-15 digits, optionally starting with +"
            value={form.phone}
            onChange={onChange}
          />
        </label>
      </div>
      <div className={styles.actions}>
        <button type="submit" className="btn btn-primary" disabled={busy}>
          {busy ? 'Saving…' : 'Save address'}
        </button>
        {onCancel && (
          <button type="button" className="btn btn-outline" onClick={onCancel} disabled={busy}>
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
