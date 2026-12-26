-- O código só aparece para o cliente, ao agendar. O banco guarda o resumo dele (SHA-256), que serve para conferir
-- o código, mas não para descobri-lo. Quem agendou antes não tem código, e a barbearia cancela pela Agenda.
ALTER TABLE agendamentos ADD COLUMN codigo_resumo VARCHAR(64);
ALTER TABLE agendamentos ADD CONSTRAINT uk_agendamentos_codigo_resumo UNIQUE (codigo_resumo);
