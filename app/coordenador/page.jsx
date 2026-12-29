'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useState } from 'react'
import { supabase } from '@/lib/supabase'
import { parseDataBRParaISO } from '@/lib/datas'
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
  const [arquivo, setArquivo] = useState(null)
  const [periodoSelecionado, setPeriodoSelecionado] = useState(null)
  const [preview, setPreview] = useState([])
  const [avisos, setAvisos] = useState([])
  const [erroCritico, setErroCritico] = useState(false)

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

  function normalizarCabecalho(texto) {
    return String(texto || '')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
      .trim()
  }

  function detectarSeparador(linha) {
    const pontoVirgula = (linha.match(/;/g) || []).length
    const virgula = (linha.match(/,/g) || []).length
    return pontoVirgula >= virgula ? ';' : ','
  }

  function parsearCampo(campo) {
    let c = String(campo || '').trim()
    if (c.startsWith('"') && c.endsWith('"') && c.length >= 2) {
      c = c.slice(1, -1)
    }
    return c
  }

  function parsearDataValida(dataBr) {
    const iso = parseDataBRParaISO(dataBr)
    if (!iso) return { valido: false, iso: '' }
    // Validação de data real (rejeita 31/02/2026 etc.)
    const [ano, mes, dia] = iso.split('-').map(Number)
    const d = new Date(Date.UTC(ano, mes - 1, dia))
    if (d.getUTCFullYear() !== ano || d.getUTCMonth() !== mes - 1 || d.getUTCDate() !== dia) {
      return { valido: false, iso: '' }
    }
    return { valido: true, iso }
  }

  function validarHorario(h) {
    if (!h) return { valido: true, valor: '' }
    return { valido: /^([01]\d|2[0-3]):[0-5]\d$/.test(h), valor: h }
  }

  async function processarArquivo(arquivoSelecionado) {
    setErro('')
    setPreview([])
    setAvisos([])
    setErroCritico(false)

    const leitor = new FileReader()
    leitor.onload = (ev) => {
      try {
        let texto = ev.target.result || ''
        // Remove BOM UTF-8 comum em CSV do Excel BR
        if (texto.charCodeAt(0) === 0xfeff) {
          texto = texto.slice(1)
        }

        const linhas = texto.split(/\r?\n/).filter((l) => l.trim() !== '')
        if (linhas.length < 2) {
          setErro('CSV vazio ou só com cabeçalho.')
          return
        }

        const separador = detectarSeparador(linhas[0])
        const cabecalhoBruto = linhas[0].split(separador).map(parsearCampo)
        const cabecalho = cabecalhoBruto.map(normalizarCabecalho)

        const idxNome = cabecalho.indexOf('nome')
        const idxFuncao = cabecalho.indexOf('funcao')
        const idxData = cabecalho.indexOf('data')
        const idxHorario = cabecalho.indexOf('horario')

        if (idxNome < 0 || idxFuncao < 0 || idxData < 0) {
          setErro('Cabeçalho inválido. Esperado: nome;funcao;data (e opcionalmente horario).')
          return
        }

        const linhasPreview = []
        const listaAvisos = []
        let temErroCritico = false

        linhas.slice(1).forEach((linha, i) => {
          const numLinha = i + 2
          const campos = linha.split(separador).map(parsearCampo)
          const nome = campos[idxNome] || ''
          const funcao = campos[idxFuncao] || ''
          const dataBr = campos[idxData] || ''
          const horarioBruto = campos[idxHorario] !== undefined ? campos[idxHorario] : ''

          const errosLinha = []
          if (!nome) errosLinha.push('nome ausente')
          if (!funcao) errosLinha.push('função ausente')

          const dataValidacao = parsearDataValida(dataBr)
          if (!dataValidacao.valido) errosLinha.push(`data inválida: "${dataBr}"`)

          const horarioValidacao = validarHorario(horarioBruto)
          if (!horarioValidacao.valido) errosLinha.push(`horário inválido: "${horarioBruto}" (esperado HH:MM)`)

          if (errosLinha.length > 0) {
            temErroCritico = true
            listaAvisos.push(`Linha ${numLinha}: ${errosLinha.join(', ')}`)
          }

          linhasPreview.push({
            linha: numLinha,
            nome,
            funcao,
            data: dataBr,
            iso: dataValidacao.iso,
            horario: horarioValidacao.valor,
            valido: errosLinha.length === 0,
            erros: errosLinha,
          })
        })

        setPreview(linhasPreview)
        setAvisos(listaAvisos)
        setErroCritico(temErroCritico)
      } catch {
        setErro('Não foi possível ler o arquivo CSV.')
      }
    }
    leitor.readAsText(arquivoSelecionado, 'UTF-8')
  }

  async function publicar(id) {
    if (!window.confirm('Deseja mesmo publicar este período? Isso substituirá a escala já publicada.')) {
      return
    }
    try {
      setErro('')
      const { data, error } = await supabase.rpc('publicar_periodo', {
        p_periodo_id: id,
      })
      if (error) throw error
      if (!data?.valido) {
        setErro(data?.mensagem || 'Não foi possível publicar o período.')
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

      <section style={estiloImportacao}>
      <h2 style={estiloTituloSecao}>Importar escala (CSV)</h2>
      <input
        type="file"
        accept=".csv"
        onChange={(ev) => {
          const f = ev.target.files?.[0] || null
          setArquivo(f)
          if (f) processarArquivo(f)
          else { setPreview([]); setAvisos([]); setErroCritico(false) }
        }}
        style={estiloInputArquivo}
      />
      <div style={estiloSelecaoPeriodo}>
        <label style={estiloLabel}>Período (rascunho):</label>
        <select
          value={periodoSelecionado || ''}
          onChange={(ev) => setPeriodoSelecionado(ev.target.value || null)}
          style={estiloSelect}
        >
          <option value="">Escolha um período</option>
          {periodos
            .filter((p) => p.status === 'rascunho')
            .map((p) => (
              <option key={p.id} value={p.id}>{p.referencia} — {p.igrejas?.nome || ''}</option>
            ))}
        </select>
      </div>
      {preview.length > 0 && (
        <>
          <p style={estiloResumo}>
            {preview.length} linha(s) lida(s) — {preview.filter((l) => l.valido).length} válida(s)
          </p>
          <table style={estiloTabelaPreview}>
            <thead>
              <tr style={estiloLinhaCabecalho}>
                <th style={estiloCelulaPreview}>Linha</th>
                <th style={estiloCelulaPreview}>Nome</th>
                <th style={estiloCelulaPreview}>Função</th>
                <th style={estiloCelulaPreview}>Data</th>
                <th style={estiloCelulaPreview}>Horário</th>
                <th style={estiloCelulaPreview}>Status</th>
              </tr>
            </thead>
            <tbody>
              {preview.map((l) => (
                <tr key={l.linha} style={estiloLinhaPreview}>
                  <td style={estiloCelulaPreview}>{l.linha}</td>
                  <td style={estiloCelulaPreview}>{l.nome}</td>
                  <td style={estiloCelulaPreview}>{l.funcao}</td>
                  <td style={estiloCelulaPreview}>{l.data}</td>
                  <td style={estiloCelulaPreview}>{l.horario || '—'}</td>
                  <td style={estiloCelulaPreview}>
                    {l.valido ? <span style={estiloStatusValido}>Válida</span> : <span style={estiloStatusInvalido}>Inválida</span>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {avisos.length > 0 && (
            <div style={estiloAvisos}>
              <strong style={estiloTituloAvisos}>Avisos / erros:</strong>
              <ul style={estiloListaAvisos}>
                {avisos.map((a, i) => (
                  <li key={i} style={estiloItemAviso}>{a}</li>
                ))}
              </ul>
            </div>
          )}
          <button
            onClick={() => {
              // Confirma a prévia; a gravação efetiva fica para a sub-etapa 7.5.
              setErro('Prévia confirmada. A gravação no banco será implementada na próxima etapa.')
            }}
            disabled={erroCritico || preview.length === 0 || preview.some((l) => !l.valido) || !periodoSelecionado}
            style={estiloBotaoConfirmar}
          >
            Confirmar prévia
          </button>
        </>
      )}
    </section>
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
const estiloImportacao = {
  marginTop: 32, width: '100%', maxWidth: 700, padding: 20, border: '1px solid #e5e5e5',
  borderRadius: 8, background: '#fafafa',
}
const estiloTituloSecao = { margin: '0 0 12px 0', fontSize: 18, color: '#111827' }
const estiloInputArquivo = {
  display: 'block', width: '100%', maxWidth: 400, padding: 8, fontSize: 14,
  border: '1px solid #e5e5e5', borderRadius: 6, marginBottom: 12,
}
const estiloSelecaoPeriodo = {
  display: 'flex', alignItems: 'center', gap: 10, width: '100%', maxWidth: 500, marginBottom: 12,
}
const estiloLabel = { fontSize: 14, color: '#374151', marginRight: 6 }
const estiloSelect = {
  padding: 8, fontSize: 14, border: '1px solid #e5e5e5', borderRadius: 6,
  background: '#fff', cursor: 'pointer', minWidth: 220,
}
const estiloResumo = { fontSize: 14, color: '#374151', margin: '8px 0 12px 0' }
const estiloTabelaPreview = { borderCollapse: 'collapse', width: '100%', marginBottom: 12 }
const estiloLinhaCabecalho = { background: '#f3f4f6' }
const estiloCelulaPreview = { padding: 8, textAlign: 'left', fontSize: 13, borderBottom: '1px solid #e5e5e5', color: '#1f2937' }
const estiloLinhaPreview = { borderBottom: '1px solid #e5e5e5' }
const estiloStatusValido = { color: '#15803d', fontSize: 12, fontWeight: 600 }
const estiloStatusInvalido = { color: '#dc2626', fontSize: 12, fontWeight: 600 }
const estiloAvisos = {
  maxHeight: 160, overflowY: 'auto', border: '1px solid #fca5a5', borderRadius: 6,
  padding: 10, background: '#fef2f2', marginBottom: 12,
}
const estiloTituloAvisos = { fontSize: 13, color: '#991b1b', display: 'block', marginBottom: 6 }
const estiloListaAvisos = { margin: 0, paddingLeft: 18, fontSize: 13, color: '#7f1d1d' }
const estiloItemAviso = { marginBottom: 4 }
const estiloBotaoConfirmar = {
  padding: '8px 16px', fontSize: 14, cursor: 'pointer', background: '#0f62fe', color: '#fff',
  border: 'none', borderRadius: 6, fontWeight: 500,
}
