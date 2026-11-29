import type { CheckoutPayload, Product } from './api/commerce'

export type CartLine = { product: Product; quantity: number }
export type Attempt = { key: string; payload: CheckoutPayload; acknowledged: boolean }

export const CART_KEY = 'gila.cart'
export const ATTEMPT_KEY = 'gila.checkout.attempt'

export function stored<T>(key: string, fallback: T): T {
  try {
    const value = sessionStorage.getItem(key)
    return value === null ? fallback : JSON.parse(value) as T
  } catch {
    return fallback
  }
}
