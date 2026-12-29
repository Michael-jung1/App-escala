'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useState } from 'react'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, garantirSessaoAnonima } from '@/lib/auth'
import ParoquiaGate from '../components/paroquia-gate'

export default function Escala() {
  const [escala, setEscala] = useState([])
  const [erro, setErro] = useState('')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let montado = true
    async function carregar() {
      // Garante sessão anônima para que a RPC (role authenticated) não retorne 401.
      try {
        await garantirSessaoAnonima()
      } catch (err) {
        console.error('[Escala] sessão anônima falhou:', err)
        if (montado) { setErro('Não foi possível entrar na paróquia. Tente novamente.'); setLoading(false) }
        return
      }

      const sessao = obterSessaoPar()
      if (!sessao) {
        if (montado) { setLoading(false); setErro('Sessão inválida.') }
        return
      }
      try {
        const { data, error } = await supabase.rpc('obter_escala_da_paroquia', {
          p_par_id: sessao.parId,
        })
        if (error) throw error
        if (!data?.valido) {
          setErro(data?.mensagem || 'Erro ao carregar escala.')
          if (montado) setLoading(false)
          return
        }
        const dados = data.dados || []
        if (montado) {
          setEscala(dados.map((e) => ({
            nome: e.nome,
            data: e.data,
            horario: e.horario || '',
            funcao: e.funcao || '',
          })))
          setLoading(false)
        }
      } catch {
        if (montado) setErro('Erro ao carregar escala.')
        if (montado) setLoading(false)
      }
    }
    carregar()
    return () => { montado = false }
  }, [])

  if (loading) return null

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
                    {e.horario && <span style={estiloHorario}> {e.horario}</span>}
                  </li>
                ))}
              </ul>
            </main>
          )}
    </ParoquiaGate>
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
const estiloHorario = { fontSize: 14, color: '#6b7280', marginLeft: 8 }
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
