'use client'

import { useEffect, useState } from 'react'
import { useRouter } from 'next/navigation'
import { obterSessaoPar } from '@/lib/auth'

export default function SessionGate({ children }) {
  const router = useRouter()
  const [ready, setReady] = useState(false)
  const [sessao, setSessao] = useState(null)

  useEffect(() => {
    const s = obterSessaoPar()
    setSessao(s)
    setReady(true)
    if (!s) {
      router.push('/')
    }
  }, [router])

  if (!ready) return null
  if (!sessao) return null
  return children
}
