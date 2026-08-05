import { useCallback, useLayoutEffect, useRef, useState } from 'react'

const PINNED_THRESHOLD_PX = 80

/**
 * Keeps a scroll container pinned to the bottom as new content streams in, but
 * only while the user is already near the bottom. If they scroll up to read
 * history we stop hijacking their position and expose a "jump to latest" flag.
 */
export function useAutoScroll<T extends HTMLElement>(dependency: unknown) {
  const containerRef = useRef<T>(null)
  const pinnedRef = useRef(true)
  const [showJumpToLatest, setShowJumpToLatest] = useState(false)

  const handleScroll = useCallback(() => {
    const el = containerRef.current
    if (!el) {
      return
    }
    const distanceFromBottom = el.scrollHeight - el.scrollTop - el.clientHeight
    pinnedRef.current = distanceFromBottom < PINNED_THRESHOLD_PX
    setShowJumpToLatest(!pinnedRef.current)
  }, [])

  const scrollToBottom = useCallback((behavior: ScrollBehavior = 'smooth') => {
    const el = containerRef.current
    if (!el) {
      return
    }
    el.scrollTo({ top: el.scrollHeight, behavior })
    pinnedRef.current = true
    setShowJumpToLatest(false)
  }, [])

  useLayoutEffect(() => {
    if (pinnedRef.current) {
      const el = containerRef.current
      el?.scrollTo({ top: el.scrollHeight })
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [dependency])

  return { containerRef, showJumpToLatest, handleScroll, scrollToBottom }
}
