'use client'

export default function GlobalError({ error, reset }) {
  return (
    <main style={estiloCentralizado}>
      <h1>Erro inesperado</h1>
      <p>Ocorreu um erro ao carregar a aplicação.</p>
      <button onClick={reset} style={estiloBotao}>Tentar novamente</button>
    </main>
  )
}

const estiloCentralizado = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'center', height: '100vh', fontFamily: 'system-ui, sans-serif',
  gap: 16, padding: 16,
}
const estiloBotao = {
  padding: 10, fontSize: 16, cursor: 'pointer', background: '#0f62fe', color: '#fff', border: 'none', borderRadius: 8,
}
