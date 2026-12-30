// Cache de escala/calendário no localStorage, por par_id.
// Permite leitura da última escala carregada sem internet.
export const CHAVE_PREFIXO = 'escala_offline_';

export function chaveOffline(parId, tipo) {
  return `${CHAVE_PREFIXO}${parId}_${tipo}`;
}

export function salvarCacheOffline(parId, tipo, dados) {
  if (typeof window === 'undefined' || !parId) return;
  try {
    localStorage.setItem(
      chaveOffline(parId, tipo),
      JSON.stringify({ dados, salvoEm: new Date().toISOString() })
    );
  } catch {
    // localStorage indisponível ou cheio: segue sem cache.
  }
}

export function lerCacheOffline(parId, tipo) {
  if (typeof window === 'undefined' || !parId) return null;
  try {
    const bruto = localStorage.getItem(chaveOffline(parId, tipo));
    if (!bruto) return null;
    return JSON.parse(bruto);
  } catch {
    return null;
  }
}

// Formata salvoEm no fuso America/Sao_Paulo para exibição no banner offline.
export function formatarSalvoEm(iso) {
  if (!iso) return '';
  return new Intl.DateTimeFormat('pt-BR', {
    timeZone: 'America/Sao_Paulo',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(iso));
}
