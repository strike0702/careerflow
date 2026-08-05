import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import {
  clearActiveCopilotSession,
  migrateLegacyCopilotStorage,
  readActiveCopilotConversationId,
  readActiveCopilotSession,
  touchActiveCopilotSession,
  writeActiveCopilotSession,
} from '@/features/copilot/lib/copilotSessionStorage'
import { mapPersistedCopilotMessages } from '@/features/copilot/lib/toolStatus'
import {
  useCopilotConversation,
  useCreateCopilotConversation,
} from '@/features/copilot/hooks/useCopilotConversations'
import { invalidateCopilotConversationQueries } from '@/lib/domainQueryInvalidation'

export function useCopilotSession() {
  const queryClient = useQueryClient()
  const [activeConversationId, setActiveConversationIdState] = useState(readActiveCopilotConversationId)
  const [panelSessionKey, setPanelSessionKey] = useState(() => crypto.randomUUID())
  const pendingHydrationRef = useRef(Boolean(readActiveCopilotConversationId()))
  const createPromiseRef = useRef<Promise<string> | null>(null)

  const createConversation = useCreateCopilotConversation()
  const { data: conversationDetail, isSuccess: detailLoaded, isError } = useCopilotConversation(
    activeConversationId,
  )

  useEffect(() => {
    migrateLegacyCopilotStorage()
  }, [])

  const setActiveConversationId = useCallback((id: string | null) => {
    if (id) {
      writeActiveCopilotSession(id)
    } else {
      clearActiveCopilotSession()
    }
    setActiveConversationIdState(id)
  }, [])

  const refreshSessionFromStorage = useCallback(() => {
    const session = readActiveCopilotSession()
    const storedId = session?.conversationId ?? null

    if (storedId === activeConversationId) {
      return
    }

    pendingHydrationRef.current = Boolean(storedId)
    setActiveConversationIdState(storedId)
    setPanelSessionKey(crypto.randomUUID())
  }, [activeConversationId])

  useEffect(() => {
    if (isError && activeConversationId) {
      setActiveConversationId(null)
    }
  }, [activeConversationId, isError, setActiveConversationId])

  useEffect(() => {
    if (!pendingHydrationRef.current) {
      return
    }
    if (!activeConversationId || !detailLoaded) {
      return
    }
    pendingHydrationRef.current = false
    setPanelSessionKey(crypto.randomUUID())
  }, [activeConversationId, detailLoaded])

  useEffect(() => {
    const handleVisibilityChange = () => {
      if (document.visibilityState !== 'visible') {
        return
      }
      refreshSessionFromStorage()
    }

    document.addEventListener('visibilitychange', handleVisibilityChange)
    return () => document.removeEventListener('visibilitychange', handleVisibilityChange)
  }, [refreshSessionFromStorage])

  const ensureConversation = useCallback(async (): Promise<string> => {
    if (activeConversationId) {
      return activeConversationId
    }
    if (createPromiseRef.current) {
      return createPromiseRef.current
    }

    createPromiseRef.current = createConversation()
      .then((conversation) => {
        setActiveConversationId(conversation.id)
        createPromiseRef.current = null
        return conversation.id
      })
      .catch((error) => {
        createPromiseRef.current = null
        throw error
      })

    return createPromiseRef.current
  }, [activeConversationId, createConversation, setActiveConversationId])

  const selectConversation = useCallback(
    (id: string) => {
      pendingHydrationRef.current = true
      setActiveConversationId(id)
      setPanelSessionKey(crypto.randomUUID())
    },
    [setActiveConversationId],
  )

  const startNewConversation = useCallback(() => {
    pendingHydrationRef.current = false
    setActiveConversationId(null)
    setPanelSessionKey(crypto.randomUUID())
  }, [setActiveConversationId])

  const handleConversationActivity = useCallback(() => {
    touchActiveCopilotSession()
    invalidateCopilotConversationQueries(queryClient, activeConversationId)
  }, [activeConversationId, queryClient])

  const initialMessages = useMemo(
    () => mapPersistedCopilotMessages(conversationDetail?.messages ?? []),
    [conversationDetail],
  )

  const isLoadingDetail = Boolean(activeConversationId) && !detailLoaded

  return {
    activeConversationId,
    panelSessionKey,
    initialMessages,
    detailLoaded,
    isLoadingDetail,
    ensureConversation,
    selectConversation,
    startNewConversation,
    handleConversationActivity,
  }
}
