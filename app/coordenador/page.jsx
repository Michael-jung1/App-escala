'use client'

export const dynamic = 'force-dynamic'

import { useEffect, useRef, useState } from 'react'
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
  const [funcoes, setFuncoes] = useState([])
  const [pessoas, setPessoas] = useState([])
  const [salvando, setSalvando] = useState(false)
  const [salvoCount, setSalvoCount] = useState(0)
  const [mensagemSucesso, setMensagemSucesso] = useState('')
  const [novoNome, setNovoNome] = useState('')
  const [novoFuncao, setNovoFuncao] = useState('')
  const [novoData, setNovoData] = useState('')
  const [novoHorario, setNovoHorario] = useState('')
  // Feedback de erro em tempo real (limpo assim que o campo fica válido)
  const [erroNovoNome, setErroNovoNome] = useState('')
  const [erroNovoFuncao, setErroNovoFuncao] = useState('')
  const [erroNovoData, setErroNovoData] = useState('')
  const [erroNovoHorario, setErroNovoHorario] = useState('')
  // Funções/pessoas do período selecionado: só libera o salvamento quando carregadas
  const [dadosProntos, setDadosProntos] = useState(false)
  const [carregandoDados, setCarregandoDados] = useState(false)
  const selecaoAtual = useRef(null)
  // Criação de período em rascunho
  const [igrejas, setIgrejas] = useState([])
  const [novoMes, setNovoMes] = useState('')
  const [novaIgreja, setNovaIgreja] = useState('')
  const [criando, setCriando] = useState(false)
  const [erroPeriodo, setErroPeriodo] = useState('')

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

    const { data: vinculos, error: vinculosError } = await supabase
      .from('coordenador_igreja')
      .select('igreja_id')
      .eq('coordenador_id', coord.id)
    if (vinculosError) throw vinculosError
    return (vinculos || []).map((v) => v.igreja_id)
  }

  async function carregar() {
    try {
      setErro('')
      const igrejaIds = await buscarIgrejasVinculadas()
      if (igrejaIds.length === 0) {
        setPeriodos([])
        setIgrejas([])
        return []
      }

      const { data: listaIgrejas, error: igrejasError } = await supabase
        .from('igrejas')
        .select('id, nome')
        .in('id', igrejaIds)
        .order('nome', { ascending: true })
      if (igrejasError) throw igrejasError
      setIgrejas(listaIgrejas || [])

      const { data, error } = await supabase
        .from('periodos')
        .select('id, referencia, status, igreja_id, igrejas(nome)')
        .in('igreja_id', igrejaIds)
        .order('referencia', { ascending: true })
      if (error) throw error
      setPeriodos(data || [])
      return data || []
    } catch {
      setErro('Erro ao carregar períodos.')
      return null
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

  // Máscara numérica: permite apenas dígitos, limite de 8 (DDMMAAAA).
  // Rejeita o dígito imediatamente se formar um dia/mes/ano impossível durante a digitação.
  function formatarData(novoValor, valorAnterior) {
    const d = String(novoValor || '').replace(/\D/g, '').slice(0, 8)

    // Apagando (Backspace): permite sem restrição.
    if (d.length < String(valorAnterior || '').replace(/\D/g, '').length) {
      if (d.length <= 2) return d
      if (d.length <= 4) return d.slice(0, 2) + '/' + d.slice(2)
      return d.slice(0, 2) + '/' + d.slice(2, 4) + '/' + d.slice(4)
    }

    // 1º dígito (dia dezena): 0-3
    if (d.length >= 1 && d[0] > '3') return valorAnterior
    // 2º dígito (dia unidade): se dia dezena é 3, só 0-1; senão 0-9
    if (d.length >= 2 && d[0] === '3' && d[1] > '1') return valorAnterior
    // 3º dígito (mês dezena): 0-1
    if (d.length >= 3 && d[2] > '1') return valorAnterior
    // 4º dígito (mês unidade): se mês dezena é 1, só 0-2; senão 0-9
    if (d.length >= 4 && d[2] === '1' && d[3] > '2') return valorAnterior
    // Ano (posições 4-7): rejeita 0000-0009 e 9999; aceita 2020-2100 quando completo.
    if (d.length === 8) {
      const ano = parseInt(d.slice(4), 10)
      if (ano < 2000 || ano > 2100) return valorAnterior
    }

    if (d.length <= 2) return d
    if (d.length <= 4) return d.slice(0, 2) + '/' + d.slice(2)
    return d.slice(0, 2) + '/' + d.slice(2, 4) + '/' + d.slice(4)
  }

  // Máscara numérica: permite apenas dígitos, limite de 4 (HHMM).
  // Rejeita o dígito imediatamente se formar hora/minuto impossível durante a digitação.
  function formatarHorario(novoValor, valorAnterior) {
    const h = String(novoValor || '').replace(/\D/g, '').slice(0, 4)

    // Apagando (Backspace): permite sem restrição.
    if (h.length < String(valorAnterior || '').replace(/\D/g, '').length) {
      if (h.length <= 2) return h
      return h.slice(0, 2) + ':' + h.slice(2)
    }

    // 1º dígito (hora dezena): 0-2
    if (h.length >= 1 && h[0] > '2') return valorAnterior
    // 2º dígito (hora unidade): se 0 ou 1, 0-9; se 2, 0-3
    if (h.length >= 2 && h[0] === '2' && h[1] > '3') return valorAnterior
    // 3º dígito (minuto dezena): 0-5
    if (h.length >= 3 && h[2] > '5') return valorAnterior

    if (h.length <= 2) return h
    return h.slice(0, 2) + ':' + h.slice(2)
  }

  function validarCamposLinha(l) {
    const dataValidacao = parsearDataValida(l.data)
    const horarioValidacao = validarHorario(l.horario)
    const erros = []
    if (!l.nome) erros.push('nome ausente')
    if (!l.funcao) erros.push('função ausente')
    if (!dataValidacao.valido) erros.push(`data inválida: "${l.data}"`)
    if (!horarioValidacao.valido) erros.push(`horário inválido: "${l.horario}"`)
    return { iso: dataValidacao.iso, valido: erros.length === 0, erros }
  }

  function revalidarLinha(i, campo, valor) {
    setPreview((prev) =>
      prev.map((x, j) => {
        if (j !== i) return x
        const novo = { ...x, [campo]: valor }
        const v = validarCamposLinha(novo)
        return { ...novo, ...v }
      })
    )
    setErroCritico((prev) => prev.some((x) => !x.valido))
  }

  // Valida um campo da linha manual e retorna a mensagem de erro (ou '' se valido).
  function validarCampoManual(campo, valor) {
    if (campo === 'nome') return valor ? '' : 'nome obrigatório'
    if (campo === 'funcao') return valor ? '' : 'função obrigatória'
    if (campo === 'data') {
      if (!valor) return 'data obrigatória'
      const dv = parsearDataValida(valor)
      return dv.valido ? '' : 'data inválida'
    }
    if (campo === 'horario') {
      if (!valor) return 'horário obrigatório'
      const hv = validarHorario(valor)
      return hv.valido ? '' : 'horário inválido'
    }
    return ''
  }

  function separarNome(nomeCompleto) {
    const partes = String(nomeCompleto || '').trim().split(/\s+/).filter(Boolean)
    if (partes.length === 0) return { primeiro_nome: '', inicial_sobrenome: null }
    if (partes.length === 1) return { primeiro_nome: partes[0], inicial_sobrenome: null }
    const primeiro_nome = partes[0]
    const ultimo = partes[partes.length - 1]
    const inicial_sobrenome = ultimo.slice(0, 1).toUpperCase() + '.'
    return { primeiro_nome, inicial_sobrenome }
  }

  async function processarArquivo(arquivoSelecionado) {
    setErro('')
    setPreview([])
    setAvisos([])
    setErroCritico(false)
    setEditandoIndex(null)
    setNovoNome('')
    setNovoFuncao('')
    setNovoData('')
    setNovoHorario('')
    setMensagemSucesso('')
    setSalvoCount(0)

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

  const [editandoIndex, setEditandoIndex] = useState(null)
  const [editandoCampo, setEditandoCampo] = useState('')

  function editarLinha(index, campo) {
    setEditandoIndex(index)
    setEditandoCampo(campo)
  }

  function cancelarEdicao() {
    setEditandoIndex(null)
    setEditandoCampo('')
  }

  function removerLinha(index) {
    setPreview((prev) => prev.filter((_, i) => i !== index))
    setAvisos((prev) => prev.filter((a) => !String(a).startsWith(`Linha ${index + 1}:`)))
    setEditandoIndex(null)
  }

  function adicionarLinha() {
    const nova = {
      linha: preview.length > 0 ? Math.max(...preview.map((l) => l.linha)) + 1 : 1,
      nome: '',
      funcao: '',
      data: '',
      iso: '',
      horario: '',
      valido: false,
      erros: ['nome ausente', 'função ausente', 'data inválida'],
      nova: true,
    }
    setPreview([...preview, nova])
    setErroCritico(true)
  }

  function adicionarLinhaManual() {
    const dataValidacao = parsearDataValida(novoData)
    const horarioValidacao = validarHorario(novoHorario)
    const erros = []
    if (!novoNome) erros.push('nome ausente')
    if (!novoFuncao) erros.push('função ausente')
    if (!dataValidacao.valido) erros.push('data inválida')
    if (!horarioValidacao.valido) erros.push('horário inválido')

    if (erros.length > 0) {
      // Feedback já é mostrado em tempo real ao lado de cada input; não acumula em Avisos.
      return
    }

    const nova = {
      linha: preview.length > 0 ? Math.max(...preview.map((l) => l.linha)) + 1 : 1,
      nome: novoNome,
      funcao: novoFuncao,
      data: novoData,
      iso: dataValidacao.iso,
      horario: horarioValidacao.valor,
      valido: erros.length === 0,
      erros,
      nova: true,
    }
    setPreview([...preview, nova])
    setErroCritico(preview.some((l) => !l.valido) || !nova.valido)
    setNovoNome('')
    setNovoFuncao('')
    setNovoData('')
    setNovoHorario('')
  }

  async function selecionarPeriodo(id, lista = periodos) {
    selecaoAtual.current = id
    setPeriodoSelecionado(id)
    setFuncoes([])
    setPessoas([])
    setDadosProntos(false)
    setCarregandoDados(false)
    setErro('')
    if (!id) return

    const igrejaId = lista.find((p) => p.id === id)?.igreja_id
    if (!igrejaId) {
      setErro('Período sem igreja vinculada.')
      return
    }

    setCarregandoDados(true)
    try {
      const [fRes, pRes] = await Promise.all([
        supabase
          .from('funcoes')
          .select('id, nome')
          .eq('igreja_id', igrejaId)
          .order('nome', { ascending: true }),
        supabase
          .from('pessoas')
          .select('id, primeiro_nome, inicial_sobrenome')
          .eq('igreja_id', igrejaId)
          .order('primeiro_nome', { ascending: true }),
      ])
      if (selecaoAtual.current !== id) return // outra seleção foi feita nesse meio tempo
      if (fRes.error) throw fRes.error
      if (pRes.error) throw pRes.error
      setFuncoes(fRes.data || [])
      setPessoas((pRes.data || []).map((p) => ({
        id: p.id,
        primeiro_nome: p.primeiro_nome,
        inicial_sobrenome: p.inicial_sobrenome,
        nomeExibicao: p.inicial_sobrenome
          ? `${p.primeiro_nome} ${p.inicial_sobrenome}.`
          : p.primeiro_nome,
      })))
      setDadosProntos(true)
    } catch {
      if (selecaoAtual.current === id) setErro('Erro ao carregar funções e pessoas da igreja.')
    } finally {
      if (selecaoAtual.current === id) setCarregandoDados(false)
    }
  }

  async function criarPeriodo() {
    setErroPeriodo('')
    const referencia = novoMes.trim()
    const igrejaId = igrejas.length === 1 ? igrejas[0].id : novaIgreja
    if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(referencia)) {
      setErroPeriodo('Informe o mês no formato AAAA-MM (ex.: 2027-03).')
      return
    }
    if (!igrejaId) {
      setErroPeriodo('Escolha a igreja.')
      return
    }

    setCriando(true)
    try {
      // Qualquer status conta: um rascunho de mês já publicado falharia ao publicar.
      const { data: existentes, error: buscaError } = await supabase
        .from('periodos')
        .select('status')
        .eq('igreja_id', igrejaId)
        .eq('referencia', referencia)
        .limit(1)
      if (buscaError) throw buscaError
      if (existentes?.length) {
        setErroPeriodo(`Já existe o período ${referencia} (${existentes[0].status}) nesta igreja.`)
        return
      }

      const { data: novo, error } = await supabase
        .from('periodos')
        .insert({ igreja_id: igrejaId, referencia, status: 'rascunho' })
        .select('id')
        .single()
      if (error) throw error

      setNovoMes('')
      setMensagemSucesso('')
      const lista = await carregar()
      if (lista) await selecionarPeriodo(novo.id, lista)
    } catch (err) {
      setErroPeriodo(
        err?.code === '23505'
          ? `Já existe o período ${referencia} nesta igreja.`
          : 'Erro ao criar o período.'
      )
    } finally {
      setCriando(false)
    }
  }

  async function salvarRascunho() {
    if (!periodoSelecionado || !dadosProntos) return
    if (erroCritico || preview.some((l) => !l.valido)) return

    const periodo = periodos.find((p) => p.id === periodoSelecionado)
    if (!periodo || periodo.status !== 'rascunho') return

    const igrejaId = periodo.igreja_id
    if (!igrejaId) {
      setErro('Período sem igreja vinculada.')
      return
    }

    // Map de funções da igreja (normalizado por caixa/acento)
    const funcaoPorNome = new Map()
    funcoes.forEach((f) => funcaoPorNome.set(normalizarCabecalho(f.nome), f))

    // Map de pessoas da igreja (normalizado por nome exibição)
    const pessoaPorNome = new Map()
    pessoas.forEach((p) => pessoaPorNome.set(normalizarCabecalho(p.nomeExibicao), p))

    // Confere todas as funções antes da primeira gravação (evita salvamento parcial)
    const faltando = [...new Set(
      preview
        .filter((l) => !funcaoPorNome.has(normalizarCabecalho(l.funcao)))
        .map((l) => l.funcao)
    )]
    if (faltando.length > 0) {
      setMensagemSucesso('')
      setErro(`Função não encontrada nesta igreja: ${faltando.join(', ')}. Nada foi salvo.`)
      return
    }

    // Map local de postos já criados/encontrados neste salvamento
    const postoCache = new Map()

    setSalvando(true)
    setErro('')
    setMensagemSucesso('')
    let salvoCount = 0

    try {
      for (const linha of preview) {
        if (!linha.valido) continue

        // 1. Casar/criar pessoa
        const { primeiro_nome, inicial_sobrenome } = separarNome(linha.nome)
        const chavePessoa = normalizarCabecalho(
          inicial_sobrenome ? `${primeiro_nome} ${inicial_sobrenome}.` : primeiro_nome
        )
        let pessoaId = pessoaPorNome.get(chavePessoa)?.id
        if (!pessoaId) {
          const { data: pData, error: pErr } = await supabase
            .from('pessoas')
            .insert({ igreja_id: igrejaId, primeiro_nome, inicial_sobrenome })
            .select('id')
            .single()
          if (pErr) throw pErr
          pessoaId = pData.id
          pessoaPorNome.set(chavePessoa, { id: pessoaId, primeiro_nome, inicial_sobrenome, nomeExibicao: linha.nome })
        }

        // 2. Casar função
        const funcao = funcaoPorNome.get(normalizarCabecalho(linha.funcao))

        // 3. Reaproveitar/criar posto (periodo_id, funcao_id, horario)
        const horario = linha.horario || null
        const chavePosto = `${funcao.id}|${horario || ''}`
        let postoId = postoCache.get(chavePosto)
        if (!postoId) {
          let q = supabase
            .from('postos')
            .select('id')
            .eq('periodo_id', periodoSelecionado)
            .eq('funcao_id', funcao.id)
          if (horario) {
            q = q.eq('horario', horario)
          } else {
            q = q.is('horario', null)
          }
          const { data: pExistente, error: pErr } = await q.maybeSingle()
          if (pErr) throw pErr
          if (pExistente) {
            postoId = pExistente.id
          } else {
            const { data: pNovo, error: pInserirErr } = await supabase
              .from('postos')
              .insert({
                periodo_id: periodoSelecionado,
                funcao_id: funcao.id,
                horario,
                ordem: 0,
              })
              .select('id')
              .single()
            if (pInserirErr) throw pInserirErr
            postoId = pNovo.id
          }
          postoCache.set(chavePosto, postoId)
        }

        // 4. Inserir escalação
        const { error: eErr } = await supabase
          .from('escalacoes')
          .insert({
            posto_id: postoId,
            data: linha.iso,
            pessoa_id: pessoaId,
            nome_reduzido: linha.nome,
          })
        if (eErr) throw eErr

        salvoCount++
      }

      setSalvoCount(salvoCount)
      setMensagemSucesso(`${salvoCount} escalação(ões) salva(s) no período "${periodo.referencia}".`)
      setPreview([])
      setAvisos([])
      setErroCritico(false)
    } catch (err) {
      setErro(err.message || 'Erro ao salvar rascunho.')
    } finally {
      setSalvando(false)
    }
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
      if (selecaoAtual.current === id) await selecionarPeriodo(null)
      setMensagemSucesso('')
      await carregar()
    } catch {
      setErro('Erro ao publicar período.')
    }
  }

  useEffect(() => {
    carregar()
  }, [])

  if (loading) return null

  const temRascunho = periodos.some((p) => p.status === 'rascunho')

  let motivoBloqueio = ''
  if (!periodoSelecionado) motivoBloqueio = 'Escolha um período em rascunho para salvar.'
  else if (carregandoDados) motivoBloqueio = 'Carregando funções e pessoas da igreja...'
  else if (!dadosProntos) motivoBloqueio = 'Não foi possível carregar os dados. Selecione o período novamente.'
  else if (erroCritico || preview.some((l) => !l.valido)) motivoBloqueio = 'Corrija as linhas inválidas antes de salvar.'
  const salvarDesativado = salvando || preview.length === 0 || motivoBloqueio !== ''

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
          onChange={(ev) => selecionarPeriodo(ev.target.value || null)}
          disabled={salvando}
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
      {!temRascunho && (
        <p style={estiloResumo}>Não há período em rascunho. Crie um abaixo.</p>
      )}
      {igrejas.length === 0 ? (
        <p style={estiloResumo}>Nenhuma igreja vinculada à sua conta.</p>
      ) : (
        <div style={estiloNovoPeriodo}>
          <h3 style={estiloTituloNovaLinha}>Criar período em rascunho</h3>
          <div style={estiloFormNovaLinha}>
            <input
              type="month"
              aria-label="Mês do período"
              placeholder="AAAA-MM"
              value={novoMes}
              onChange={(ev) => { setNovoMes(ev.target.value); setErroPeriodo('') }}
              style={estiloInputNovaLinha}
            />
            {igrejas.length > 1 && (
              <select
                aria-label="Igreja do período"
                value={novaIgreja}
                onChange={(ev) => { setNovaIgreja(ev.target.value); setErroPeriodo('') }}
                style={estiloSelect}
              >
                <option value="">Escolha a igreja</option>
                {igrejas.map((ig) => (
                  <option key={ig.id} value={ig.id}>{ig.nome}</option>
                ))}
              </select>
            )}
            <button
              onClick={criarPeriodo}
              disabled={criando || salvando}
              style={estiloBotaoAdicionarLinha}
            >
              {criando ? 'Criando...' : 'Criar rascunho'}
            </button>
          </div>
          {erroPeriodo && <span style={estiloErroCampo}>{erroPeriodo}</span>}
        </div>
      )}
      {mensagemSucesso && <p style={estiloSucesso}>{mensagemSucesso}</p>}
      {salvoCount > 0 && (
        <p style={estiloResumo}>{salvoCount} escalação(ões) salva(s) nesta sessão.</p>
      )}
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
                <th style={estiloCelulaPreview}>Ações</th>
              </tr>
            </thead>
            <tbody>
              {preview.map((l, i) => {
                const editando = editandoIndex === i
                return (
                  <tr key={l.linha} style={estiloLinhaPreview}>
                    <td style={estiloCelulaPreview}>{l.linha}</td>
                    <td style={estiloCelulaPreview}>
                      {editando && editandoCampo === 'nome' ? (
                        <input
                          autoFocus
                          value={l.nome}
                          onChange={(ev) => {
                            const v = ev.target.value
                            setPreview((prev) =>
                              prev.map((x, j) => (j === i ? { ...x, nome: v } : x))
                            )
                          }}
                          style={estiloInputEdicao}
                        />
                      ) : (
                        l.nome
                      )}
                    </td>
                    <td style={estiloCelulaPreview}>
                      {editando && editandoCampo === 'funcao' ? (
                        <input
                          value={l.funcao}
                          onChange={(ev) => {
                            const v = ev.target.value
                            setPreview((prev) =>
                              prev.map((x, j) => (j === i ? { ...x, funcao: v } : x))
                            )
                          }}
                          style={estiloInputEdicao}
                        />
                      ) : (
                        l.funcao
                      )}
                    </td>
                    <td style={estiloCelulaPreview}>
                      {editando && editandoCampo === 'data' ? (
                        <input
                          value={l.data}
                          onChange={(ev) => {
                            revalidarLinha(i, 'data', formatarData(ev.target.value, l.data))
                          }}
                          maxLength={10}
                          inputMode="numeric"
                          placeholder="DD/MM/AAAA"
                          style={estiloInputEdicao}
                        />
                      ) : (
                        l.data
                      )}
                    </td>
                    <td style={estiloCelulaPreview}>
                      {editando && editandoCampo === 'horario' ? (
                        <input
                          value={l.horario}
                          onChange={(ev) => {
                            revalidarLinha(i, 'horario', formatarHorario(ev.target.value, l.horario))
                          }}
                          maxLength={5}
                          inputMode="numeric"
                          placeholder="HH:MM"
                          style={estiloInputEdicao}
                        />
                      ) : (
                        l.horario || '—'
                      )}
                    </td>
                    <td style={estiloCelulaPreview}>
                      {l.valido ? (
                        <span style={estiloStatusValido}>Válida</span>
                      ) : (
                        <span style={estiloStatusInvalido}>Inválida</span>
                      )}
                    </td>
                    <td style={estiloCelulaPreview}>
                      {editando ? (
                        <>
                          <button
                            disabled={!l.valido}
                            onClick={() => {
                              // Revalida a linha editada
                              const dataValidacao = parsearDataValida(l.data)
                              const horarioValidacao = validarHorario(l.horario)
                              const erros = []
                              if (!l.nome) erros.push('nome ausente')
                              if (!l.funcao) erros.push('função ausente')
                              if (!dataValidacao.valido) erros.push(`data inválida: "${l.data}"`)
                              if (!horarioValidacao.valido)
                                erros.push(`horário inválido: "${l.horario}"`)
                              setPreview((prev) =>
                                prev.map((x, j) =>
                                  j === i
                                    ? { ...x, iso: dataValidacao.iso, valido: erros.length === 0, erros }
                                    : x
                                )
                              )
                              setErroCritico(
                                preview
                                  .map((x, idx) =>
                                    idx === i ? { ...x, valido: erros.length === 0 } : x
                                  )
                                  .some((x) => !x.valido)
                              )
                              setEditandoIndex(null)
                            }}
                            style={estiloBotaoSalvarLinha}
                          >
                            OK
                          </button>
                          <button
                            onClick={() => cancelarEdicao()}
                            style={{ ...estiloBotaoSalvarLinha, background: '#6b7280' }}
                          >
                            Cancelar
                          </button>
                        </>
                      ) : (
                        <>
                          <button
                            onClick={() => editarLinha(i, 'nome')}
                            style={estiloBotaoAcao}
                          >
                            Editar
                          </button>
                          <button
                            onClick={() => editarLinha(i, 'funcao')}
                            style={estiloBotaoAcao}
                          >
                            Editar função
                          </button>
                          <button
                            onClick={() => removerLinha(i)}
                            style={{ ...estiloBotaoAcao, background: '#dc2626' }}
                          >
                            Remover
                          </button>
                        </>
                      )}
                    </td>
                  </tr>
                )
              })}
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
          <section style={estiloNovaLinha}>
            <h3 style={estiloTituloNovaLinha}>Adicionar linha manualmente</h3>
            <div style={estiloFormNovaLinha}>
              <input
                placeholder="Nome"
                value={novoNome}
                onChange={(ev) => {
                  const v = ev.target.value
                  setNovoNome(v)
                  setErroNovoNome(validarCampoManual('nome', v))
                }}
                style={estiloInputNovaLinha}
              />
              <input
                placeholder="Função"
                value={novoFuncao}
                onChange={(ev) => {
                  const v = ev.target.value
                  setNovoFuncao(v)
                  setErroNovoFuncao(validarCampoManual('funcao', v))
                }}
                style={estiloInputNovaLinha}
              />
              <input
                placeholder="Data (DD/MM/AAAA)"
                value={novoData}
                onChange={(ev) => {
                  const v = formatarData(ev.target.value, novoData)
                  setNovoData(v)
                  setErroNovoData(validarCampoManual('data', v))
                }}
                maxLength={10}
                inputMode="numeric"
                style={estiloInputNovaLinha}
              />
              <input
                placeholder="Horário (HH:MM)"
                value={novoHorario}
                onChange={(ev) => {
                  const v = formatarHorario(ev.target.value, novoHorario)
                  setNovoHorario(v)
                  setErroNovoHorario(validarCampoManual('horario', v))
                }}
                maxLength={5}
                inputMode="numeric"
                style={estiloInputNovaLinha}
              />
              {erroNovoNome && <span style={estiloErroCampo}>{erroNovoNome}</span>}
              {erroNovoFuncao && <span style={estiloErroCampo}>{erroNovoFuncao}</span>}
              {erroNovoData && <span style={estiloErroCampo}>{erroNovoData}</span>}
              {erroNovoHorario && <span style={estiloErroCampo}>{erroNovoHorario}</span>}
              <button
                disabled={!!(erroNovoNome || erroNovoFuncao || erroNovoData || erroNovoHorario)}
                onClick={adicionarLinhaManual}
                style={estiloBotaoAdicionarLinha}
              >
                Adicionar
              </button>
            </div>
          </section>
          <button
            onClick={salvarRascunho}
            disabled={salvarDesativado}
            style={salvarDesativado
              ? { ...estiloBotaoSalvar, opacity: 0.5, cursor: 'not-allowed' }
              : estiloBotaoSalvar}
          >
            {salvando ? 'Salvando...' : 'Salvar no período rascunho'}
          </button>
          {motivoBloqueio && <p style={estiloResumo}>{motivoBloqueio}</p>}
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
const estiloErroCampo = { color: '#dc2626', fontSize: 11, marginTop: 2, display: 'block' }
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
const estiloNovoPeriodo = { marginBottom: 12 }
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
const estiloSucesso = { color: '#15803d', fontSize: 14, marginTop: 8, fontWeight: 600 }
const estiloInputEdicao = {
  width: '100%', padding: 4, fontSize: 13, border: '1px solid #0f62fe', borderRadius: 4,
  boxSizing: 'border-box',
}
const estiloBotaoSalvarLinha = {
  padding: '2px 8px', fontSize: 12, cursor: 'pointer', background: '#0f62fe', color: '#fff',
  border: 'none', borderRadius: 4, marginRight: 4,
}
const estiloBotaoAcao = {
  padding: '2px 8px', fontSize: 12, cursor: 'pointer', background: '#6b7280', color: '#fff',
  border: 'none', borderRadius: 4, marginRight: 4,
}
const estiloNovaLinha = {
  marginTop: 16, padding: 12, border: '1px solid #e5e5e5', borderRadius: 8,
  background: '#fff',
}
const estiloTituloNovaLinha = { margin: '0 0 8px 0', fontSize: 14, color: '#111827' }
const estiloFormNovaLinha = { display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'flex-end' }
const estiloInputNovaLinha = {
  padding: 6, fontSize: 13, border: '1px solid #e5e5e5', borderRadius: 4, minWidth: 90,
}
const estiloBotaoAdicionarLinha = {
  padding: '6px 12px', fontSize: 13, cursor: 'pointer', background: '#0f62fe', color: '#fff',
  border: 'none', borderRadius: 4,
}
const estiloBotaoSalvar = {
  padding: '10px 20px', fontSize: 14, cursor: 'pointer', background: '#0f62fe', color: '#fff',
  border: 'none', borderRadius: 6, fontWeight: 600, marginTop: 12,
}
