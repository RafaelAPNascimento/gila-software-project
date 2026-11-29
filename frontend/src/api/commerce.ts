export type ProductDetails = {
  name: string
  description: string | null
  category: string
  price: number
  weightKg: number
}

export type Product = ProductDetails & { id: number; sku: string; stock: number }

export type ProductPage = { items: Product[]; total: number; limit: number; offset: number }

export type CheckoutPayload = {
  customer: { name: string; email: string }
  items: { productId: number; quantity: number }[]
}

export type Order = {
  id: number
  status: 'CONFIRMED' | 'PAYMENT_FAILED' | 'PENDING_PAYMENT'
  total: number
  items: { productId: number; name: string; sku: string; unitPrice: number; quantity: number; subtotal: number }[]
}

export class ApiError extends Error {
  constructor(readonly status: number, message: string, readonly code?: string) {
    super(message)
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api/v1${path}`, init)
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.detail ?? 'The request could not be completed.', problem?.code)
  }
  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export function listProducts(parameters: URLSearchParams, signal?: AbortSignal) {
  return request<ProductPage>(`/products?${parameters}`, { signal })
}

export function getProduct(id: number) {
  return request<Product>(`/products/${id}`)
}

export function saveProduct(details: ProductDetails | (ProductDetails & { sku: string; stock: number }), id?: number) {
  return request<Product>(id === undefined ? '/products' : `/products/${id}`, {
    method: id === undefined ? 'POST' : 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(details),
  })
}

export function deleteProduct(id: number) {
  return request<void>(`/products/${id}`, { method: 'DELETE' })
}

export function checkout(key: string, payload: CheckoutPayload) {
  return request<Order>('/orders', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'Idempotency-Key': key },
    body: JSON.stringify(payload),
    signal: AbortSignal.timeout(15_000),
  })
}

export const amount = (value: number) => value.toLocaleString(undefined, {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})
