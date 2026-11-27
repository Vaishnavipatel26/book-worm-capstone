import client from './axiosClient'

const data = (response) => response.data

/** Drops empty values so optional @Pattern/@Size fields are omitted rather than sent as "". */
export function clean(obj) {
  return Object.fromEntries(
    Object.entries(obj).filter(([, v]) => v !== undefined && v !== null && v !== ''),
  )
}

// /api/auth
export const authApi = {
  login: (body) => client.post('/auth/login', body).then(data),
  register: (body) => client.post('/auth/register', clean(body)).then(data),
  guest: () => client.post('/auth/guest').then(data),
}

// /api/books, /api/categories, /api/authors
export const booksApi = {
  search: (params) => client.get('/books', { params: clean(params) }).then(data),
  get: (id) => client.get(`/books/${id}`).then(data),
  related: (id, limit = 6) => client.get(`/books/${id}/related`, { params: { limit } }).then(data),
  categories: () => client.get('/categories').then(data),
  authors: (q, size = 20) => client.get('/authors', { params: clean({ q, size }) }).then(data),
}

// /api/books/{bookId}/reviews
export const reviewsApi = {
  list: (bookId, params) => client.get(`/books/${bookId}/reviews`, { params }).then(data),
  submit: (bookId, body) => client.post(`/books/${bookId}/reviews`, clean(body)).then(data),
}

// /api/cart
export const cartApi = {
  get: () => client.get('/cart').then(data),
  add: (bookId, quantity = 1) => client.post('/cart/items', { bookId, quantity }).then(data),
  update: (itemId, quantity) => client.patch(`/cart/items/${itemId}`, { quantity }).then(data),
  remove: (itemId) => client.delete(`/cart/items/${itemId}`).then(data),
}

// /api/wishlist
export const wishlistApi = {
  list: (params) => client.get('/wishlist', { params }).then(data),
  add: (bookId) => client.post('/wishlist', { bookId }).then(data),
  remove: (bookId) => client.delete(`/wishlist/${bookId}`).then(data),
}

// /api/users/me
export const userApi = {
  giftPoints: () => client.get('/users/me/gift-points').then(data),
  addresses: () => client.get('/users/me/addresses').then(data),
  createAddress: (body) => client.post('/users/me/addresses', clean(body)).then(data),
  deleteAddress: (id) => client.delete(`/users/me/addresses/${id}`).then(data),
}

// /api/orders
export const ordersApi = {
  create: (body) => client.post('/orders', clean(body)).then(data),
  list: (params) => client.get('/orders', { params: clean(params) }).then(data),
  get: (id) => client.get(`/orders/${id}`).then(data),
  cancel: (id) => client.post(`/orders/${id}/cancel`).then(data),
  reorder: (id) => client.post(`/orders/${id}/reorder`).then(data),
}

// /api/payments
export const paymentsApi = {
  initiate: (orderId, paymentMethod) => client.post('/payments/initiate', { orderId, paymentMethod }).then(data),
  confirm: (body) => client.post('/payments/confirm', clean(body)).then(data),
}
