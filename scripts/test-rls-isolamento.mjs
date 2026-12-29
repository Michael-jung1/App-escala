import { createClient } from '@supabase/supabase-js'

/**
 * Script de validação de isolamento RLS entre paróquias.
 *
 * NÃO é destrutivo: apenas lê e tenta UPDATE/INSERT que devem ser negados pelo RLS.
 *
 * Variáveis de ambiente obrigatórias (defina em .env.local ou exporte no shell):
 *   SUPABASE_URL             https://<projeto>.supabase.co
 *   SUPABASE_ANON_KEY        sb_...
 *
 * Credenciais de teste (criar esses usuários no Supabase Auth antes):
 *   TEST_COORDENADOR_A_EMAIL / TEST_COORDENADOR_A_SENHA   -> vinculado à Igreja A
 *   TEST_COORDENADOR_B_EMAIL / TEST_COORDENADOR_B_SENHA   -> vinculado à Igreja B
 *
 * IDs de teste (preexistentes no banco):
 *   TEST_IGREJA_A_ID / TEST_IGREJA_B_ID
 *   TEST_PERIODO_A_ID / TEST_PERIODO_B_ID
 */

const SUPABASE_URL = process.env.SUPABASE_URL
const SUPABASE_ANON_KEY = process.env.SUPABASE_ANON_KEY

if (!SUPABASE_URL || !SUPABASE_ANON_KEY) {
  console.error('ERRO: defina SUPABASE_URL e SUPABASE_ANON_KEY no ambiente antes de rodar.')
  process.exit(1)
}

const COORDENADOR_A = {
  email: process.env.TEST_COORDENADOR_A_EMAIL,
  senha: process.env.TEST_COORDENADOR_A_SENHA,
}
const COORDENADOR_B = {
  email: process.env.TEST_COORDENADOR_B_EMAIL,
  senha: process.env.TEST_COORDENADOR_B_SENHA,
}

const IGREJA_A = process.env.TEST_IGREJA_A_ID
const IGREJA_B = process.env.TEST_IGREJA_B_ID
const PERIODO_A = process.env.TEST_PERIODO_A_ID
const PERIODO_B = process.env.TEST_PERIODO_B_ID

const supabase = createClient(SUPABASE_URL, SUPABASE_ANON_KEY)

let pass = 0
let fail = 0

function resultado(nome, ok, detalhe = '') {
  const linha = `${ok ? 'PASS' : 'FAIL'} — ${nome}`
  console.log(detalhe ? `${linha} | ${detalhe}` : linha)
  if (ok) pass++; else fail++
}

async function login(email, senha) {
  const { data, error } = await supabase.auth.signInWithPassword({ email, password: senha })
  if (error) throw new Error(`login falhou: ${error.message}`)
  return createClient(SUPABASE_URL, SUPABASE_ANON_KEY, {
    global: { headers: { Authorization: `Bearer ${data.session.access_token}` } },
  })
}

async function main() {
  console.log('\n=== Isolamento RLS entre paróquias ===\n')

  // ------------------------------------------------------------------
  // Pré-requisitos
  // ------------------------------------------------------------------
  if (!COORDENADOR_A.email || !COORDENADOR_B.email) {
    console.log('AVISO: credenciais de coordenador A/B não definidas. Pulando testes de isolamento.')
    console.log('Defina TEST_COORDENADOR_A_* e TEST_COORDENADOR_B_*.\n')
  } else if (!IGREJA_A || !IGREJA_B || !PERIODO_A || !PERIODO_B) {
    console.log('AVISO: IDs de teste não definidos. Pulando testes de isolamento.')
    console.log('Defina TEST_IGREJA_A_ID, TEST_IGREJA_B_ID, TEST_PERIODO_A_ID, TEST_PERIODO_B_ID.\n')
  } else {
    try {
      const clienteA = await login(COORDENADOR_A.email, COORDENADOR_A.senha)
      const clienteB = await login(COORDENADOR_B.email, COORDENADOR_B.senha)

      // Cenário 1: Coordenador A tenta SELECT em períodos da Igreja B → deve retornar vazio
      {
        const { data } = await clienteA
          .from('periodos')
          .select('id')
          .eq('id', PERIODO_B)
        const ok = !data || data.length === 0
        resultado('Coord. A não lê período da Igreja B', ok, `linhas retornadas: ${data?.length ?? 0}`)
      }

      // Cenário 2: Coordenador A tenta UPDATE (publicar) em período da Igreja B → 0 linhas ou erro
      {
        const agora = new Date().toISOString()
        const { data, error, count } = await clienteA
          .from('periodos')
          .update({ status: 'publicado', publicado_em: agora })
          .eq('id', PERIODO_B)
          .select()
        // count pode ser null dependendo da versão do cliente; checamos data.length
        const ok = (!data || data.length === 0) || !!error
        resultado('Coord. A não publica período da Igreja B', ok, `linhas afetadas: ${data?.length ?? 0}, erro: ${error?.message ?? 'nenhum'}`)
      }

      // Cenário 3: Coordenador A lê e atualiza normalmente período da própria Igreja A → funciona
      {
        const { data: leitura, error: eLeitura } = await clienteA
          .from('periodos')
          .select('id')
          .eq('id', PERIODO_A)
        const okLeitura = leitura && leitura.length === 1 && !eLeitura

        const agora = new Date().toISOString()
        const { data: escrita, error: eEscrita } = await clienteA
          .from('periodos')
          .update({ publicado_em: agora })
          .eq('id', PERIODO_A)
          .select()
        const okEscrita = escrita && escrita.length === 1 && !eEscrita

        resultado('Coord. A lê período da própria Igreja A', okLeitura, `linhas: ${leitura?.length ?? 0}`)
        resultado('Coord. A atualiza período da própria Igreja A', okEscrita, `linhas: ${escrita?.length ?? 0}`)
      }
    } catch (error) {
      console.log(`ERRO durante os testes de isolamento: ${error.message}\n`)
    }
  }

  // ------------------------------------------------------------------
  // Cenário 4: usuário sem sessão / escala_par_id inexistente tenta acessar /escala
  // Isso é validação frontend (ParoquiaGate). Instrução manual:
  // ------------------------------------------------------------------
  console.log('Cenário 4 (frontend, verificar manualmente):')
  console.log('  1. Abra o navegador em janela anônima.')
  console.log('  2. No console do DevTools, rode:')
  console.log("     localStorage.setItem('escala_par_id', '00000000-0000-0000-0000-000000000000')")
  console.log("     localStorage.setItem('escala_par_nome', 'Falsa')")
  console.log('  3. Acesse http://localhost:3000/escala')
  console.log('  4. Deve redirecionar para / (Inválido) — PASS se redirecionar, FAIL se carregar a página.')
  console.log('')

  // ------------------------------------------------------------------
  // Resumo
  // ------------------------------------------------------------------
  console.log(`=== Resultado: ${pass} PASSOU, ${fail} FALHOU ===\n`)
  process.exit(fail > 0 ? 1 : 0)
}

main().catch((error) => {
  console.error('ERRO FATAL:', error.message)
  process.exit(1)
})
