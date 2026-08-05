import { createContext, useContext } from 'react'
import type { User } from '@/types/user'

export type AuthState = 'initializing' | 'authenticated' | 'unauthenticated'

export interface AuthContextValue {
  authState: AuthState
  isAuthenticated: boolean
  user: User | undefined
  displayName: string
  login: () => Promise<void>
  register: () => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | undefined>(undefined)

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider')
  }
  return context
}
