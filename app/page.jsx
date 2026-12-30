'use client'

export const dynamic = 'force-dynamic'

import { useState, useEffect } from 'react'
import { useRouter } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import { salvarSessaoPar, obterSessaoPar, garantirSessaoAnonima } from '@/lib/auth'

export default function Home() {
  const router = useRouter()
  const [codigo, setCodigo] = useState('')
  const [aviso, setAviso] = useState('')
  const [deviceId, setDeviceId] = useState(null)
  const [loading, setLoading] = useState(false)
  const [erro, setErro] = useState('')
  const [valido, setValido] = useState(false)
  const [parNome, setParNome] = useState('')

  useEffect(() => {
    const sessao = obterSessaoPar()
    if (sessao) {
      router.replace('/escala')
      return
    }
    const params = new URLSearchParams(window.location.search)
    if (params.get('aviso') === 'revalidar') setAviso('revalidar')
    const id = localStorage.getItem('escala_device_id')
    if (id) setDeviceId(id)
    else {
      const novo = crypto.randomUUID()
      localStorage.setItem('escala_device_id', novo)
      setDeviceId(novo)
    }
  }, [router])

  const validar = async (e) => {
    e.preventDefault()
    if (!deviceId) return
    setLoading(true)
    setErro('')
    // Sem internet, não há como validar o código da paróquia junto ao servidor.
    if (typeof navigator !== 'undefined' && !navigator.onLine) {
      setErro('Sem internet. Conecte-se para validar o código da paróquia.')
      setLoading(false)
      return
    }
    try {
      // Login anônimo no Supabase Auth para que o usuário não-coordenador
      // fique como role authenticated (necessário para executar o RPC validar_codigo_paroquia).
      await garantirSessaoAnonima()
      const { data, error } = await supabase.rpc('validar_codigo_paroquia', {
        codigo_plano: codigo,
        device_id: deviceId,
      })
      if (error || !data?.valido) {
        setErro(error?.message || data?.mensagem || 'Código da paróquia inválido.')
        return
      }
      salvarSessaoPar(data.par_id, data.nome || '')
      setValido(true)
      setParNome(data.nome || '')
      router.push('/escala')
    } catch (err) {
      setErro(err?.message || 'Não foi possível validar o código da paróquia. Tente novamente.')
    } finally {
      setLoading(false)
    }
  }

  if (valido) {
    return (
      <main style={estiloCentralizado}>
        <h1>Bem-vindo à paróquia {parNome}</h1>
        <p>Código validado. A seguir: minha escala, calendário e coordenador.</p>
      </main>
    )
  }

  return (
    <main style={estiloCentralizado}>
      <h1>Escala Litúrgica</h1>
      <p>Informe o código da sua paróquia</p>
      <form onSubmit={validar} style={estiloForm}>
        <input
          type="text"
          placeholder="Código da paróquia"
          value={codigo}
          onChange={(e) => setCodigo(e.target.value)}
          autoFocus
          style={estiloInput}
        />
        <button type="submit" disabled={loading} style={estiloBotao}>
          {loading ? 'Validando…' : 'Entrar'}
        </button>
      </form>
      {erro && <p style={estiloErro}>{erro}</p>}
      {aviso === 'revalidar' && (
        <p style={estiloErro}>Sessão da paróquia expirou. Informe o código novamente.</p>
      )}
    </main>
  )
}

const estiloCentralizado = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'center', minHeight: 'calc(100vh - 56px)', fontFamily: 'system-ui, sans-serif',
  gap: 20, padding: 24,
}
const estiloForm = { display: 'flex', flexDirection: 'column', gap: 12, width: 'min(320px, 90vw)' }
const estiloInput = { padding: 12, fontSize: 16, border: '1px solid #d1d5db', borderRadius: 8, outline: 'none', boxShadow: 'none' }
const estiloBotao = { padding: 12, fontSize: 16, cursor: 'pointer', background: '#0f62fe', color: '#fff', border: 'none', borderRadius: 8, fontWeight: 500 }
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
