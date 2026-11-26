import { useCallback } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { getErrorMessage } from '../utils/format'
import useAuth from './useAuth'
import useStore from './useStore'
import useToast from './useToast'

/** Shared "add to cart" / "toggle wishlist" behaviour with toasts and login redirects. */
export default function useBookActions() {
  const { isRegistered, ensureSession } = useAuth()
  const store = useStore()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()

  const requireLogin = useCallback(() => {
    toast.info('Please log in to use your wishlist and place orders.')
    navigate('/login', { state: { from: location.pathname + location.search } })
  }, [navigate, location, toast])

  const addToCart = useCallback(
    async (book, quantity = 1) => {
      try {
        await ensureSession()
        await store.addToCart(book.id, quantity)
        toast.success(`"${book.title}" added to cart`)
        return true
      } catch (e) {
        toast.error(getErrorMessage(e))
        return false
      }
    },
    [ensureSession, store, toast],
  )

  const toggleWishlist = useCallback(
    async (book) => {
      if (!isRegistered) {
        requireLogin()
        return
      }
      try {
        if (store.wishlistIds.has(book.id)) {
          await store.removeFromWishlist(book.id)
          toast.info('Removed from wishlist')
        } else {
          await store.addToWishlist(book.id)
          toast.success('Added to wishlist')
        }
      } catch (e) {
        toast.error(getErrorMessage(e))
      }
    },
    [isRegistered, requireLogin, store, toast],
  )

  return { addToCart, toggleWishlist, isInWishlist: (id) => store.wishlistIds.has(id) }
}
