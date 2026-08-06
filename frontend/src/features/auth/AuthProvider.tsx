import { useAuth, useClerk, useUser } from '@clerk/react'
import { useCallback, useEffect, useMemo, type ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import { AuthContext, type AuthContextValue, type AuthState } from '@/features/auth/auth-context'
import { fetchCurrentUser } from '@/features/auth/api/userApi'
import { registerClerkAuth } from '@/services/clerkAuth'
import { userKeys } from '@/lib/queryKeys'

function formatDisplayName(
  firstName?: string | null,
  lastName?: string | null,
  email?: string | null,
): string | undefined {
  const name = [firstName, lastName]
    .map((part) => part?.trim())
    .filter((part): part is string => Boolean(part))
    .join(' ')

  if (name) {
    return name
  }

  const normalizedEmail = email?.trim()
  return normalizedEmail || undefined
}

function getClerkDisplayName(
  clerkUser: ReturnType<typeof useUser>['user'],
): string {
  return (
    formatDisplayName(
      clerkUser?.firstName,
      clerkUser?.lastName,
      clerkUser?.primaryEmailAddress?.emailAddress,
    ) ??
    clerkUser?.username ??
    'User'
  )
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const { isLoaded, isSignedIn, getToken, userId } = useAuth()
  const { user: clerkUser } = useUser()
  const { signOut, openSignIn, openSignUp } = useClerk()

  const authState: AuthState = !isLoaded
    ? 'initializing'
    : isSignedIn
      ? 'authenticated'
      : 'unauthenticated'

  useEffect(() => {
    registerClerkAuth({
      getToken,
      userId,
      openSignIn: () => {
        openSignIn()
      },
    })
  }, [getToken, userId, openSignIn])

  const { data: user } = useQuery({
    queryKey: userKeys.me,
    queryFn: fetchCurrentUser,
    enabled: authState === 'authenticated',
    staleTime: 5 * 60_000,
  })

  const handleLogin = useCallback(async () => {
    openSignIn()
  }, [openSignIn])

  const handleRegister = useCallback(async () => {
    openSignUp()
  }, [openSignUp])

  const handleLogout = useCallback(async () => {
    await signOut()
  }, [signOut])

  const value = useMemo<AuthContextValue>(
    () => ({
      authState,
      isAuthenticated: authState === 'authenticated',
      user,
      displayName:
        formatDisplayName(user?.firstName, user?.lastName, user?.email) ??
        getClerkDisplayName(clerkUser),
      login: handleLogin,
      register: handleRegister,
      logout: handleLogout,
    }),
    [authState, user, clerkUser, handleLogin, handleRegister, handleLogout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export { useAuth } from '@/features/auth/auth-context'
