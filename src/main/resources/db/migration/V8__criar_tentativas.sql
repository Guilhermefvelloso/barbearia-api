-- Os erros recentes no login e no "Meu horário", contados por rede. Ficam no banco para que todas as instâncias
-- da API usem a mesma contagem. A linha sai quando a contagem vence.
CREATE TABLE tentativas (
    tipo    VARCHAR(20)  NOT NULL,
    rede    VARCHAR(100) NOT NULL,
    erros   INTEGER      NOT NULL,
    zera_em TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_tentativas PRIMARY KEY (tipo, rede),
    CONSTRAINT ck_tentativas_erros CHECK (erros > 0)
);

CREATE INDEX ix_tentativas_zera_em ON tentativas (zera_em);
