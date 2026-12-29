'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useState } from 'react'
import { supabase } from '@/lib/supabase'
import CoordenadorGate from '../components/coordenador-gate'

export default function Coordenador() {
  return (
    <CoordenadorGate>
      <CoordenadorConteudo />
    </CoordenadorGate>
  )
}

// Só monta depois que o CoordenadorGate libera (sessão válida + linha em coordenadores),
// então todas as consultas abaixo já rodam com sessão autenticada e RLS ativo.
function CoordenadorConteudo() {
  const [periodos, setPeriodos] = useState([])
  const [loading, setLoading] = useState(true)
  const [erro, setErro] = useState('')

  // Igreja(s) vinculadas ao coordenador logado — busca explícita no frontend
  // (defense in depth: o RLS do Postgres já impõe isso no banco, mas filtrar aqui
  //  evita que o frontend exiba dados de outra paróquia por engano).
  async function buscarIgrejasVinculadas() {
    const { data: { user } } = await supabase.auth.getUser()
    if (!user) return []

    const { data: coord } = await supabase
      .from('coordenadores')
      .select('id')
      .eq('auth_user_id', user.id)
      .maybeSingle()
    if (!coord) return []

    const { data: vinculos } = await supabase
      .from('coordenador_igreja')
      .select('igreja_id')
      .eq('coordenador_id', coord.id)
    return (vinculos || []).map((v) => v.igreja_id)
  }

  async function carregar() {
    try {
      setErro('')
      const igrejaIds = await buscarIgrejasVinculadas()
      if (igrejaIds.length === 0) {
        setPeriodos([])
        setLoading(false)
        return
      }

      const { data, error } = await supabase
        .from('periodos')
        .select('id, referencia, status, igrejas(nome)')
        .in('igreja_id', igrejaIds)
        .order('referencia', { ascending: true })
      if (error) throw error
      setPeriodos(data || [])
    } catch {
      setErro('Erro ao carregar períodos.')
    } finally {
      setLoading(false)
    }
  }

  async function publicar(id) {
    try {
      setErro('')
      const igrejaIds = await buscarIgrejasVinculadas()
      if (igrejaIds.length === 0) {
        setErro('Você não está vinculado a nenhuma igreja.')
        return
      }

      // Valida se o período pertence a uma igreja vinculada ao coordenador logado
      const { data: periodo, error: e0 } = await supabase
        .from('periodos')
        .select('id, igreja_id')
        .eq('id', id)
        .in('igreja_id', igrejaIds)
        .maybeSingle()
      if (e0 || !periodo) {
        setErro('Você não tem permissão para publicar este período.')
        return
      }

      const { data, error, count } = await supabase
        .from('periodos')
        .update({ status: 'publicado', publicado_em: new Date().toISOString() })
        .eq('id', id)
        .eq('igreja_id', periodo.igreja_id) // trave adicional: só publica se o igreja_id bater
        .select()
      if (error) throw error
      if (!data || data.length === 0) {
        setErro('Nenhum período foi publicado (verifique se o período existe).')
        return
      }
      await carregar()
    } catch {
      setErro('Erro ao publicar período.')
    }
  }

  useEffect(() => {
    carregar()
  }, [])

  if (loading) return null

  return (
    <main style={estiloCentralizado}>
      <h1>Coordenador — Publicação</h1>
      {erro && <p style={estiloErro}>{erro}</p>}
      <ul style={estiloLista}>
        {periodos.map((p) => (
          <li key={p.id} style={estiloItem}>
            {p.referencia} — <strong>{p.status}</strong> — {p.igrejas?.nome || ''}
            {p.status === 'rascunho' && (
              <button onClick={() => publicar(p.id)} style={estiloBotao}>
                Publicar
              </button>
            )}
          </li>
        ))}
      </ul>
      {periodos.length === 0 && !erro && <p>Nenhum período cadastrado.</p>}
    </main>
  )
}

const estiloCentralizado = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'flex-start', minHeight: 'calc(100vh - 56px)', fontFamily: 'system-ui, sans-serif',
  padding: 24, gap: 16,
}
const estiloLista = { listStyle: 'none', padding: 0, width: '100%', maxWidth: 500 }
const estiloItem = {
  padding: 14, borderBottom: '1px solid #e5e5e5', fontSize: 16,
  display: 'flex', justifyContent: 'space-between', alignItems: 'center',
  background: '#fff',
}
const estiloBotao = { padding: '8px 16px', fontSize: 14, cursor: 'pointer', background: '#0f62fe', color: '#fff', border: 'none', borderRadius: 6, fontWeight: 500 }
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
