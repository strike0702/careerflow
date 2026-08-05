import { useCallback, useEffect, useRef, useState } from 'react'
import {
  COPILOT_DOCK_DEFAULT_WIDTH,
  COPILOT_DOCK_MAIN_MIN_WIDTH,
  COPILOT_DOCK_MAX_WIDTH,
  COPILOT_DOCK_MIN_WIDTH,
  COPILOT_DOCK_NAV_WIDTH,
} from '@/features/copilot/constants'
import { storageKeys } from '@/lib/storageKeys'

export function clampCopilotDockWidth(width: number): number {
  const viewportMax =
    typeof window !== 'undefined'
      ? window.innerWidth - COPILOT_DOCK_NAV_WIDTH - COPILOT_DOCK_MAIN_MIN_WIDTH
      : COPILOT_DOCK_MAX_WIDTH
  const max = Math.min(COPILOT_DOCK_MAX_WIDTH, Math.max(COPILOT_DOCK_MIN_WIDTH, viewportMax))
  return Math.min(max, Math.max(COPILOT_DOCK_MIN_WIDTH, width))
}

function readDockWidth(): number {
  if (typeof window === 'undefined') {
    return COPILOT_DOCK_DEFAULT_WIDTH
  }

  const stored = localStorage.getItem(storageKeys.copilotDockWidth)
  if (stored) {
    const parsed = Number.parseInt(stored, 10)
    if (!Number.isNaN(parsed)) {
      return clampCopilotDockWidth(parsed)
    }
  }

  return clampCopilotDockWidth(COPILOT_DOCK_DEFAULT_WIDTH)
}

function readDockOpen(): boolean {
  if (typeof window === 'undefined') {
    return true
  }

  const storedOpen = localStorage.getItem(storageKeys.copilotDockOpen)
  if (storedOpen !== null) {
    return storedOpen === 'true'
  }

  const legacy = localStorage.getItem(storageKeys.copilotDockExpanded)
  if (legacy !== null) {
    const open = legacy === 'true'
    localStorage.setItem(storageKeys.copilotDockOpen, String(open))
    localStorage.removeItem(storageKeys.copilotDockExpanded)
    return open
  }

  return true
}

export function useCopilotDockLayout() {
  const [open, setOpenState] = useState(readDockOpen)
  const [width, setWidthState] = useState(readDockWidth)
  const toggleButtonRef = useRef<HTMLButtonElement>(null)

  const setOpen = useCallback((next: boolean | ((prev: boolean) => boolean)) => {
    setOpenState((prev) => {
      const value = typeof next === 'function' ? next(prev) : next
      localStorage.setItem(storageKeys.copilotDockOpen, String(value))
      return value
    })
  }, [])

  const setWidth = useCallback((next: number) => {
    const clamped = clampCopilotDockWidth(next)
    setWidthState(clamped)
    localStorage.setItem(storageKeys.copilotDockWidth, String(clamped))
    return clamped
  }, [])

  const toggle = useCallback(() => {
    setOpen((prev) => !prev)
  }, [setOpen])

  const resetWidth = useCallback(() => {
    setWidth(COPILOT_DOCK_DEFAULT_WIDTH)
  }, [setWidth])

  useEffect(() => {
    const handleResize = () => {
      setWidthState((prev) => clampCopilotDockWidth(prev))
    }

    window.addEventListener('resize', handleResize)
    return () => window.removeEventListener('resize', handleResize)
  }, [])

  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key === '/') {
        event.preventDefault()
        toggle()
      }
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [toggle])

  return {
    open,
    width,
    setOpen,
    setWidth,
    toggle,
    resetWidth,
    toggleButtonRef,
    minWidth: COPILOT_DOCK_MIN_WIDTH,
    maxWidth: clampCopilotDockWidth(COPILOT_DOCK_MAX_WIDTH),
    defaultWidth: COPILOT_DOCK_DEFAULT_WIDTH,
  }
}

export type CopilotDockLayoutState = ReturnType<typeof useCopilotDockLayout>
