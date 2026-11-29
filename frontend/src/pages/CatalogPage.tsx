import { Alert, Box, Button, Card, CardContent, CircularProgress, MenuItem, Pagination, Stack, TextField, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { amount, listProducts } from '../api/commerce'
import type { Product, ProductPage } from '../api/commerce'
import ProductEditor from './ProductEditor'

const PAGE_SIZE = 12
const emptyFilters = { search: '', category: '', minPrice: '', maxPrice: '', sort: 'name:asc' }

export default function CatalogPage({ manage, add, unavailable }: {
  manage: boolean
  add: (product: Product) => void
  unavailable: (product: Product) => boolean
}) {
  const [draft, setDraft] = useState(emptyFilters)
  const [filters, setFilters] = useState(emptyFilters)
  const [page, setPage] = useState(1)
  const [result, setResult] = useState<ProductPage>()
  const [error, setError] = useState('')
  const [revision, setRevision] = useState(0)
  const [editing, setEditing] = useState<Product | 'new' | null>(null)

  function applyFilters(next = draft) {
    setResult(undefined)
    setError('')
    setFilters({ ...next })
    setPage(1)
  }

  useEffect(() => {
    const controller = new AbortController()
    const [sortBy, sortDirection] = filters.sort.split(':')
    const query = new URLSearchParams({ limit: String(PAGE_SIZE), offset: String((page - 1) * PAGE_SIZE), sortBy, sortDirection })
    for (const key of ['search', 'category', 'minPrice', 'maxPrice'] as const) {
      if (filters[key].trim()) query.set(key, filters[key].trim())
    }
    listProducts(query, controller.signal).then(setResult).catch((reason: Error) => {
      if (!controller.signal.aborted) setError(reason.message)
    })
    return () => controller.abort()
  }, [filters, page, revision])

  return (
    <Stack spacing={3}>
      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', gap: 2 }}>
        <Typography component="h1" variant="h4">{manage ? 'Manage products' : 'Catalog'}</Typography>
        {manage && <Button variant="contained" onClick={() => setEditing('new')}>New product</Button>}
      </Stack>
      <Box component="form" onSubmit={event => { event.preventDefault(); applyFilters() }}
        sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr 1fr', md: '2fr 1fr 1fr 1fr 1.5fr auto' }, gap: 1.5 }}>
        <TextField size="small" label="Search products" value={draft.search}
          onChange={event => setDraft({ ...draft, search: event.target.value })} />
        <TextField size="small" label="Category" value={draft.category}
          onChange={event => setDraft({ ...draft, category: event.target.value })} />
        <TextField size="small" label="Min price" value={draft.minPrice}
          onChange={event => setDraft({ ...draft, minPrice: event.target.value })} />
        <TextField size="small" label="Max price" value={draft.maxPrice}
          onChange={event => setDraft({ ...draft, maxPrice: event.target.value })} />
        <TextField select size="small" label="Sort by" value={draft.sort}
          onChange={event => setDraft({ ...draft, sort: event.target.value })}>
          <MenuItem value="name:asc">Name A–Z</MenuItem>
          <MenuItem value="price:asc">Price low to high</MenuItem>
          <MenuItem value="price:desc">Price high to low</MenuItem>
          <MenuItem value="createdAt:desc">Newest</MenuItem>
        </TextField>
        <Button type="submit" variant="outlined">Search</Button>
      </Box>
      {error && <Alert severity="error">{error}</Alert>}
      {!error && !result && <CircularProgress size={28} aria-label="Loading products" />}
      {result?.items.length === 0 && <Typography>No products found.</Typography>}
      {result && result.items.length > 0 && (
        <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, 1fr)', md: 'repeat(3, 1fr)' }, gap: 2 }}>
          {result.items.map(product => (
            <Card key={product.id} variant="outlined">
              <CardContent sx={{ display: 'flex', flexDirection: 'column', height: '100%', gap: 1 }}>
                <Typography variant="overline" color="text.secondary">{product.category} · {product.sku}</Typography>
                <Typography component="h2" variant="h6">{product.name}</Typography>
                {product.description && <Typography variant="body2" color="text.secondary">{product.description}</Typography>}
                <Stack direction="row" sx={{ justifyContent: 'space-between', gap: 1, mt: 'auto', pt: 2 }}>
                  <Typography sx={{ fontWeight: 700 }}>{amount(product.price)}</Typography>
                  <Typography variant="body2">{product.stock > 0 ? `${product.stock} available` : 'Out of stock'}</Typography>
                </Stack>
                <Button variant={manage ? 'outlined' : 'contained'} disabled={!manage && unavailable(product)}
                  onClick={() => manage ? setEditing(product) : add(product)}>
                  {manage ? 'Edit product' : 'Add to cart'}
                </Button>
              </CardContent>
            </Card>
          ))}
        </Box>
      )}
      {result && result.total > PAGE_SIZE && <Pagination page={page} count={Math.ceil(result.total / PAGE_SIZE)}
        onChange={(_, next) => { setResult(undefined); setError(''); setPage(next) }} />}
      {editing && <ProductEditor product={editing === 'new' ? undefined : editing} close={() => setEditing(null)}
        onSave={() => { setEditing(null); applyFilters(filters); setRevision(value => value + 1) }} />}
    </Stack>
  )
}
