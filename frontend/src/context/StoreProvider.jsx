import { useCallback, useEffect, useMemo, useState } from 'react'
import { cartApi, wishlistApi } from '../api'
import { TOKEN_KEY } from '../api/axiosClient'
import useAuth from '../hooks/useAuth'
import { StoreContext } from './contexts'

const EMPTY_WISHLIST = { items: [], total: 0 }

/** Holds the cart and wishlist so the navbar badges and every page stay in sync. */
export default function StoreProvider({ children }) {
  const { token, isRegistered } = useAuth()
  // Each slice remembers the token it was loaded for, so a different user never sees stale data.
  const [cartSlice, setCartSlice] = useState({ token: null, data: null })
  const [wishSlice, setWishSlice] = useState({ token: null, data: EMPTY_WISHLIST })

  useEffect(() => {
    if (!token) return undefined
    let cancelled = false
    cartApi
      .get()
      .then((data) => !cancelled && setCartSlice({ token, data }))
      .catch(() => {})
    if (isRegistered) {
      wishlistApi
        .list({ size: 100 })
        .then(
          (page) =>
            !cancelled &&
            setWishSlice({ token, data: { items: page.content, total: page.totalElements } }),
        )
        .catch(() => {})
    }
    return () => {
      cancelled = true
    }
  }, [token, isRegistered])

  const cart = token && cartSlice.token === token ? cartSlice.data : null
  const wishlist = token && isRegistered && wishSlice.token === token ? wishSlice.data : EMPTY_WISHLIST

  const applyCart = useCallback((data) => {
    setCartSlice({ token: localStorage.getItem(TOKEN_KEY), data })
    return data
  }, [])

  const addToCart = useCallback(
    (bookId, quantity = 1) => cartApi.add(bookId, quantity).then(applyCart),
    [applyCart],
  )
  const updateCartItem = useCallback(
    (itemId, quantity) => cartApi.update(itemId, quantity).then(applyCart),
    [applyCart],
  )
  const removeCartItem = useCallback((itemId) => cartApi.remove(itemId).then(applyCart), [applyCart])

  const addToWishlist = useCallback(async (bookId) => {
    const item = await wishlistApi.add(bookId)
    const current = localStorage.getItem(TOKEN_KEY)
    setWishSlice((s) => ({
      token: current,
      data: {
        items: [item, ...(s.token === current ? s.data.items : [])],
        total: (s.token === current ? s.data.total : 0) + 1,
      },
    }))
  }, [])

  const removeFromWishlist = useCallback(async (bookId) => {
    await wishlistApi.remove(bookId)
    const current = localStorage.getItem(TOKEN_KEY)
    setWishSlice((s) => {
      if (s.token !== current) return s
      const items = s.data.items.filter((i) => i.book.id !== bookId)
      return { token: current, data: { items, total: Math.max(0, s.data.total - 1) } }
    })
  }, [])

  const wishlistIds = useMemo(() => new Set(wishlist.items.map((i) => i.book.id)), [wishlist])

  const value = useMemo(
    () => ({
      cart,
      cartCount: cart?.itemCount ?? 0,
      setCart: applyCart,
      wishlistItems: wishlist.items,
      wishlistCount: wishlist.total,
      wishlistIds,
      addToCart,
      updateCartItem,
      removeCartItem,
      addToWishlist,
      removeFromWishlist,
    }),
    [
      cart,
      applyCart,
      wishlist,
      wishlistIds,
      addToCart,
      updateCartItem,
      removeCartItem,
      addToWishlist,
      removeFromWishlist,
    ],
  )

  return <StoreContext.Provider value={value}>{children}</StoreContext.Provider>
}
