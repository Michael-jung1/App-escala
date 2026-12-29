'use client'

export const dynamic = 'force-dynamic'

import { useState } from 'react'
import { supabase } from '@/lib/supabase'
import ParoquiaGate from '../components/paroquia-gate'

export default function Escala() {
  const [escala, setEscala] = useState([])
  const [erro, setErro] = useState('')

  async function carregarEscala(parId) {
    try {
      const { data: igrejas, error: e1 } = await supabase
        .from('igrejas').select('id').eq('par_id', parId)
      if (e1) throw e1
      const igrejaIds = igrejas?.map(i => i.id) || []

      if (igrejaIds.length === 0) {
        setEscala([])
        setLoading(false)
        return
      }

      const { data: escalacoes, error: e2 } = await supabase
        .from('escalacoes')
        .select('data, nome_reduzido, postos(funcoes(nome))')
        .in('postos.funcoes.igreja_id', igrejaIds)
        .order('data', { ascending: true })

      if (e2) throw e2
      setEscala((escalacoes || []).map(e => ({
        nome: e.nome_reduzido,
        data: e.data,
        funcao: e.postos?.funcoes?.nome || '',
      })))
    } catch {
      setErro('Erro ao carregar escala.')
    }
  }

  return (
    <ParoquiaGate>
      {erro ? <p style={estiloErro}>{erro}</p>
        : escala.length === 0 ? <p>Sem escalações cadastradas ainda.</p>
          : (
            <main style={estiloCentralizado}>
              <h1>Minha Escala</h1>
              <ul style={estiloLista}>
                {escala.map((e, i) => (
                  <li key={i} style={estiloItem}>
                    <strong>{e.nome}</strong> — {e.funcao} — {e.data}
                  </li>
                ))}
              </ul>
            </main>
          )}
    </SessionGate>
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
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
