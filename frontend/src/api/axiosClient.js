import axios from 'axios'

export const TOKEN_KEY = 'bw_token'
export const USER_KEY = 'bw_user'
export const SESSION_EXPIRED_EVENT = 'bw:session-expired'

const axiosClient = axios.create({
  baseURL: 'http://localhost:8081/api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

axiosClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// An expired/invalid token on a request that carried one ends the session.
axiosClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const sentToken = Boolean(error.config?.headers?.Authorization)
    if (error.response?.status === 401 && sentToken) {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
    }
    return Promise.reject(error)
  },
)

export default axiosClient
