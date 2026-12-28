// Conversa com a API e devolve erros prontos para mostrar na tela.
import { mudarDePagina } from './interface.js';

const ENTRAR = '/entrar';

class ErroDaApi extends Error {
  constructor(mensagem, status, campos = {}) {
    super(mensagem);
    this.status = status;
    this.campos = campos;
  }
}

/** O servidor só aceita gravar com este token, que outro site não consegue ler. É a proteção contra CSRF. */
const token = () => document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? '';

async function pedir(metodo, caminho, dados) {
  // O login vai como formulário. O resto vai em JSON.
  const json = dados && !(dados instanceof URLSearchParams);
  let resposta;
  let texto;
  try {
    resposta = await fetch(caminho, {
      method: metodo,
      headers: {
        ...(json && { 'Content-Type': 'application/json' }),
        ...(metodo !== 'GET' && { 'X-XSRF-TOKEN': token() }),
      },
      body: json ? JSON.stringify(dados) : dados,
      signal: AbortSignal.timeout?.(15000), // um iPhone antigo não tem este limite, e segue sem ele
    });
    texto = await resposta.text(); // a conexão também pode cair no meio da resposta
  } catch {
    throw new ErroDaApi('O servidor não respondeu. Confira a conexão e tente de novo.', 0);
  }

  const corpo = lerJson(texto);
  if (resposta.ok) {
    return corpo;
  }
  if (resposta.status === 401 && caminho !== ENTRAR) {
    // A sessão acabou. A página para aqui, sem mostrar erros, e o login explica e traz de volta.
    return mudarDePagina(`/entrar.html?${new URLSearchParams({ voltar: location.pathname + location.search, sessao: 'acabou' })}`);
  }
  throw new ErroDaApi(explicar(resposta.status, corpo), resposta.status, corpo?.campos);
}

/** Nem toda resposta traz JSON: algumas são vazias, e um erro no caminho pode trazer uma página. */
function lerJson(texto) {
  try { return JSON.parse(texto); } catch { return null; }
}

/** As regras da barbearia já vêm explicadas em português. O resto é erro técnico. */
function explicar(status, corpo) {
  if ([401, 403, 404, 409, 422, 429, 503].includes(status) && corpo?.detail) {
    return corpo.detail;
  }
  if (status === 400) {
    return 'Algum dado não foi aceito. Confira o que foi preenchido e tente de novo.';
  }
  return 'O servidor teve um problema. Tente de novo em instantes.';
}

/** O primeiro serviço é o principal. Os outros são adicionais. */
const idsDos = ([principal, ...adicionais]) => ({
  servicoId: principal.id,
  adicionalIds: adicionais.map(({ id }) => id),
});

export const api = {
  barbearia: () => pedir('GET', '/barbearia'),

  sessao: () => pedir('GET', '/sessao'),
  entrar: (dados) => pedir('POST', ENTRAR, new URLSearchParams(dados)),
  sair: () => pedir('POST', '/sair'),

  servicos: () => pedir('GET', '/servicos'),
  servicosDesativados: () => pedir('GET', '/servicos?ativo=false'),
  cadastrarServico: (dados) => pedir('POST', '/servicos', dados),
  editarServico: (id, dados) => pedir('PUT', `/servicos/${id}`, dados),
  desativarServico: (id) => pedir('DELETE', `/servicos/${id}`),
  reativarServico: (id) => pedir('PATCH', `/servicos/${id}/reativar`),

  barbeiros: () => pedir('GET', '/barbeiros'),
  barbeirosDesativados: () => pedir('GET', '/barbeiros?ativo=false'),
  cadastrarBarbeiro: (dados) => pedir('POST', '/barbeiros', dados),
  editarBarbeiro: (id, dados) => pedir('PUT', `/barbeiros/${id}`, dados),
  desativarBarbeiro: (id) => pedir('DELETE', `/barbeiros/${id}`),
  reativarBarbeiro: (id) => pedir('PATCH', `/barbeiros/${id}/reativar`),
  horariosLivres: (barbeiroId, data, servicos) =>
    pedir('GET', `/barbeiros/${barbeiroId}/horarios-livres?${new URLSearchParams({ data, ...idsDos(servicos) })}`),
  diasLivres: (barbeiroId, de, ate, servicos) =>
    pedir('GET', `/barbeiros/${barbeiroId}/dias-livres?${new URLSearchParams({ de, ate, ...idsDos(servicos) })}`),
  diasFechados: (barbeiroId, de, ate) =>
    pedir('GET', `/barbeiros/${barbeiroId}/dias-fechados?${new URLSearchParams({ de, ate })}`),

  datasFechadas: () => pedir('GET', '/datas-fechadas'),
  fecharData: (dados) => pedir('POST', '/datas-fechadas', dados),
  reabrirData: (id) => pedir('DELETE', `/datas-fechadas/${id}`),

  agendar: ({ servicos, ...dados }) => pedir('POST', '/agendamentos/por-telefone', { ...dados, ...idsDos(servicos) }),
  meuHorario: (dados) => pedir('POST', '/meu-horario', dados),
  cancelarMeuHorario: (dados) => pedir('POST', '/meu-horario/cancelar', dados),
  agenda: (de, ate, barbeiroId) =>
    pedir('GET', `/agendamentos/agenda?${new URLSearchParams({ de, ate, ...(barbeiroId && { barbeiroId }) })}`),
  proximos: (barbeiroId) => pedir('GET', `/agendamentos/proximos${barbeiroId ? `?barbeiroId=${barbeiroId}` : ''}`),
  recentes: () => pedir('GET', '/agendamentos/recentes'),
  emDiasFechados: () => pedir('GET', '/agendamentos/em-dias-fechados'),
  cancelar: (id) => pedir('PATCH', `/agendamentos/${id}/cancelar`),
};
