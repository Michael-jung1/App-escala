'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, limparSessaoPar, garantirSessaoAnonima } from '@/lib/auth'

// Valida no banco, via função SECURITY DEFINER, se o escala_par_id salvo no
// localStorage realmente existe e está ativo. Sem isso, um usuário poderia
// falsificar o localStorage e acessar /escala ou /calendario sem jamais ter
// informado o código da paróquia na tela inicial.
export default function ParoquiaGate({ children }) {
  const router = useRouter()
  const [ready, setReady] = useState(false)
  const [bloqueado, setBloqueado] = useState(false)
  const [erro, setErro] = useState('')

  function ehErroDeRede(err) {
    if (!navigator.onLine) return true
    const msg = String(err?.message || err || '')
    return /Failed to fetch|network|TypeError/i.test(msg)
  }

  // Se está offline (ou erro de rede) e já há sessão de paróquia local, não
  // invalida a sessão nem redireciona: deixa a página renderizar com o cache
  // offline. Só bloqueia/redireciona quando o servidor realmente responde que a
  // paróquia expirou ou foi invalidada.
  function podeUsarCache(sessao) {
    return !!sessao
  }

  useEffect(() => {
    let montado = true
    async function verificar() {
      const sessao = obterSessaoPar()
      if (!sessao) {
        // Sem par salvo: não é necessário criar sessão anônima. Redireciona.
        if (montado) { setBloqueado(true); setReady(true) }
        return
      }
      try {
        // Garante sessão anônima para que a RPC (role authenticated) não retorne 401.
        await garantirSessaoAnonima()
      } catch (err) {
        console.error('[ParoquiaGate] sessão anônima falhou:', err)
        if (montado && ehErroDeRede(err) && podeUsarCache(sessao)) {
          // Sem rede mas há sessão local: deixa usar cache offline.
          setReady(true)
          setBloqueado(false)
          setErro('')
          return
        }
        if (montado) {
          setErro('Não foi possível entrar na paróquia. Tente novamente.')
          setReady(true)
          setBloqueado(true)
        }
        return
      }
      try {
        // Chama função SECURITY DEFINER: roda com privilégios do dono, não depende
        // de RLS nem de políticas de SELECT na tabela paroquias.
        const { data, error } = await supabase.rpc('par_existe_ativa', {
          p_id: sessao.parId,
        })
        if (error || !data?.existe) {
          // Erro de rede com sessão local: não invalida, deixa usar cache offline.
          // Apenas erro/resposta do servidor (paróquia inexistente ou inativa)
          // limpa a sessão e redireciona para revalidar.
          if (error && ehErroDeRede(error) && podeUsarCache(sessao)) {
            if (montado) { setReady(true); setBloqueado(false); setErro(''); return }
          }
          limparSessaoPar(sessao.parId)
          if (montado) {
            setReady(true)
            router.replace('/?aviso=revalidar')
          }
          return
        }
        if (montado) setReady(true)
      } catch (err) {
        // Falha de rede ou permissão: se há sessão local, não bloqueia — a
        // página renderiza com o cache offline. Bloqueia apenas se não há
        // sessão local para usar.
        if (montado && ehErroDeRede(err) && podeUsarCache(sessao)) {
          setReady(true)
          setBloqueado(false)
          setErro('')
          return
        }
        // Falha de rede ou permissão: não apaga o localStorage nem redireciona.
        // Mostra erro e não libera o conteúdo protegido.
        if (montado) {
          setErro('Não foi possível validar a paróquia. Tente novamente.')
          setReady(true)
          setBloqueado(true)
        }
      }
    }
    verificar()
    return () => { montado = false }
  }, [])

  // Redirect após o render, nunca durante (evita setState-in-render do React).
  useEffect(() => {
    if (bloqueado && !erro) router.replace('/')
  }, [bloqueado, erro, router])

  if (!ready) return null
  if (bloqueado) {
    if (erro) return <p style={estiloErro}>{erro}</p>
    return null
  }
  return children
}

const estiloErro = { color: '#dc2626', fontSize: 14, marginTop: 8 }
