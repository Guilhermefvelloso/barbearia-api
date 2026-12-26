CREATE TABLE barbeiros_servicos (
    barbeiro_id BIGINT NOT NULL,
    servico_id  BIGINT NOT NULL,
    CONSTRAINT pk_barbeiros_servicos PRIMARY KEY (barbeiro_id, servico_id),
    CONSTRAINT fk_barbeiros_servicos_barbeiro FOREIGN KEY (barbeiro_id) REFERENCES barbeiros (id),
    CONSTRAINT fk_barbeiros_servicos_servico FOREIGN KEY (servico_id) REFERENCES servicos (id)
);

-- Até aqui, qualquer barbeiro podia fazer qualquer serviço. Quem já existe continua assim,
-- inclusive os desativados, para tudo voltar igual se forem reativados.
INSERT INTO barbeiros_servicos (barbeiro_id, servico_id)
SELECT b.id, s.id
FROM barbeiros b
CROSS JOIN servicos s;
