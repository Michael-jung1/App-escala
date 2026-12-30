import Link from 'next/link'

export default function NotFound() {
  return (
    <main style={estiloCentralizado}>
      <h1>Página não encontrada</h1>
      <p>O endereço acessado não existe.</p>
      <Link href="/" style={estiloLink}>Voltar ao início</Link>
    </main>
  )
}

const estiloCentralizado = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'center', height: '100vh', fontFamily: 'system-ui, sans-serif',
  gap: 16, padding: 16,
}
const estiloLink = {
  textDecoration: 'none', color: '#0f62fe', fontWeight: 500,
}
