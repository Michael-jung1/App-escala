'use client'

import { useEffect, useState } from 'react'
import Link from 'next/link'
import { useRouter, usePathname } from 'next/navigation'
import { supabase } from '@/lib/supabase'
import { obterSessaoPar } from '@/lib/auth'

export default function Nav() {
  const pathname = usePathname()
  const router = useRouter()
  const [links, setLinks] = useState([
    { href: '/', label: 'Início' },
    { href: '/escala', label: 'Minha Escala' },
    { href: '/calendario', label: 'Calendário' },
    { href: '/coordenador', label: 'Coordenador' },
    { href: '/auth/login', label: 'Entrar (coordenador)' },
  ])

  useEffect(() => {
    const sessaoPar = obterSessaoPar()
    const base = sessaoPar
      ? [
          { href: '/escala', label: 'Minha Escala' },
          { href: '/calendario', label: 'Calendário' },
          { href: '/coordenador', label: 'Coordenador' },
        ]
      : [{ href: '/', label: 'Início' }]
    setLinks(base)
  }, [])

  useEffect(() => {
    let montado = true
    async function checarAuth() {
      const { data: { user } } = await supabase.auth.getUser()
      if (!montado) return
      setLinks((atual) => {
        const semAuth = atual.filter((l) => l.label !== 'Sair' && l.label !== 'Entrar (coordenador)')
        return user
          ? [...semAuth, { href: '/', label: 'Sair', onClick: sair }]
          : [...semAuth, { href: '/auth/login', label: 'Entrar (coordenador)' }]
      })
    }
    checarAuth()
    return () => { montado = false }
  }, [router])

  async function sair() {
    await supabase.auth.signOut()
    router.push('/')
  }

  return (
    <nav style={estiloNav}>
      {links.map((l, i) => (
        <Link
          key={i}
          href={l.href}
          onClick={l.onClick}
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
    </nav>
  )
}

const estiloNav = {
  display: 'flex', gap: 20, padding: 16, borderBottom: '1px solid #e5e5e5',
  fontFamily: 'system-ui, sans-serif', background: '#fff',
}
const estiloLink = {
  textDecoration: 'none', fontSize: 14, fontWeight: 500,
}
