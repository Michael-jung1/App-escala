'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, limparSessaoPar } from '@/lib/auth'

// Valida no banco, via função SECURITY DEFINER, se o escala_par_id salvo no
// localStorage realmente existe e está ativo. Sem isso, um usuário poderia
// falsificar o localStorage e acessar /escala ou /calendario sem jamais ter
// informado o código da paróquia na tela inicial.
export default function ParoquiaGate({ children }) {
  const router = useRouter()
  const [ready, setReady] = useState(false)
  const [bloqueado, setBloqueado] = useState(false)

  useEffect(() => {
    let montado = true
    async function verificar() {
      const sessao = obterSessaoPar()
      if (!sessao) {
        if (montado) { setBloqueado(true); setReady(true) }
        return
      }
      try {
        // Chama função SECURITY DEFINER: roda com privilégios do dono, não depende
        // de RLS nem de políticas de SELECT na tabela paroquias.
        const { data, error } = await supabase.rpc('par_existe_ativa', {
          p_id: sessao.parId,
        })
        if (error || !data?.existe) {
          limparSessaoPar()
          if (montado) { setBloqueado(true); setReady(true) }
          return
        }
        if (montado) setReady(true)
      } catch {
        limparSessaoPar()
        if (montado) { setBloqueado(true); setReady(true) }
      }
    }
    verificar()
    return () => { montado = false }
  }, [router])

  if (!ready) return null
  if (bloqueado) {
    router.push('/')
    return null
  }
  return children
}
