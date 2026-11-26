import { Navigate, Outlet, useLocation } from 'react-router-dom'
import useAuth from '../hooks/useAuth'

/** Wishlist, checkout and orders are registered-user features (the API rejects guests with 403). */
export default function ProtectedRoute() {
  const { isRegistered } = useAuth()
  const location = useLocation()
  if (!isRegistered) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  return <Outlet />
}
