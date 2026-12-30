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
          limparSessaoPar(sessao.parId)
          if (montado) {
            setReady(true)
            router.replace('/?aviso=revalidar')
          }
          return
        }
        if (montado) setReady(true)
      } catch {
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
