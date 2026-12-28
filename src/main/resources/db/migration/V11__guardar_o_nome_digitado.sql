-- O nome que a pessoa digitou neste agendamento, para o aviso usar o mesmo ao agendar e ao cancelar. O telefone pode já
-- ter cadastro com outro nome. Fica vazio em quem agendou antes ou pelo cadastro: nesses, vale o nome do cadastro.
ALTER TABLE agendamentos ADD COLUMN nome_digitado VARCHAR(100);
