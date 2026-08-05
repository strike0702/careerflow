import { storageKeys } from '@/lib/storageKeys'

export function isProfileBannerDismissed(userId: string): boolean {
  return localStorage.getItem(`${storageKeys.profileBannerDismissedPrefix}${userId}`) === 'true'
}

export function dismissProfileBanner(userId: string): void {
  localStorage.setItem(`${storageKeys.profileBannerDismissedPrefix}${userId}`, 'true')
}
