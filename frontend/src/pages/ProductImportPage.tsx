import { Alert, Box, Button, Container, Stack, Typography } from '@mui/material'
import { useState } from 'react'
import type { FormEvent } from 'react'

type ImportSummary = {
  importId: string
  totalRecords: number
  created: number
  updated: number
  failed: number
}

export default function ProductImportPage() {
  const [file, setFile] = useState<File | null>(null)
  const [summary, setSummary] = useState<ImportSummary | null>(null)
  const [error, setError] = useState('')
  const [uploading, setUploading] = useState(false)

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!file || uploading) return

    setError('')
    setSummary(null)
    setUploading(true)

    try {
      const data = new FormData()
      data.append('file', file)
      const response = await fetch('/api/v1/products/import', { method: 'POST', body: data })
      if (response.ok) {
        setSummary(await response.json() as ImportSummary)
      } else if (response.status >= 500) {
        setError('The import did not complete. Some rows may have been saved. Check stock before uploading this file again.')
      } else {
        const problem = await response.json().catch(() => null)
        setError(problem?.detail ?? 'The CSV could not be imported.')
      }
    } catch {
      setError('The import outcome is unknown. Check stock before uploading this file again.')
    } finally {
      setUploading(false)
    }
  }

  return (
    <Container component="main" maxWidth="sm" sx={{ py: 8 }}>
      <Stack spacing={3}>
        <Typography component="h1" variant="h4">Import products</Typography>
        <Typography>Upload a CSV file up to 5 MB. Importing an existing SKU adds to its available stock.</Typography>
        <Stack component="form" onSubmit={upload} spacing={2}>
          <Box component="label" htmlFor="product-csv">CSV file</Box>
          <input id="product-csv" type="file" accept=".csv,text/csv" disabled={uploading}
            onChange={event => setFile(event.target.files?.[0] ?? null)} />
          <Button type="submit" variant="contained" disabled={!file || uploading} sx={{ alignSelf: 'start' }}>
            {uploading ? 'Importing…' : 'Upload CSV'}
          </Button>
        </Stack>
        {error && <Alert severity="error">{error}</Alert>}
        {summary && (
          <Alert severity={summary.failed > 0 ? 'warning' : 'success'}>
            Processed {summary.totalRecords} records. Created {summary.created}, updated {summary.updated},
            and failed {summary.failed}.
          </Alert>
        )}
      </Stack>
    </Container>
  )
}
