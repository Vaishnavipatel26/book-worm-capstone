import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import useAuth from '../hooks/useAuth'
import { getErrorMessage } from '../utils/format'
import styles from './AuthPage.module.css'

export default function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({
    firstName: '',
    lastName: '',
    email: '',
    phone: '',
    password: '',
  })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const onChange = (e) => setForm((f) => ({ ...f, [e.target.name]: e.target.value }))

  const onSubmit = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      await register({
        firstName: form.firstName.trim(),
        lastName: form.lastName.trim(),
        email: form.email.trim(),
        phone: form.phone.trim(),
        password: form.password,
      })
      navigate('/', { replace: true })
    } catch (err) {
      setError(getErrorMessage(err))
      setBusy(false)
    }
  }

  return (
    <div className={styles.wrap}>
      <form className={styles.card} onSubmit={onSubmit}>
        <h1>Create your account</h1>
        {error && (
          <p className="alert alert-error" role="alert">
            {error}
          </p>
        )}
        <div className="field-row">
          <label className="field">
            <span>First name</span>
            <input name="firstName" required maxLength={100} autoComplete="given-name" value={form.firstName} onChange={onChange} />
          </label>
          <label className="field">
            <span>Last name</span>
            <input name="lastName" required maxLength={100} autoComplete="family-name" value={form.lastName} onChange={onChange} />
          </label>
        </div>
        <label className="field">
          <span>Email</span>
          <input name="email" type="email" required maxLength={150} autoComplete="email" value={form.email} onChange={onChange} />
        </label>
        <label className="field">
          <span>Phone (optional)</span>
          <input
            name="phone"
            type="tel"
            pattern="^\+?[0-9]{10,15}$"
            title="10-15 digits, optionally starting with +"
            autoComplete="tel"
            value={form.phone}
            onChange={onChange}
          />
        </label>
        <label className="field">
          <span>Password (12–72 characters)</span>
          <input
            name="password"
            type="password"
            required
            minLength={12}
            maxLength={72}
            autoComplete="new-password"
            value={form.password}
            onChange={onChange}
          />
        </label>
        <button type="submit" className="btn btn-primary btn-block" disabled={busy}>
          {busy ? 'Creating account…' : 'Register'}
        </button>
        <p className={styles.switch}>
          Already have an account? <Link to="/login">Login</Link>
        </p>
      </form>
    </div>
  )
}
