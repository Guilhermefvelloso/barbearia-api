-- Cada banco pode ordenar os textos de um jeito, e no do Neon "Álvaro" fica depois de "Zé".
-- Com a ordem definida nas colunas, os nomes saem em ordem alfabética em qualquer um.
ALTER TABLE clientes ALTER COLUMN nome TYPE VARCHAR(100) COLLATE "pt-BR-x-icu";
ALTER TABLE barbeiros ALTER COLUMN nome TYPE VARCHAR(100) COLLATE "pt-BR-x-icu";
ALTER TABLE servicos ALTER COLUMN nome TYPE VARCHAR(100) COLLATE "pt-BR-x-icu";
