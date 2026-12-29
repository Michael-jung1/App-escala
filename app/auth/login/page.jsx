'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import Link from 'next/link'

export default function Login() {
  const router = useRouter()
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const [loading, setLoading] = useState(false)
  const [erro, setErro] = useState('')
  const [ready, setReady] = useState(false)

  // Se o coordenador já estiver autenticado, não mostra o formulário de login:
  // redireciona direto para o painel do coordenador.
  useEffect(() => {
    let montado = true
    async function checarSessao() {
      const { data: { user } } = await supabase.auth.getUser()
      if (montado) {
        setReady(true)
        // Só redireciona coordenadores (não anônimos) para o painel.
        // Usuários que entram apenas com o código da paróquia (anônimos) veem o formulário.
        if (user && !user.is_anonymous) router.push('/coordenador')
      }
    }
    checarSessao()
    return () => { montado = false }
  }, [router])

  async function entrar(e) {
    e.preventDefault()
    setLoading(true)
    setErro('')
    const { error } = await supabase.auth.signInWithPassword({ email, password: senha })
    if (error) {
      setErro(erroLoginPt(error.message))
      setLoading(false)
      return
    }
    router.push('/coordenador')
  }

  async function sair() {
    await supabase.auth.signOut()
    router.push('/')
  }

  function erroLoginPt(mensagem) {
    const map = {
      'Invalid login credentials': 'E-mail ou senha inválidos.',
      'Email not confirmed': 'E-mail não confirmado. Verifique sua caixa de entrada.',
      'Too many requests': 'Muitas tentativas. Tente novamente em alguns minutos.',
    }
    return map[mensagem] || mensagem || 'Erro ao entrar. Tente novamente.'
  }

  if (!ready) return null

  return (
    <main style={estiloCentralizado}>
      <h1>Entrar — Coordenador</h1>
      {erro && <p style={estiloErro}>{erro}</p>}
      <form onSubmit={entrar} style={estiloForm}>
        <input
          type="email"
          placeholder="E-mail"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          required
          style={estiloInput}
        />
        <input
          type="password"
          placeholder="Senha"
          value={senha}
          onChange={(e) => setSenha(e.target.value)}
          required
          style={estiloInput}
        />
        <button type="submit" disabled={loading} style={estiloBotao}>
          {loading ? 'Entrando…' : 'Entrar'}
        </button>
      </form>
      <p style={estiloPequeno}>
        Não tem acesso? Peça ao admin para criar seu usuário em Authentication {'>'} Users e vinculá-lo às igrejas.
      </p>
      <p style={estiloPequeno}>
        <Link href="/">Voltar ao código da paróquia</Link>
      </p>
      <button type="button" onClick={sair} style={estiloBotaoSaida}>
        Sair
      </button>
    </main>
  )
}

const estiloCentralizado = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'center', minHeight: 'calc(100vh - 56px)', fontFamily: 'system-ui, sans-serif',
  gap: 16, padding: 24,
}
const estiloForm = { display: 'flex', flexDirection: 'column', gap: 12, width: 'min(320px, 90vw)' }
const estiloInput = { padding: 12, fontSize: 16, border: '1px solid #d1d5db', borderRadius: 8, outline: 'none', boxShadow: 'none' }
const estiloBotao = { padding: 12, fontSize: 16, cursor: 'pointer', background: '#0f62fe', color: '#fff', border: 'none', borderRadius: 8, fontWeight: 500 }
const estiloBotaoSaida = { padding: 10, fontSize: 14, cursor: 'pointer', background: '#f3f4f6', color: '#374151', border: 'none', borderRadius: 8, fontWeight: 500 }
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
const estiloPequeno = { fontSize: 13, color: '#666', marginTop: 8 }
