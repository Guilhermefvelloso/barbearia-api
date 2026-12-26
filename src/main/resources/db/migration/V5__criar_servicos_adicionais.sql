-- Os serviços marcados além do principal, que continua em agendamentos.servico_id.
-- O fim do agendamento já vem com a soma das durações, então a restrição da V2 bloqueia o tempo de todos eles.
-- Quem foi agendado antes não tem adicionais e continua igual.
CREATE TABLE agendamentos_adicionais (
    agendamento_id BIGINT NOT NULL,
    servico_id     BIGINT NOT NULL,
    CONSTRAINT pk_agendamentos_adicionais PRIMARY KEY (agendamento_id, servico_id),
    CONSTRAINT fk_agendamentos_adicionais_agendamento FOREIGN KEY (agendamento_id) REFERENCES agendamentos (id),
    CONSTRAINT fk_agendamentos_adicionais_servico FOREIGN KEY (servico_id) REFERENCES servicos (id)
);
