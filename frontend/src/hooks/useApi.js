import { useCallback, useEffect, useRef, useState } from 'react'

/**
 * Runs `fetcher` whenever `key` changes (or `reload()` is called).
 * `loading` is derived from the key of the last settled request, so no state is set synchronously in the effect.
 */
export default function useApi(fetcher, key) {
  const [state, setState] = useState({ key: null, data: null, error: null })
  const [tick, setTick] = useState(0)
  const fetcherRef = useRef(fetcher)
  const requestKey = `${key}#${tick}`

  useEffect(() => {
    fetcherRef.current = fetcher
  })

  useEffect(() => {
    let cancelled = false
    fetcherRef
      .current()
      .then((data) => !cancelled && setState({ key: requestKey, data, error: null }))
      .catch((error) => !cancelled && setState({ key: requestKey, data: null, error }))
    return () => {
      cancelled = true
    }
  }, [requestKey])

  const reload = useCallback(() => setTick((t) => t + 1), [])
  const setData = useCallback((updater) => {
    setState((s) => ({ ...s, data: typeof updater === 'function' ? updater(s.data) : updater }))
  }, [])

  const settled = state.key === requestKey
  return {
    data: state.data,
    error: settled ? state.error : null,
    loading: !settled,
    reload,
    setData,
  }
}
