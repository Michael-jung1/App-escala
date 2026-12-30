const PAR_ID = 'escala_par_id';
const PAR_NOME = 'escala_par_nome';

import { limparCacheOffline, CHAVE_PREFIXO } from './offline';

import { supabase } from './supabase'

// Promise compartilhada para evitar criar dois usuários anônimos quando
// ParoquiaGate e a página chamam garantirSessaoAnonima() ao mesmo tempo.
let sessaoAnonimaPromise = null;

// Garante que exista uma sessão Supabase (anon → role authenticated) antes de
// chamar qualquer RPC. Sem isso, as RPCs SECURITY DEFINER são rejeitadas com 401.
export async function garantirSessaoAnonima() {
  if (sessaoAnonimaPromise) return sessaoAnonimaPromise;

  sessaoAnonimaPromise = (async () => {
    try {
      const { data, error } = await supabase.auth.getSession()
      if (error) throw error

      // getSession retorna { session: null } quando não há sessão ativa.
      if (!data?.session) {
        const { data: signInData, error: signInError } = await supabase.auth.signInAnonymously()
        if (signInError) throw signInError

        const { data: data2, error: error2 } = await supabase.auth.getSession()
        if (error2) throw error2
        if (!data2?.session) throw new Error('Não foi possível criar sessão anônima.')
        return data2.session
      }
      return data.session
    } catch (err) {
      console.error('[garantirSessaoAnonima] falhou:', err)
      throw err
    } finally {
      sessaoAnonimaPromise = null
    }
  })()

  return sessaoAnonimaPromise
}

export function salvarSessaoPar(parId, nome) {
  localStorage.setItem(PAR_ID, parId);
  localStorage.setItem(PAR_NOME, nome);
}

export function limparSessaoPar(parId) {
  localStorage.removeItem(PAR_ID);
  localStorage.removeItem(PAR_NOME);
  // Remove o cache offline da paróquia para não vazar dados a outro usuário.
  limparCacheOffline(parId);
  // Remove caches offline de qualquer paróquia previamente acessada neste
  // navegador, evitando resíduo em navegador compartilhado.
  for (let i = 0; i < localStorage.length; i++) {
    const chave = localStorage.key(i);
    if (chave && chave.startsWith(CHAVE_PREFIXO)) {
      localStorage.removeItem(chave);
      i--;
    }
  }
}

export function obterSessaoPar() {
  if (typeof window === 'undefined') return null;
  const parId = localStorage.getItem(PAR_ID);
  const nome = localStorage.getItem(PAR_NOME);
  return parId ? { parId, nome } : null;
}
