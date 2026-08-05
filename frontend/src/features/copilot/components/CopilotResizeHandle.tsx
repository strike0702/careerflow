import { useCallback, useRef, type RefObject } from 'react'
import { cn } from '@/lib/utils'

interface CopilotResizeHandleProps {
  asideRef: RefObject<HTMLElement | null>
  width: number
  minWidth: number
  getMaxWidth: () => number
  onWidthChange: (width: number) => void
  onDragStart: () => void
  onDragEnd: () => void
  onReset: () => void
}

export function CopilotResizeHandle({
  asideRef,
  width,
  minWidth,
  getMaxWidth,
  onWidthChange,
  onDragStart,
  onDragEnd,
  onReset,
}: CopilotResizeHandleProps) {
  const dragStartX = useRef(0)
  const dragStartWidth = useRef(0)

  const clamp = useCallback(
    (nextWidth: number) => Math.min(getMaxWidth(), Math.max(minWidth, nextWidth)),
    [getMaxWidth, minWidth],
  )

  const applyWidth = useCallback(
    (nextWidth: number) => {
      const clamped = clamp(nextWidth)
      if (asideRef.current) {
        asideRef.current.style.width = `${clamped}px`
      }
      return clamped
    },
    [asideRef, clamp],
  )

  const handlePointerDown = useCallback(
    (event: React.PointerEvent<HTMLDivElement>) => {
      event.preventDefault()
      event.currentTarget.setPointerCapture(event.pointerId)
      dragStartX.current = event.clientX
      dragStartWidth.current = width
      onDragStart()
    },
    [onDragStart, width],
  )

  const handlePointerMove = useCallback(
    (event: React.PointerEvent<HTMLDivElement>) => {
      if (!event.currentTarget.hasPointerCapture(event.pointerId)) {
        return
      }
      const delta = dragStartX.current - event.clientX
      applyWidth(dragStartWidth.current + delta)
    },
    [applyWidth],
  )

  const handlePointerUp = useCallback(
    (event: React.PointerEvent<HTMLDivElement>) => {
      if (!event.currentTarget.hasPointerCapture(event.pointerId)) {
        return
      }
      event.currentTarget.releasePointerCapture(event.pointerId)
      const delta = dragStartX.current - event.clientX
      onWidthChange(applyWidth(dragStartWidth.current + delta))
      onDragEnd()
    },
    [applyWidth, onDragEnd, onWidthChange],
  )

  const handleKeyDown = useCallback(
    (event: React.KeyboardEvent<HTMLDivElement>) => {
      let nextWidth: number | null = null

      switch (event.key) {
        case 'ArrowLeft':
          nextWidth = width + 16
          break
        case 'ArrowRight':
          nextWidth = width - 16
          break
        case 'Home':
          nextWidth = minWidth
          break
        case 'End':
          nextWidth = getMaxWidth()
          break
        default:
          return
      }

      event.preventDefault()
      onWidthChange(clamp(nextWidth))
    },
    [clamp, getMaxWidth, minWidth, onWidthChange, width],
  )

  const handleDoubleClick = useCallback(() => {
    onReset()
  }, [onReset])

  const maxWidth = getMaxWidth()

  return (
    <div
      role="separator"
      aria-orientation="vertical"
      aria-label="Resize copilot panel"
      aria-valuenow={width}
      aria-valuemin={minWidth}
      aria-valuemax={maxWidth}
      tabIndex={0}
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerUp}
      onKeyDown={handleKeyDown}
      onDoubleClick={handleDoubleClick}
      className={cn(
        'absolute inset-y-0 left-0 z-10 w-2 -translate-x-1/2 cursor-col-resize touch-none',
        'before:absolute before:inset-y-0 before:left-1/2 before:w-px before:-translate-x-1/2 before:bg-border',
        'hover:before:bg-primary/40 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2',
      )}
    />
  )
}
