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
  { value: 'CARD', label: 'Credit / Debit card' },
  { value: 'UPI', label: 'UPI ID' },
  { value: 'NET_BANKING', label: 'Net banking' },
  { value: 'COD', label: 'Cash on delivery' },
]
export const BANKS = ['HDFC Bank', 'ICICI Bank', 'State Bank of India', 'Axis Bank', 'Kotak Mahindra Bank']
export const UPI_REGEX = /^[A-Za-z0-9._-]{2,64}@[A-Za-z]{2,64}$/
export const MAX_QUANTITY = 20

export function paymentMethodLabel(method) {
  return PAYMENT_METHODS.find((m) => m.value === method)?.label ?? method
}

/** Groups a card number in blocks of four while typing: "4111111111111111" -> "4111 1111 1111 1111". */
export function formatCardNumber(value) {
  return value
    .replace(/\D/g, '')
    .slice(0, 19)
    .replace(/(.{4})/g, '$1 ')
    .trim()
}

/**
 * Validates the method-specific details collected by the payment modal. Returns an error message or ''.
 * Only the fields the backend needs are ever sent; expiry, CVV and name stay in the browser.
 */
export function validatePaymentDetails(method, d) {
  if (method === 'CARD') {
    const digits = d.cardNumber.replace(/\D/g, '')
    if (digits.length < 12 || digits.length > 19) return 'Enter a valid card number'
    const match = /^(\d{2})\s*\/\s*(\d{2})$/.exec(d.expiry)
    if (!match || Number(match[1]) < 1 || Number(match[1]) > 12) return 'Enter the expiry as MM/YY'
    if (!/^\d{3,4}$/.test(d.cvv)) return 'Enter the 3 or 4 digit CVV'
    if (!d.cardName.trim()) return 'Enter the name on the card'
  }
  if (method === 'UPI' && !UPI_REGEX.test(d.upiId)) return 'Enter a valid UPI id, e.g. name@bank'
  if (method === 'NET_BANKING' && !d.bankName) return 'Select your bank'
  return ''
}
