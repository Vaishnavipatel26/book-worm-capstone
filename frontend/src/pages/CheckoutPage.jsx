import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ordersApi, userApi } from '../api'
import AddressForm from '../components/AddressForm'
import { EmptyState, ErrorMessage, Spinner } from '../components/Feedback'
import PaymentFields from '../components/PaymentFields'
import PaymentModal from '../components/PaymentModal'
import useApi from '../hooks/useApi'
import useStore from '../hooks/useStore'
import useToast from '../hooks/useToast'
import { formatPrice, getErrorMessage } from '../utils/format'
import styles from './CheckoutPage.module.css'

export default function CheckoutPage() {
  const { cart, setCart } = useStore()
  const toast = useToast()
  const navigate = useNavigate()
  const addresses = useApi(() => userApi.addresses(), 'addresses')

  const [chosenId, setChosenId] = useState(null)
  const [adding, setAdding] = useState(false)
  const [method, setMethod] = useState('CARD')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  // The order that was placed and is waiting for payment in the modal.
  const [placed, setPlaced] = useState(null)

  if (addresses.loading) return <Spinner label="Loading checkout…" />
  if (addresses.error) {
    return <ErrorMessage message={getErrorMessage(addresses.error)} onRetry={addresses.reload} />
  }
  if (!placed && (!cart || cart.items.length === 0)) {
    return (
      <EmptyState title="Your cart is empty">
        <p>
          <Link to="/">Add some books</Link> before checking out.
        </p>
      </EmptyState>
    )
  }

  const list = addresses.data
  const addressId = chosenId ?? list[0]?.id ?? null
  const showForm = adding || list.length === 0

  const placeOrder = async () => {
    setError('')
    setBusy(true)
    try {
      const order = await ordersApi.create({ addressId })
      // The order exists and the cart is now empty on the server; payment happens in the modal.
      setCart({ items: [], itemCount: 0, subtotal: 0 })
      setPlaced(order)
    } catch (e) {
      setError(getErrorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const goToOrders = () => navigate('/orders', { replace: true })

  const paymentModal = placed && (
    <PaymentModal
      order={placed}
      method={method}
      onClose={() => {
        toast.error(`Order #${placed.id} is placed but unpaid. You can pay from your orders.`)
        goToOrders()
      }}
      onPaid={(result) => {
        toast.success(
          result.paymentMethod === 'COD'
            ? `Order #${placed.id} confirmed – pay on delivery`
            : `Payment received for order #${placed.id}`,
        )
        goToOrders()
      }}
    />
  )

  return (
    <div>
      <h1>Checkout</h1>
      <div className={styles.layout}>
        <div className={styles.steps}>
          <section className={styles.panel}>
            <h2>1. Shipping address</h2>
            {list.length > 0 && (
              <ul className={styles.addresses} role="radiogroup" aria-label="Shipping address">
                {list.map((a) => (
                  <li key={a.id}>
                    <label className={`${styles.address} ${a.id === addressId ? styles.selected : ''}`}>
                      <input
                        type="radio"
                        name="address"
                        checked={a.id === addressId}
                        onChange={() => setChosenId(a.id)}
                      />
                      <span>
                        <strong>
                          {a.firstName} {a.lastName}
                        </strong>
                        <br />
                        {a.addressLine}, {a.city}, {a.state} {a.pin}
                        {a.country ? `, ${a.country}` : ''}
                        {a.phone && (
                          <>
                            <br />
                            {a.phone}
                          </>
                        )}
                      </span>
                    </label>
                  </li>
                ))}
              </ul>
            )}
            {showForm ? (
              <AddressForm
                onCreated={(a) => {
                  setChosenId(a.id)
                  setAdding(false)
                  addresses.setData((prev) => [...(prev ?? []), a])
                }}
                onCancel={list.length > 0 ? () => setAdding(false) : undefined}
              />
            ) : (
              <button type="button" className="btn btn-outline" onClick={() => setAdding(true)}>
                + Add a new address
              </button>
            )}
          </section>

          <section className={styles.panel}>
            <h2>2. Payment method</h2>
            <PaymentFields value={method} onChange={setMethod} />
          </section>
        </div>

        <aside className={styles.summary}>
          <h2>Order summary</h2>
          {cart?.items?.length > 0 && (
            <>
              <ul className={styles.items}>
                {cart.items.map((i) => (
                  <li key={i.id}>
                    <span>
                      {i.book.title} × {i.quantity}
                    </span>
                    <span>{formatPrice(i.lineTotal)}</span>
                  </li>
                ))}
              </ul>
              <div className={styles.total}>
                <span>Subtotal</span>
                <span>{formatPrice(cart.subtotal)}</span>
              </div>
            </>
          )}
          <p className={styles.note}>Tax and delivery charges are added when the order is placed.</p>
          {error && (
            <p className="alert alert-error" role="alert">
              {error}
            </p>
          )}
          <button
            type="button"
            className="btn btn-primary btn-block"
            disabled={busy || !addressId || Boolean(placed)}
            onClick={placeOrder}
          >
            {busy ? 'Placing order…' : 'Place order & pay'}
          </button>
        </aside>
      </div>
      {paymentModal}
    </div>
  )
}
