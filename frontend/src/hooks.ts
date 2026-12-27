import { useCallback, useEffect, useRef, useState } from 'react'

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : 'Something went wrong. Try again.'
}

/** Loads data now, every `intervalMs` while the tab is visible, and again when `key` changes. */
export function usePolling<T>(load: () => Promise<T>, intervalMs: number, key = '') {
  const [data, setData] = useState<T>()
  const [error, setError] = useState<string>()
  const loadRef = useRef(load)
  loadRef.current = load
  const latestCall = useRef(0)

  const refresh = useCallback(async () => {
    const call = ++latestCall.current
    try {
      const result = await loadRef.current()
      if (call !== latestCall.current) return // a newer request has replaced this one
      setData(result)
      setError(undefined)
    } catch (e) {
      if (call === latestCall.current) setError(errorMessage(e))
    }
  }, [])

  useEffect(() => {
    void refresh()
    const refreshIfVisible = () => {
      if (!document.hidden) void refresh()
    }
    const timer = setInterval(refreshIfVisible, intervalMs)
    document.addEventListener('visibilitychange', refreshIfVisible)
    return () => {
      latestCall.current++
      clearInterval(timer)
      document.removeEventListener('visibilitychange', refreshIfVisible)
    }
  }, [refresh, intervalMs, key])

  return { data, error, refresh }
}

/** Runs a form or button action and keeps track of whether it is busy or has failed. */
export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setError(undefined)
    try {
      await action()
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }
  return { busy, error, run }
}
