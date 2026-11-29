import { CssBaseline } from '@mui/material'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import ProductImportPage from './pages/ProductImportPage'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CssBaseline />
    <ProductImportPage />
  </StrictMode>,
)
