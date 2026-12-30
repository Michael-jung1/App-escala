// Utilitário de datas no fuso America/Sao_Paulo.
// Nunca passe 'YYYY-MM-DD' direto ao construtor Date (UTC-3 subtrai 1 dia).
// Sempre quebre a string em partes antes de criar Date.

export function formatarDataBR(iso) {
  if (!iso) return '';
  const partes = String(iso).slice(0, 10).split('-');
  if (partes.length !== 3) return String(iso);
  const [ano, mes, dia] = partes.map(Number);
  if (!ano || !mes || !dia || mes < 1 || mes > 12 || dia < 1 || dia > 31) return String(iso);
  return `${String(dia).padStart(2, '0')}/${String(mes).padStart(2, '0')}/${ano}`;
}

export function hojeISO() {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Sao_Paulo',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(new Date());
}

export function parseDataBRParaISO(ddmmaaaa) {
  if (!ddmmaaaa) return '';
  const m = String(ddmmaaaa).match(/^(\d{2})\/(\d{2})\/(\d{4})$/);
  if (!m) return '';
  return `${m[3]}-${m[2]}-${m[1]}`;
}
