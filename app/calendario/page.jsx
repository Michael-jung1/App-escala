'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useState } from 'react'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, garantirSessaoAnonima } from '@/lib/auth'
import ParoquiaGate from '../components/paroquia-gate'

export default function Calendario() {
  const [items, setItems] = useState([])
  const [erro, setErro] = useState('')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let montado = true
    async function carregar() {
      // Garante sessão anônima para que a RPC (role authenticated) não retorne 401.
      try {
        await garantirSessaoAnonima()
      } catch (err) {
        console.error('[Calendario] sessão anônima falhou:', err)
        if (montado) { setErro('Não foi possível entrar na paróquia. Tente novamente.'); setLoading(false) }
        return
      }

      const sessao = obterSessaoPar()
      if (!sessao) {
        if (montado) { setLoading(false); setErro('Sessão inválida.') }
        return
      }
      try {
        const { data, error } = await supabase.rpc('obter_calendario_da_paroquia', {
          p_par_id: sessao.parId,
        })
        if (error) throw error
        if (!data?.valido) {
          setErro(data?.mensagem || 'Erro ao carregar calendário.')
          if (montado) setLoading(false)
          return
        }
        const dados = data.dados || []
        if (montado) {
          setItems(dados.map((e) => ({
            data: e.data,
            horario: e.horario || '',
            nome: e.pessoa,
            funcao: e.funcao || '',
          })))
          setLoading(false)
        }
      } catch {
        if (montado) setErro('Erro ao carregar calendário.')
        if (montado) setLoading(false)
      }
    }
    carregar()
    return () => { montado = false }
  }, [])

  if (loading) return null

  return (
    <ParoquiaGate>
      <main style={estiloCentralizado}>
        <h1>Calendário da Escala</h1>
        <table style={estiloTabela}>
          <thead>
            <tr style={estiloLinhaCabecalho}>
              <th style={estiloCelula}>Data</th>
              <th style={estiloCelula}>Horário</th>
              <th style={estiloCelula}>Pessoa</th>
              <th style={estiloCelula}>Função</th>
            </tr>
          </thead>
          <tbody>
            {items.map((e, i) => (
              <tr key={i} style={estiloLinha}>
                <td style={estiloCelula}>{e.data}</td>
                <td style={estiloCelula}>{e.horario || '—'}</td>
                <td style={estiloCelula}>{e.nome}</td>
                <td style={estiloCelula}>{e.funcao}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {items.length === 0 && !erro && <p>Sem escalações no calendário.</p>}
        {erro && <p style={estiloErro}>{erro}</p>}
      </main>
    </ParoquiaGate>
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
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
