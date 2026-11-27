import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ordersApi } from '../api'
import { EmptyState, ErrorMessage, Spinner } from '../components/Feedback'
import PaymentFields from '../components/PaymentFields'
import PaymentModal from '../components/PaymentModal'
import useApi from '../hooks/useApi'
import useStore from '../hooks/useStore'
import useToast from '../hooks/useToast'
import {
  ORDER_STATUSES,
  ORDER_STEPS,
  formatDate,
  formatPrice,
  getErrorMessage,
  paymentMethodLabel,
} from '../utils/format'
import styles from './OrdersPage.module.css'

function StatusTracker({ status }) {
  if (status === 'CANCELLED') {
    return <p className={styles.cancelled}>This order was cancelled.</p>
  }
  const current = ORDER_STEPS.indexOf(status)
  return (
    <ol className={styles.tracker} aria-label={`Order status: ${status}`}>
      {ORDER_STEPS.map((step, i) => (
        <li key={step} className={i <= current ? styles.done : ''} aria-current={i === current ? 'step' : undefined}>
          <span className={styles.dot} />
          {step.charAt(0) + step.slice(1).toLowerCase()}
        </li>
      ))}
    </ol>
  )
}

const PAYMENT_BADGE = { PENDING: styles.payPending, PAID: styles.payPaid, REFUNDED: styles.payRefunded }

function PaymentBadge({ status }) {
  return <span className={`${styles.payBadge} ${PAYMENT_BADGE[status] ?? ''}`}>{status}</span>
}

function PayNow({ order, onPaid }) {
  const toast = useToast()
  const [method, setMethod] = useState('CARD')
  const [open, setOpen] = useState(false)

  return (
    <div className={styles.payNow}>
      <h4>Payment pending</h4>
      <PaymentFields value={method} onChange={setMethod} />
      <button type="button" className="btn btn-primary" onClick={() => setOpen(true)}>
        {`Pay ${formatPrice(order.totalAmount)}`}
      </button>
      {open && (
        <PaymentModal
          order={order}
          method={method}
          onClose={() => setOpen(false)}
          onPaid={() => {
            setOpen(false)
            toast.success(`Payment received for order #${order.id}`)
            onPaid()
          }}
        />
      )}
    </div>
  )
}

function OrderCard({ order, onChanged }) {
  const toast = useToast()
  const { setCart } = useStore()
  const [busy, setBusy] = useState(false)

  const cancel = async () => {
    if (!window.confirm(`Cancel order #${order.id}?`)) return
    setBusy(true)
    try {
      await ordersApi.cancel(order.id)
      toast.success(`Order #${order.id} cancelled`)
      onChanged()
    } catch (e) {
      toast.error(getErrorMessage(e))
      setBusy(false)
    }
  }

  const reorder = async () => {
    setBusy(true)
    try {
      const result = await ordersApi.reorder(order.id)
      setCart(result.cart)
      toast.success(
        result.skippedItems > 0
          ? `Added to cart (${result.skippedItems} unavailable item(s) skipped)`
          : 'Books added to your cart',
      )
    } catch (e) {
      toast.error(getErrorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const unpaid = order.paymentStatus === 'PENDING' && order.status !== 'CANCELLED'

  return (
    <li className={styles.order}>
      <header className={styles.head}>
        <div>
          <strong>Order #{order.id}</strong>
          <span className={styles.muted}> · {formatDate(order.createdAt)}</span>
        </div>
        <div className={styles.badges}>
          <span className={`${styles.status} ${styles[order.status]}`}>{order.status}</span>
          <PaymentBadge status={order.paymentStatus} />
        </div>
      </header>

      <StatusTracker status={order.status} />

      <ul className={styles.items}>
        {order.items.map((item, i) => (
          <li key={`${item.bookId}-${i}`}>
            {item.bookId ? <Link to={`/books/${item.bookId}`}>{item.title}</Link> : item.title}
            <span className={styles.muted}>
              {' '}
              × {item.quantity} · {formatPrice(item.lineTotal)}
            </span>
          </li>
        ))}
      </ul>

      <dl className={styles.totals}>
        <dt>Subtotal</dt>
        <dd>{formatPrice(order.subtotal)}</dd>
        {Number(order.discountAmount) > 0 && (
          <>
            <dt>Discount</dt>
            <dd>−{formatPrice(order.discountAmount)}</dd>
          </>
        )}
        <dt>Tax</dt>
        <dd>{formatPrice(order.tax)}</dd>
        <dt>Delivery</dt>
        <dd>{Number(order.deliveryCharges) > 0 ? formatPrice(order.deliveryCharges) : 'Free'}</dd>
        <dt className={styles.grand}>Total</dt>
        <dd className={styles.grand}>{formatPrice(order.totalAmount)}</dd>
      </dl>

      {order.address && (
        <p className={styles.muted}>
          Ship to: {order.address.firstName} {order.address.lastName}, {order.address.addressLine},{' '}
          {order.address.city}, {order.address.state} {order.address.pin}
        </p>
      )}
      <p className={styles.muted}>
        Payment: <PaymentBadge status={order.paymentStatus} />
        {order.payment && (
          <>
            {' '}
            · {paymentMethodLabel(order.payment.paymentMethod)}
            {' · Transaction ID '}
            <span className={styles.mono}>{order.payment.transactionId}</span>
            {order.payment.status === 'FAILED' && ' (last attempt failed)'}
          </>
        )}
      </p>

      {unpaid && <PayNow order={order} onPaid={onChanged} />}

      <div className={styles.actions}>
        <button type="button" className="btn btn-outline" disabled={busy} onClick={reorder}>
          Buy it again
        </button>
        {order.cancellable && (
          <button type="button" className="btn btn-outline btn-danger" disabled={busy} onClick={cancel}>
            Cancel order
          </button>
        )}
        {order.cancellable && order.cancellableUntil && (
          <span className={styles.muted}>Cancellable until {formatDate(order.cancellableUntil)}</span>
        )}
      </div>
    </li>
  )
}

export default function OrdersPage() {
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const orders = useApi(() => ordersApi.list({ status, page, size: 10 }), `orders-${status}-${page}`)

  const result = orders.data

  return (
    <div>
      <div className={styles.titleRow}>
        <h1>My orders</h1>
        <label className="field field-inline">
          <span>Status</span>
          <select
            value={status}
            onChange={(e) => {
              setStatus(e.target.value)
              setPage(0)
            }}
          >
            <option value="">All</option>
            {ORDER_STATUSES.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </label>
      </div>

      {orders.loading && <Spinner label="Loading orders…" />}
      {orders.error && <ErrorMessage message={getErrorMessage(orders.error)} onRetry={orders.reload} />}
      {!orders.loading && result && result.content.length === 0 && (
        <EmptyState title="No orders yet">
          <p>
            <Link to="/">Start shopping</Link>
          </p>
        </EmptyState>
      )}
      {!orders.loading && result && result.content.length > 0 && (
        <>
          <ul className={styles.list}>
            {result.content.map((o) => (
              <OrderCard key={o.id} order={o} onChanged={orders.reload} />
            ))}
          </ul>
          {result.totalPages > 1 && (
            <nav className={styles.pager} aria-label="Pagination">
              <button type="button" className="btn btn-outline" disabled={page === 0} onClick={() => setPage(page - 1)}>
                ← Previous
              </button>
              <span>
                Page {result.page + 1} of {result.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-outline"
                disabled={page + 1 >= result.totalPages}
                onClick={() => setPage(page + 1)}
              >
                Next →
              </button>
            </nav>
          )}
        </>
      )}
    </div>
  )
}
