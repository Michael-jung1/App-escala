'use client'

import { useEffect, useState } from 'react'
import Link from 'next/link'
import { useRouter, usePathname } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar, limparSessaoPar } from '@/lib/auth'

export default function Nav() {
  const pathname = usePathname()
  const router = useRouter()
  const [links, setLinks] = useState([])
  const [isCoordenador, setIsCoordenador] = useState(false)
  const [temSessaoPar, setTemSessaoPar] = useState(false)
  const [loading, setLoading] = useState(true)

  // Registra o Service Worker (next-pwa gera /sw.js em public/). O auto-register
  // do next-pwa não funciona no Next.js 14 App Router (não há _document), então
  // registra-se manualmente no client para habilitar o modo offline.
  useEffect(() => {
    if (typeof window !== 'undefined' && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').catch((err) => {
        console.error('[SW] falha ao registrar:', err)
      })
    }
  }, [])

  function montarLinks(sessaoPar, user) {
    const ehCoord = !!user && !user.is_anonymous
    setIsCoordenador(ehCoord)

    // Sem sessão de paróquia e sem coordenador: apenas o link "Sou coordenador".
    if (!sessaoPar && !ehCoord) {
      return [{ href: '/auth/login', label: 'Sou coordenador' }]
    }

    const lista = [
      { href: '/escala', label: 'Minha Escala' },
      { href: '/calendario', label: 'Calendário' },
    ]

    // Coordenador: Coordenador primeiro, depois Minha Escala, Calendário e Sair.
    if (ehCoord) {
      lista.unshift({ href: '/coordenador', label: 'Coordenador' })
    }

    return lista
  }

  useEffect(() => {
    setLoading(true)
    let montado = true

    async function carregarLinks() {
      const sessaoPar = obterSessaoPar()
      const { data: { session } } = await supabase.auth.getSession()
      if (!montado) return
      setLinks(montarLinks(sessaoPar, session?.user))
      setTemSessaoPar(!!sessaoPar)
      setLoading(false)
    }

    carregarLinks()

    // Reage a login/logout do coordenador (membros anônimos não veem "Coordenador").
    const { data: { subscription } } = supabase.auth.onAuthStateChange(
      (event, session) => {
        if (!montado) return
        const sessaoPar = obterSessaoPar()
        setLinks(montarLinks(sessaoPar, session?.user))
        setTemSessaoPar(!!sessaoPar)
        setLoading(false)
      }
    )

    return () => {
      montado = false
      subscription?.unsubscribe()
    }
  }, [pathname, router])

  async function sair() {
    // Limpa primeiro o que é local: funciona mesmo sem internet.
    limparSessaoPar()
    await supabase.auth.signOut({ scope: 'local' })
    // Limpa cookies de sessão no servidor (SSR) via rota de logout.
    await fetch('/auth/logout', { method: 'POST' }).catch(() => {})
    router.push('/')
    router.refresh()
  }

  if (loading) return null

  return (
    <nav style={estiloNav}>
      {links.map((l, i) => (
        <Link
          key={i}
          href={l.href}
          style={{
            ...estiloLink,
            ...(pathname === l.href
              ? { color: '#0f62fe', fontWeight: 700, textDecoration: 'underline' }
              : { color: '#666', fontWeight: 500 }),
          }}
        >
          {l.label}
        </Link>
      ))}
      {(temSessaoPar || isCoordenador) && (
        <button onClick={sair} style={{ ...estiloBotaoSair, marginLeft: 'auto' }}>
          Sair
        </button>
      )}
    </nav>
  )
}

const estiloNav = {
  display: 'flex', gap: 20, padding: 16, borderBottom: '1px solid #e5e5e5',
  fontFamily: 'system-ui, sans-serif', background: '#fff',
  alignItems: 'center',
}
const estiloLink = {
  textDecoration: 'none', fontSize: 14, fontWeight: 500,
}
const estiloBotaoSair = {
  padding: '6px 12px', fontSize: 14, cursor: 'pointer', background: '#f3f4f6',
  color: '#374151', border: 'none', borderRadius: 6, fontWeight: 500,
}
