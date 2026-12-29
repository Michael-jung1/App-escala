'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, limparSessaoPar } from '@/lib/auth'

// Valida no banco se o escala_par_id salvo no localStorage realmente existe.
// Sem isso, um usuário poderia falsificar o localStorage e acessar /escala ou /calendario
// sem nunca ter informado o código da paróquia na tela inicial.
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
        const { data, error } = await supabase
          .from('paroquias')
          .select('id, nome')
          .eq('id', sessao.parId)
          .single()
        if (error || !data) {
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
