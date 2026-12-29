const PAR_ID = 'escala_par_id';
const PAR_NOME = 'escala_par_nome';

export function salvarSessaoPar(parId, nome) {
  localStorage.setItem(PAR_ID, parId);
  localStorage.setItem(PAR_NOME, nome);
}

export function limparSessaoPar() {
  localStorage.removeItem(PAR_ID);
  localStorage.removeItem(PAR_NOME);
}

export function obterSessaoPar() {
  if (typeof window === 'undefined') return null;
  const parId = localStorage.getItem(PAR_ID);
  const nome = localStorage.getItem(PAR_NOME);
  return parId ? { parId, nome } : null;
}
