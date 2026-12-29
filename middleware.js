import { createServerClient } from '@supabase/ssr'
import { NextResponse } from 'next/server'

export async function middleware(request) {
  const response = NextResponse.next()

  const supabase = createServerClient(
    process.env.NEXT_PUBLIC_SUPABASE_URL,
    process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY,
    {
      cookies: {
        getAll() {
          return request.cookies.getAll()
        },
        set(name, value, attributes) {
          request.cookies.set({ name, value, ...attributes })
          response.cookies.set({ name, value, ...attributes })
        },
        remove(name, attributes) {
          request.cookies.set({ name, value: '', ...attributes })
          response.cookies.set({ name, value: '', ...attributes })
        },
      },
    }
  )

  const { data: { user } } = await supabase.auth.getUser()

  // Auth-gate: rotas do coordenador exigem sessão válida do Supabase.
  if (!user && request.nextUrl.pathname.startsWith('/coordenador')) {
    return NextResponse.redirect(new URL('/auth/login', request.url))
  }

  return response
}

export const config = {
  matcher: ['/coordenador/:path*'],
}
