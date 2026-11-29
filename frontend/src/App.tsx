import { AppBar, Box, Container, CssBaseline, Tab, Tabs, Toolbar, Typography } from '@mui/material'
import { useEffect, useState } from 'react'
import { ApiError, getProduct } from './api/commerce'
import type { Product } from './api/commerce'
import { ATTEMPT_KEY, CART_KEY, stored } from './cart'
import type { Attempt, CartLine } from './cart'
import CatalogPage from './pages/CatalogPage'
import CheckoutPage from './pages/CheckoutPage'
import ProductImportPage from './pages/ProductImportPage'

type Page = 'catalog' | 'manage' | 'import' | 'cart'

export default function App() {
  const [attempt, setActiveAttempt] = useState(() => stored<Attempt | null>(ATTEMPT_KEY, null))
  const [cart, setCart] = useState(() => stored<CartLine[]>(CART_KEY, []))
  const [page, setPage] = useState<Page>(() => attempt ? 'cart' : 'catalog')

  useEffect(() => {
    sessionStorage.setItem(CART_KEY, JSON.stringify(cart))
  }, [cart])

  function setAttempt(next: Attempt | null) {
    if (next) sessionStorage.setItem(ATTEMPT_KEY, JSON.stringify(next))
    else sessionStorage.removeItem(ATTEMPT_KEY)
    setActiveAttempt(next)
  }

  function add(product: Product) {
    if (attempt) return
    setCart(lines => {
      const line = lines.find(line => line.product.id === product.id)
      if (line) return lines.map(item => item === line
        ? { product, quantity: Math.min(line.quantity + 1, product.stock) } : item)
      return [...lines, { product, quantity: 1 }]
    })
  }

  async function refreshAvailability() {
    const products = new Map(await Promise.all(cart.map(async ({ product }) => {
      try {
        return [product.id, await getProduct(product.id)] as const
      } catch (reason) {
        return [product.id, reason instanceof ApiError && reason.status === 404
          ? { ...product, stock: 0 } : product] as const
      }
    })))
    setCart(lines => lines.map(line => ({ ...line, product: products.get(line.product.id) ?? line.product })))
  }

  const count = cart.reduce((sum, line) => sum + line.quantity, 0)
  return (
    <>
      <CssBaseline />
      <AppBar position="static" color="default" elevation={0} sx={{ borderBottom: 1, borderColor: 'divider' }}>
        <Container maxWidth="lg">
          <Toolbar disableGutters sx={{ flexWrap: 'wrap', justifyContent: 'space-between', py: 1, gap: 1 }}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>Gila Commerce</Typography>
            <Tabs value={page} onChange={(_, next: Page) => setPage(next)} variant="scrollable" scrollButtons="auto"
              aria-label="Commerce pages">
              <Tab value="catalog" label="Catalog" />
              <Tab value="manage" label="Manage products" />
              <Tab value="import" label="Import CSV" />
              <Tab value="cart" label={`Cart (${count})`} />
            </Tabs>
          </Toolbar>
        </Container>
      </AppBar>
      <Container component="main" maxWidth="lg" sx={{ py: { xs: 4, sm: 6 } }}>
        {(page === 'catalog' || page === 'manage') && <CatalogPage key={page} manage={page === 'manage'} add={add}
          unavailable={product => !!attempt || (cart.find(line => line.product.id === product.id)?.quantity ?? 0) >= product.stock} />}
        {page === 'import' && <ProductImportPage />}
        <Box hidden={page !== 'cart'}>
          <CheckoutPage cart={cart} attempt={attempt} setAttempt={setAttempt} clearCart={() => setCart([])}
            setQuantity={(id, quantity) => setCart(lines => quantity === 0 ? lines.filter(line => line.product.id !== id)
              : lines.map(line => line.product.id === id ? { ...line, quantity } : line))}
            refreshAvailability={refreshAvailability} browse={() => setPage('catalog')} />
        </Box>
      </Container>
    </>
  )
}
