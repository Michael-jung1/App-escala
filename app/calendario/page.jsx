'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useState } from 'react'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, garantirSessaoAnonima } from '@/lib/auth'
import { formatarDataBR } from '@/lib/datas'
import { salvarCacheOffline, lerCacheOffline, formatarSalvoEm } from '@/lib/offline'
import ParoquiaGate from '../components/paroquia-gate'

export default function Calendario() {
  const [items, setItems] = useState([])
  const [erro, setErro] = useState('')
  const [loading, setLoading] = useState(true)
  const [filtroFuncao, setFiltroFuncao] = useState('')
  const [offline, setOffline] = useState(null)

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
          salvarCacheOffline(sessao.parId, dados)
          setOffline(null)
          setLoading(false)
        }
      } catch {
        const cache = lerCacheOffline(sessao.parId)
        if (montado && cache?.dados) {
          setItems(cache.dados.map((e) => ({
            data: e.data,
            horario: e.horario || '',
            nome: e.pessoa,
            funcao: e.funcao || '',
          })))
          setOffline({ salvoEm: cache.salvoEm })
          setErro('')
          setLoading(false)
        } else if (montado) {
          setErro('Sem internet e sem calendário salvo anteriormente.')
          setLoading(false)
        }
      }
    }
    carregar()
    return () => { montado = false }
  }, [])

  const MESES_PT = [
    'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
    'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
  ]

  function mesNomePT(iso) {
    if (!iso) return ''
    const partes = String(iso).slice(0, 7).split('-')
    const ano = Number(partes[0])
    const mes = Number(partes[1])
    if (!ano || !mes || mes < 1 || mes > 12) return String(iso)
    return `${MESES_PT[mes - 1]} / ${ano}`
  }

  const funcoes = [...new Set(items.map((e) => e.funcao).filter(Boolean))].sort()

  const itensFiltrados = items.filter((e) => !filtroFuncao || e.funcao === filtroFuncao)

  const grupos = new Map()
  itensFiltrados.forEach((e) => {
    const chave = String(e.data).slice(0, 7)
    if (!grupos.has(chave)) grupos.set(chave, [])
    grupos.get(chave).push(e)
  })

  if (loading) return null

  return (
    <ParoquiaGate>
      <main style={estiloCentralizado}>
        <h1>Calendário da Escala</h1>
        <div style={estiloFiltro}>
          <label style={estiloLabel}>Filtrar por função:</label>
          <select
            value={filtroFuncao}
            onChange={(ev) => setFiltroFuncao(ev.target.value)}
            style={estiloSelect}
          >
            <option value="">Todas</option>
            {funcoes.map((f) => (
              <option key={f} value={f}>{f}</option>
            ))}
          </select>
        </div>
        {offline && itensFiltrados.length > 0 ? (
          <p style={estiloOffline}>
            Exibindo dados offline (salvos em {formatarSalvoEm(offline.salvoEm)}).
          </p>
        )
        : itensFiltrados.length === 0 && !erro && (
          <p>Sem escalações no calendário.</p>
        )}
        {Array.from(grupos.entries()).map(([chave, itensMes]) => (
          <section key={chave} style={estiloSecao}>
            <h2 style={estiloMes}>{mesNomePT(chave)}</h2>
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
                {itensMes.map((e, i) => (
                  <tr key={`${chave}-${i}`} style={estiloLinha}>
                    <td style={estiloCelula}>{formatarDataBR(e.data)}</td>
                    <td style={estiloCelula}>{e.horario || '—'}</td>
                    <td style={estiloCelula}>{e.nome}</td>
                    <td style={estiloCelula}>{e.funcao}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        ))}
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
const estiloFiltro = {
  display: 'flex', alignItems: 'center', gap: 10, width: '100%', maxWidth: 600,
  marginBottom: 16,
}
const estiloLabel = { fontSize: 14, color: '#374151', marginRight: 6 }
const estiloSelect = {
  padding: 8, fontSize: 14, border: '1px solid #e5e5e5', borderRadius: 6,
  background: '#fff', cursor: 'pointer', minWidth: 200,
}
const estiloSecao = { width: '100%', maxWidth: 600, marginBottom: 24 }
const estiloMes = { margin: '0 0 8px 0', fontSize: 16, color: '#111827' }
const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
const estiloOffline = {
  color: '#92400e', fontSize: 13, marginBottom: 12, background: '#fef3c7',
  padding: 8, borderRadius: 4, border: '1px solid #d97706', width: '100%', maxWidth: 600,
  textAlign: 'center',
}
