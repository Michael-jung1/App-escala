import { createBrowserClient, createServerClient as ssrCreateServerClient } from '@supabase/ssr'

const supabaseUrl = process.env.NEXT_PUBLIC_SUPABASE_URL
const supabaseAnonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY

if (!supabaseUrl || !supabaseAnonKey) {
  throw new Error('Falta NEXT_PUBLIC_SUPABASE_URL ou NEXT_PUBLIC_SUPABASE_ANON_KEY no .env.local')
}

// Cliente do navegador: gerencia a sessão via cookies (não grava localStorage manual).
export const supabase = createBrowserClient(supabaseUrl, supabaseAnonKey)

// Fábrica do cliente de servidor: recebe o cookieStore (Next.js cookies/headers).
export function createServerClient(cookieStore) {
  return ssrCreateServerClient(supabaseUrl, supabaseAnonKey, {
    cookies: {
      getAll() {
        return cookieStore.getAll ? cookieStore.getAll() : []
      },
      setAll(cookies, headers) {
        try {
          cookies.forEach(({ name, value, options }) => {
            cookieStore.set({ name, value, ...options })
          })
          Object.entries(headers || {}).forEach(([key, value]) => {
            // Next.js CookieStore doesn't expose setHeaders; headers are informational.
          })
        } catch {
          // Ignora quando chamado de Server Component sem acesso à resposta HTTP.
        }
      },
    },
  })
}
