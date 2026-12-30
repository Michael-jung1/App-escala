'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { supabase } from '@/lib/supabase'

// Gate do coordenador: exige sessão do Supabase (getUser) E linha própria
// em coordenadores. Não reutiliza o SessionGate (sessão de paróquia).
export default function CoordenadorGate({ children }) {
  const router = useRouter()
  const [ready, setReady] = useState(false)
  const [bloqueado, setBloqueado] = useState(false)

  useEffect(() => {
    let montado = true
    async function verificar() {
      const { data: { user }, error } = await supabase.auth.getUser()
      if (error || !user) {
        router.push('/auth/login')
        return
      }
      // Exige linha própria em coordenadores (auth_user_id = user.id)
      const { data: coords, error: e2 } = await supabase
        .from('coordenadores')
        .select('id')
        .eq('auth_user_id', user.id)
        .maybeSingle()
      if (e2 || !coords) {
        setBloqueado(true)
      } else {
        setBloqueado(false)
      }
      if (montado) setReady(true)
    }
    verificar()
    return () => { montado = false }
  }, [router])

  if (!ready) return null
  if (bloqueado) {
    return (
      <main style={estilo}>
        <h1>Acesso restrito</h1>
        <p>Sua conta não é um coordenador vinculado a nenhuma igreja.</p>
      </main>
    )
  }
  return children
}

const estilo = {
  display: 'flex', flexDirection: 'column', alignItems: 'center',
  justifyContent: 'center', minHeight: 'calc(100vh - 56px)', fontFamily: 'system-ui, sans-serif',
  gap: 16, padding: 24,
}
