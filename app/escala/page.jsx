'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useState } from 'react'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, garantirSessaoAnonima } from '@/lib/auth'
import { formatarDataBR, hojeISO } from '@/lib/datas'
import { salvarCacheOffline, lerCacheOffline, formatarSalvoEm } from '@/lib/offline'
import ParoquiaGate from '../components/paroquia-gate'

export default function Escala() {
  const [escala, setEscala] = useState([])
  const [erro, setErro] = useState('')
  const [loading, setLoading] = useState(true)
  const [filtro, setFiltro] = useState('')
  const [offline, setOffline] = useState(null) // { salvoEm } quando exibindo dados em cache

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
          // Resposta explícita do banco (sem vínculo / paróquia desativada):
          // não usa cache offline, mantém comportamento normal.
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
          salvarCacheOffline(sessao.parId, dados)
          setOffline(null)
          setLoading(false)
        }
      } catch {
        // Falha de rede / sem internet: tenta exibir dados do cache offline.
        const cache = lerCacheOffline(sessao.parId)
        if (montado && cache?.dados) {
          setEscala(cache.dados.map((e) => ({
            nome: e.nome,
            data: e.data,
            horario: e.horario || '',
            funcao: e.funcao || '',
          })))
          setOffline({ salvoEm: cache.salvoEm })
          setErro('')
          setLoading(false)
        } else if (montado) {
          setErro('Sem internet e sem escala salva anteriormente.')
          setLoading(false)
        }
      }
    }
    carregar()
    return () => { montado = false }
  }, [])

  function normalizar(texto) {
    return String(texto || '')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
  }

  function corresponde(item, termo) {
    if (!termo) return true
    const t = normalizar(termo)
    return normalizar(item.nome).includes(t) || normalizar(item.funcao).includes(t)
  }

  const hoje = hojeISO()
  const ordenada = [...escala].sort((a, b) => a.data.localeCompare(b.data))
  const proximaData = ordenada.find((e) => e.data >= hoje)?.data
  const exibidos = escala.filter((e) => corresponde(e, filtro))

  if (loading) return null

  return (
    <ParoquiaGate>
      {erro ? <p style={estiloErro}>{erro}</p>
        : offline && escala.length > 0 ? (
          <p style={estiloOffline}>
            Exibindo dados offline (salvos em {formatarSalvoEm(offline.salvoEm)}).
          </p>
        )
        : escala.length === 0 ? <p>Sem escalações cadastradas ainda.</p>
          : (
            <main style={estiloCentralizado}>
              <h1>Minha Escala</h1>
              <input
                type="text"
                placeholder="Buscar por nome ou função"
                value={filtro}
                onChange={(ev) => setFiltro(ev.target.value)}
                style={estiloBusca}
              />
              <ul style={estiloLista}>
                {exibidos.map((e, i) => {
                  const proxima = e.data === proximaData
                  return (
                    <li key={i} style={{ ...estiloItem, ...(proxima && estiloProxima) }}>
                      {proxima && <span style={estiloBadge}>Próxima</span>}
                      <strong>{e.nome}</strong> — {e.funcao} — {formatarDataBR(e.data)}
                      {e.horario && <span style={estiloHorario}> {e.horario}</span>}
                    </li>
                  )
                })}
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
const estiloBusca = {
  width: '100%', maxWidth: 500, padding: 10, fontSize: 14, marginBottom: 12,
  border: '1px solid #e5e5e5', borderRadius: 6,
}
const estiloProxima = { background: '#fef3c7', borderLeft: '4px solid #d97706' }
const estiloBadge = { fontSize: 12, fontWeight: 700, color: '#92400e', marginRight: 8 }
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
const estiloOffline = {
  color: '#92400e', fontSize: 13, marginBottom: 12, background: '#fef3c7',
  padding: 8, borderRadius: 4, border: '1px solid #d97706', width: '100%', maxWidth: 500,
  textAlign: 'center',
}
