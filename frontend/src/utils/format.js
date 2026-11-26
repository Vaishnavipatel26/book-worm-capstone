const priceFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
})

export function formatPrice(value) {
  return priceFormatter.format(Number(value ?? 0))
}

export function formatDate(value) {
  if (!value) return ''
  return new Date(value).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })
}

/** Turns an Axios error carrying the backend ApiError body into a readable message. */
export function getErrorMessage(error) {
  const body = error?.response?.data
  if (body?.details?.length) {
    return body.details.map((d) => `${d.field}: ${d.issue}`).join('; ')
  }
  if (body?.message) return body.message
  if (error?.code === 'ERR_NETWORK') return 'Cannot reach the server. Is the backend running on port 8081?'
  return 'Something went wrong. Please try again.'
}

export function getErrorCode(error) {
  return error?.response?.data?.code
}

export const ORDER_STEPS = ['CONFIRMED', 'SHIPPED', 'DELIVERED']
export const ORDER_STATUSES = ['CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED']
export const SORT_OPTIONS = [
  { value: 'relevance', label: 'Relevance' },
  { value: 'price_asc', label: 'Price: low to high' },
  { value: 'price_desc', label: 'Price: high to low' },
  { value: 'rating', label: 'Top rated' },
]
export const PAYMENT_METHODS = [
  { value: 'CREDIT_CARD', label: 'Credit card' },
  { value: 'DEBIT_CARD', label: 'Debit card' },
  { value: 'UPI', label: 'UPI' },
  { value: 'WALLET', label: 'Wallet' },
]
export const WALLET_PROVIDERS = ['Paytm', 'PhonePe', 'Amazon Pay', 'Google Pay']
export const UPI_REGEX = /^[A-Za-z0-9._-]{2,64}@[A-Za-z]{2,64}$/
export const MAX_QUANTITY = 20

/** Builds the PaymentRequest body. Card details are never collected; a gateway token is sent instead. */
export function buildPaymentRequest({ method, upiId, walletProvider }) {
  if (method === 'UPI') {
    if (!UPI_REGEX.test(upiId || '')) throw new Error('Enter a valid UPI id, e.g. name@bank')
    return { method, upiId }
  }
  if (method === 'WALLET') {
    if (!walletProvider) throw new Error('Select a wallet provider')
    return { method, walletProvider }
  }
  // Placeholder for the token a payment-gateway client SDK would issue.
  return { method, paymentToken: `tok_${crypto.randomUUID()}` }
}
