'use client'

export const dynamic = 'force-dynamic'

import { useState } from 'react'
import { supabase } from '@/lib/supabase'
import ParoquiaGate from '../components/paroquia-gate'

export default function Calendario() {
  const [items, setItems] = useState([])

  async function carregar(parId) {
    const { data: igrejas } = await supabase
      .from('igrejas').select('id').eq('par_id', parId)
    const igrejaIds = igrejas?.map(i => i.id) || []
    if (igrejaIds.length === 0) { setItems([]); setLoading(false); return }

    const { data: escalacoes } = await supabase
      .from('escalacoes')
      .select('data, nome_reduzido, postos(funcoes(nome))')
      .in('postos.funcoes.igreja_id', igrejaIds)
      .order('data', { ascending: true })

    setItems((escalacoes || []).map(e => ({
      data: e.data,
      nome: e.nome_reduzido,
      funcao: e.postos?.funcoes?.nome || '',
    })))
  }

  return (
    <ParoquiaGate>
      <main style={estiloCentralizado}>
        <h1>Calendário da Escala</h1>
        <table style={estiloTabela}>
          <thead>
            <tr style={estiloLinhaCabecalho}>
              <th style={estiloCelula}>Data</th>
              <th style={estiloCelula}>Pessoa</th>
              <th style={estiloCelula}>Função</th>
            </tr>
          </thead>
          <tbody>
            {items.map((e, i) => (
              <tr key={i} style={estiloLinha}>
                <td style={estiloCelula}>{e.data}</td>
                <td style={estiloCelula}>{e.nome}</td>
                <td style={estiloCelula}>{e.funcao}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {items.length === 0 && <p>Sem escalações no calendário.</p>}
      </main>
    </SessionGate>
  )
}

const estiloCentralizado = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'flex-start', minHeight: 'calc(100vh - 56px)', fontFamily: 'system-ui, sans-serif',
  padding: 24, gap: 16,
}
const estiloTabela = { borderCollapse: 'collapse', width: '100%', maxWidth: 600 }
const estiloLinhaCabecalho = { background: '#f3f4f6' }
const estiloLinha = { borderBottom: '1px solid #e5e5e5' }
const estiloCelula = { padding: 12, textAlign: 'left', fontSize: 14, color: '#1f2937' }
