// Conversa com a API e devolve erros prontos para mostrar na tela.

class ErroDaApi extends Error {
  constructor(mensagem, status, campos = {}) {
    super(mensagem);
    this.status = status;
    this.campos = campos;
  }
}

async function pedir(metodo, caminho, dados) {
  let resposta;
  try {
    resposta = await fetch(caminho, {
      method: metodo,
      headers: dados ? { 'Content-Type': 'application/json' } : {},
      body: dados ? JSON.stringify(dados) : undefined,
      signal: AbortSignal.timeout(15000),
    });
  } catch {
    throw new ErroDaApi('O servidor não respondeu. Confira a conexão e tente de novo.', 0);
  }

  const corpo = await resposta.json().catch(() => null);
  if (resposta.ok) {
    return corpo;
  }
  throw new ErroDaApi(explicar(resposta.status, corpo), resposta.status, corpo?.campos);
}

/** As regras da barbearia já vêm explicadas em português. O resto é erro técnico. */
function explicar(status, corpo) {
  if ([404, 409, 422, 429].includes(status) && corpo?.detail) {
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

  agendar: ({ servicos, ...dados }) => pedir('POST', '/agendamentos/por-telefone', { ...dados, ...idsDos(servicos) }),
  meuHorario: (dados) => pedir('POST', '/meu-horario', dados),
  cancelarMeuHorario: (dados) => pedir('POST', '/meu-horario/cancelar', dados),
  agenda: (de, ate, barbeiroId) =>
    pedir('GET', `/agendamentos/agenda?${new URLSearchParams({ de, ate, ...(barbeiroId && { barbeiroId }) })}`),
  recentes: () => pedir('GET', '/agendamentos/recentes'),
  cancelar: (id) => pedir('PATCH', `/agendamentos/${id}/cancelar`),
};
