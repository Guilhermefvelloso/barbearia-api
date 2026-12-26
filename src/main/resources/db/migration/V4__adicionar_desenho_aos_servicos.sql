ALTER TABLE servicos ADD COLUMN desenho VARCHAR(20) NOT NULL DEFAULT 'GENERICO';

-- Cada serviço já cadastrado recebe o desenho que combina com o nome. Vale a primeira regra que servir,
-- por isso "Corte e barba" vem antes de "Barba" e de "Corte". São as mesmas regras da sugestão do site
-- (static/js/desenhos.js).
UPDATE servicos
SET desenho = CASE
    WHEN lower(nome) ~ 'nevou|nevad|platin|descolor' THEN 'NEVOU'
    WHEN lower(nome) ~ 'luzes|mecha|reflexo' THEN 'LUZES'
    WHEN lower(nome) ~ '(corte(?! d[ae] barba)|cabelo).*barb[ao]|barb[ao].*(corte|cabelo)' THEN 'CORTE_E_BARBA'
    WHEN lower(nome) ~ 'barb[ao]|barbear|bigode|cavanhaque' THEN 'BARBA'
    WHEN lower(nome) ~ 'corte|^cabelo|degrad|fade|pezinho' THEN 'CORTE'
    WHEN lower(nome) ~ 'som?brancelha' THEN 'SOBRANCELHA'
    ELSE 'GENERICO'
END;

ALTER TABLE servicos ADD CONSTRAINT ck_servicos_desenho CHECK (desenho IN
    ('CORTE', 'BARBA', 'CORTE_E_BARBA', 'SOBRANCELHA', 'NEVOU', 'LUZES', 'GENERICO'));
