import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, Stack, TextField, Typography } from '@mui/material'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { deleteProduct, saveProduct } from '../api/commerce'
import type { Product } from '../api/commerce'

export default function ProductEditor({ product, close, onSave }: {
  product?: Product
  close: () => void
  onSave: () => void
}) {
  const [confirmingDelete, setConfirmingDelete] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const values = new FormData(event.currentTarget)
    const text = (field: string) => String(values.get(field) ?? '')
    const details = { name: text('name'), description: text('description') || null, category: text('category'),
      price: Number(text('price')), weightKg: Number(text('weightKg')) }
    setBusy(true)
    setError('')
    try {
      if (confirmingDelete && product) await deleteProduct(product.id)
      else if (product) await saveProduct(details, product.id)
      else await saveProduct({ ...details, sku: text('sku'), stock: Number(text('stock')) })
      onSave()
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'The change could not be saved.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog open onClose={busy ? undefined : close} fullWidth maxWidth="sm">
      <DialogTitle>{confirmingDelete ? 'Delete product?' : product ? 'Edit product' : 'New product'}</DialogTitle>
      <form onSubmit={save}>
        <DialogContent>
          <Stack spacing={2}>
            {error && <Alert severity="error">{error}</Alert>}
            {confirmingDelete ? <Typography>{product?.name} will be removed from the catalog.</Typography> : <>
              <TextField required label="Name" name="name" defaultValue={product?.name} slotProps={{ htmlInput: { maxLength: 255 } }} />
              {!product && <TextField required label="SKU" name="sku" slotProps={{ htmlInput: { maxLength: 100 } }} />}
              <TextField required label="Category" name="category" defaultValue={product?.category}
                slotProps={{ htmlInput: { maxLength: 100 } }} />
              <TextField label="Description" name="description" multiline defaultValue={product?.description ?? ''}
                slotProps={{ htmlInput: { maxLength: 2000 } }} />
              <TextField required type="number" label="Price" name="price" defaultValue={product?.price}
                slotProps={{ htmlInput: { min: 0.01, step: 0.01 } }} />
              <TextField required type="number" label="Weight (kg)" name="weightKg" defaultValue={product?.weightKg}
                slotProps={{ htmlInput: { min: 0.001, step: 0.001 } }} />
              {!product && <TextField required type="number" label="Initial stock" name="stock" defaultValue={0}
                slotProps={{ htmlInput: { min: 0, max: 2147483647, step: 1 } }} />}
            </>}
          </Stack>
        </DialogContent>
        <DialogActions>
          {product && !confirmingDelete && <Button color="error" disabled={busy} onClick={() => setConfirmingDelete(true)}>Delete</Button>}
          <Button disabled={busy} onClick={close}>Cancel</Button>
          <Button type="submit" disabled={busy} variant="contained" color={confirmingDelete ? 'error' : 'primary'}>
            {confirmingDelete ? 'Delete product' : 'Save product'}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  )
}
