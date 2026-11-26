import { Link, useNavigate } from 'react-router-dom'
import BookCover from '../components/BookCover'
import { EmptyState } from '../components/Feedback'
import useAuth from '../hooks/useAuth'
import useStore from '../hooks/useStore'
import useToast from '../hooks/useToast'
import { MAX_QUANTITY, formatPrice, getErrorMessage } from '../utils/format'
import styles from './CartPage.module.css'

export default function CartPage() {
  const { cart, updateCartItem, removeCartItem } = useStore()
  const { isRegistered } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()

  const run = async (action) => {
    try {
      await action()
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  if (!cart || cart.items.length === 0) {
    return (
      <EmptyState title="Your cart is empty">
        <p>
          <Link to="/">Find something to read</Link>
        </p>
      </EmptyState>
    )
  }

  const checkout = () => {
    if (isRegistered) navigate('/checkout')
    else navigate('/login', { state: { from: '/checkout' } })
  }

  return (
    <div>
      <h1>Shopping cart</h1>
      <div className={styles.layout}>
        <ul className={styles.list}>
          {cart.items.map((item) => (
            <li key={item.id} className={styles.row}>
              <Link to={`/books/${item.book.id}`} className={styles.cover}>
                <BookCover book={item.book} />
              </Link>
              <div className={styles.info}>
                <h3>
                  <Link to={`/books/${item.book.id}`}>{item.book.title}</Link>
                </h3>
                <p className={styles.muted}>{item.book.author?.name}</p>
                <p className={styles.muted}>{formatPrice(item.unitPrice)} each</p>
                <div className={styles.controls}>
                  <label className="field field-inline">
                    <span>Qty</span>
                    <select
                      value={item.quantity}
                      onChange={(e) => run(() => updateCartItem(item.id, Number(e.target.value)))}
                    >
                      {Array.from({ length: MAX_QUANTITY }, (_, i) => i + 1).map((n) => (
                        <option key={n} value={n}>
                          {n}
                        </option>
                      ))}
                    </select>
                  </label>
                  <button type="button" className="btn btn-link" onClick={() => run(() => removeCartItem(item.id))}>
                    Remove
                  </button>
                </div>
              </div>
              <strong className={styles.line}>{formatPrice(item.lineTotal)}</strong>
            </li>
          ))}
        </ul>

        <aside className={styles.summary}>
          <h2>Order summary</h2>
          <div className={styles.sumRow}>
            <span>Items ({cart.itemCount})</span>
            <span>{formatPrice(cart.subtotal)}</span>
          </div>
          <p className={styles.muted}>Tax and delivery are calculated at checkout.</p>
          <div className={`${styles.sumRow} ${styles.total}`}>
            <span>Subtotal</span>
            <span>{formatPrice(cart.subtotal)}</span>
          </div>
          <button type="button" className="btn btn-primary btn-block" onClick={checkout}>
            {isRegistered ? 'Proceed to Checkout' : 'Log in to Checkout'}
          </button>
        </aside>
      </div>
    </div>
  )
}
