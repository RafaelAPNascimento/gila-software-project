import { Container, CssBaseline, Typography } from '@mui/material'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CssBaseline />
    <Container component="main" maxWidth="sm" sx={{ py: 8 }}>
      <Typography component="h1" variant="h4">
        Gila Commerce
      </Typography>
      <Typography sx={{ mt: 2 }}>The frontend is running. Catalog and checkout are planned.</Typography>
    </Container>
  </StrictMode>,
)
