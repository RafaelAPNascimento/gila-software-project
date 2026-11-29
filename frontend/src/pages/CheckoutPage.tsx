import { Alert, Box, Button, Divider, Paper, Stack, TextField, Typography } from '@mui/material'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { amount, ApiError, checkout } from '../api/commerce'
import type { CheckoutPayload, Order } from '../api/commerce'
import type { Attempt, CartLine } from '../cart'

export default function CheckoutPage({ cart, attempt, setAttempt, clearCart, setQuantity, refreshAvailability, browse }: {
  cart: CartLine[]
  attempt: Attempt | null
  setAttempt: (attempt: Attempt | null) => void
  clearCart: () => void
  setQuantity: (id: number, quantity: number) => void
  refreshAvailability: () => Promise<void>
  browse: () => void
}) {
  const [customer, setCustomer] = useState(attempt?.payload.customer ?? { name: '', email: '' })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [result, setResult] = useState<Order | null>(null)
  const invalidStock = cart.some(({ product, quantity }) => quantity > product.stock)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy || (!attempt && (cart.length === 0 || invalidStock))) return
    const payload: CheckoutPayload = {
      customer,
      items: cart.map(({ product, quantity }) => ({ productId: product.id, quantity })),
    }
    const active = attempt ?? { key: crypto.randomUUID(), payload, acknowledged: false }
    setBusy(true)
    setError('')
    setResult(null)
    setAttempt(active)
    try {
      const order = await checkout(active.key, active.payload)
      setResult(order)
      if (order.status === 'PENDING_PAYMENT') {
        setAttempt({ ...active, acknowledged: true })
      } else {
        setAttempt(null)
        if (order.status === 'CONFIRMED') clearCart()
      }
    } catch (reason) {
      if (reason instanceof ApiError && [400, 404, 409, 415].includes(reason.status)) {
        setAttempt(null)
        setError(reason.message)
        if (reason.status === 409 || reason.status === 404) await refreshAvailability()
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <Stack spacing={3}>
      <Typography component="h1" variant="h4">Cart & checkout</Typography>
      {result?.status === 'CONFIRMED' && (
        <Paper variant="outlined" sx={{ p: 3 }}>
          <Stack spacing={2}>
            <Alert severity="success">Order #{result.id} confirmed.</Alert>
            {result.items.map(line => <Typography key={line.productId}>
              {line.name} × {line.quantity} · {amount(line.subtotal)}
            </Typography>)}
            <Typography sx={{ fontWeight: 700 }}>Total paid: {amount(result.total)}</Typography>
            <Button onClick={browse} sx={{ alignSelf: 'start' }}>Back to catalog</Button>
          </Stack>
        </Paper>
      )}
      {result?.status === 'PAYMENT_FAILED' && <Alert severity="error">Payment was declined. Your cart is saved.</Alert>}
      {attempt && !busy && (
        <Alert severity="warning">{attempt.acknowledged
          ? 'Your order has been received, but your payment has not yet been confirmed.'
          : "We haven't received confirmation of your purchase yet. Please do not submit a new order."}</Alert>
      )}
      {error && <Alert severity="error">{error}</Alert>}
      {!attempt && !cart.length && result?.status !== 'CONFIRMED' && <Typography>Your cart is empty.</Typography>}
      {(!!cart.length || attempt) && (
        <Box component="form" onSubmit={submit}>
          <Stack spacing={3}>
            {!!cart.length && <Paper variant="outlined" sx={{ p: 3 }}>
              <Stack spacing={2} divider={<Divider />}>
                {cart.map(({ product, quantity }) => (
                  <Stack key={product.id} direction={{ xs: 'column', sm: 'row' }} sx={{ gap: 2, alignItems: { sm: 'center' }, justifyContent: 'space-between' }}>
                    <Box sx={{ flex: 1 }}>
                      <Typography sx={{ fontWeight: 700 }}>{product.name}</Typography>
                      <Typography variant="body2" color={quantity > product.stock ? 'error' : 'text.secondary'}>
                        {product.stock === 0 ? 'Unavailable' : `${product.stock} available`} · {amount(product.price)} each
                      </Typography>
                    </Box>
                    <TextField size="small" type="number" label="Quantity" value={quantity} disabled={!!attempt || busy}
                      slotProps={{ htmlInput: { min: 1, max: product.stock, step: 1, 'aria-label': `Quantity for ${product.name}` } }}
                      sx={{ width: 90 }} onChange={event => {
                        const next = Number(event.target.value)
                        if (Number.isInteger(next) && next > 0 && next <= product.stock) setQuantity(product.id, next)
                      }} />
                    <Button disabled={!!attempt || busy} onClick={() => setQuantity(product.id, 0)}>Remove</Button>
                  </Stack>
                ))}
                <Box>
                  <Typography sx={{ fontWeight: 700 }}>Estimated total: {amount(cart.reduce((sum, line) => sum + line.product.price * line.quantity, 0))}</Typography>
                  <Typography variant="body2" color="text.secondary">Checkout uses the current catalog prices.</Typography>
                </Box>
              </Stack>
            </Paper>}
            {!attempt && <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <TextField label="Name" autoComplete="name" required value={customer.name} fullWidth
                slotProps={{ htmlInput: { maxLength: 255 } }}
                onChange={event => setCustomer({ ...customer, name: event.target.value })} />
              <TextField label="Email" type="email" autoComplete="email" required value={customer.email} fullWidth
                slotProps={{ htmlInput: { maxLength: 254 } }}
                onChange={event => setCustomer({ ...customer, email: event.target.value })} />
            </Stack>}
            <Button type="submit" variant="contained" disabled={busy || (!attempt && invalidStock)} sx={{ alignSelf: 'start' }}>
              {busy ? 'Checking payment…' : attempt ? 'Check with the same order attempt' : 'Place order'}
            </Button>
          </Stack>
        </Box>
      )}
    </Stack>
  )
}
