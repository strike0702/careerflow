type TokenGetter = (opts?: { skipCache?: boolean }) => Promise<string | null>

let tokenGetter: TokenGetter | null = null
let cachedUserSubject: string | undefined
let openSignInFn: (() => void) | null = null

export function registerClerkAuth(config: {
  getToken: TokenGetter
  userId: string | null | undefined
  openSignIn: () => void
}): void {
  tokenGetter = config.getToken
  cachedUserSubject = config.userId ?? undefined
  openSignInFn = config.openSignIn
}

export async function ensureFreshToken(): Promise<string | undefined> {
  if (!tokenGetter) {
    return undefined
  }
  const token = await tokenGetter()
  return token ?? undefined
}

export async function forceRefreshToken(): Promise<string | undefined> {
  if (!tokenGetter) {
    return undefined
  }
  const token = await tokenGetter({ skipCache: true })
  return token ?? undefined
}

export function getUserSubject(): string | undefined {
  return cachedUserSubject
}

export function redirectToSignIn(): void {
  openSignInFn?.()
}
