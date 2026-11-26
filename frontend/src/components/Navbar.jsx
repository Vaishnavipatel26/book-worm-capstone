import { useState } from 'react'
import { Link, NavLink, useNavigate } from 'react-router-dom'
import useAuth from '../hooks/useAuth'
import useStore from '../hooks/useStore'
import styles from './Navbar.module.css'

function Badge({ count }) {
  if (!count) return null
  return (
    <span className={styles.badge} aria-label={`${count} items`}>
      {count > 99 ? '99+' : count}
    </span>
  )
}

export default function Navbar() {
  const { user, isRegistered, logout } = useAuth()
  const { cartCount, wishlistCount } = useStore()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)

  const close = () => setOpen(false)
  const handleLogout = () => {
    logout()
    close()
    navigate('/')
  }
  const linkClass = ({ isActive }) => `${styles.link} ${isActive ? styles.active : ''}`

  return (
    <header className={styles.header}>
      <nav className={styles.nav} aria-label="Main">
        <Link to="/" className={styles.brand} onClick={close}>
          Bookworm
        </Link>
        <button
          type="button"
          className={styles.toggle}
          aria-expanded={open}
          aria-label="Toggle menu"
          onClick={() => setOpen((o) => !o)}
        >
          ☰
        </button>
        <div className={`${styles.links} ${open ? styles.open : ''}`}>
          <NavLink to="/" end className={linkClass} onClick={close}>
            Books
          </NavLink>
          {isRegistered && (
            <NavLink to="/orders" className={linkClass} onClick={close}>
              Orders
            </NavLink>
          )}
          <NavLink to="/wishlist" className={linkClass} onClick={close}>
            Wishlist <Badge count={wishlistCount} />
          </NavLink>
          <NavLink to="/cart" className={linkClass} onClick={close}>
            Cart <Badge count={cartCount} />
          </NavLink>
          <span className={styles.spacer} />
          {isRegistered ? (
            <>
              <span className={styles.user}>Hi, {user.firstName}</span>
              <button type="button" className="btn btn-outline" onClick={handleLogout}>
                Logout
              </button>
            </>
          ) : (
            <>
              <NavLink to="/login" className={linkClass} onClick={close}>
                Login
              </NavLink>
              <Link to="/register" className="btn btn-primary" onClick={close}>
                Register
              </Link>
            </>
          )}
        </div>
      </nav>
    </header>
  )
}
