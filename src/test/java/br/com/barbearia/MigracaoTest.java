package br.com.barbearia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Atualiza um banco que já tinha cadastros, como o de quem usava a versão anterior. Ele ordena textos como o do Neon. */
@Testcontainers(disabledWithoutDocker = true)
class MigracaoTest {

    @Container
    static final PostgreSQLContainer BANCO =
            new PostgreSQLContainer("postgres:17").withEnv("POSTGRES_INITDB_ARGS", "--locale=C.UTF-8");

    private static final Map<String, String> DESENHO_ESPERADO = Map.ofEntries(
            Map.entry("Corte", "CORTE"),
            Map.entry("corte degradê", "CORTE"),
            Map.entry("Cabelo", "CORTE"),
            Map.entry("Corte e sobrancelha", "CORTE"),
            Map.entry("BARBA", "BARBA"),
            Map.entry("Corte de barba", "BARBA"),
            Map.entry("Barboterapia", "BARBA"),
            Map.entry("Corte e barba", "CORTE_E_BARBA"),
            Map.entry("Barba + cabelo", "CORTE_E_BARBA"),
            Map.entry("Sobrancelha", "SOBRANCELHA"),
            Map.entry("Nevou", "NEVOU"),
            Map.entry("Cabelo platinado", "NEVOU"),
            Map.entry("Luzes", "LUZES"),
            Map.entry("Corte com mechas", "LUZES"),
            Map.entry("Hidratação de cabelo", "GENERICO"),
            Map.entry("Limpeza de pele", "GENERICO"));

    private final DriverManagerDataSource origem =
            new DriverManagerDataSource(BANCO.getJdbcUrl(), BANCO.getUsername(), BANCO.getPassword());
    private final JdbcTemplate jdbc = new JdbcTemplate(origem);

    @BeforeEach
    void comecarDoZero() {
        jdbc.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
    }

    @Test
    void ligaOsBarbeirosATodosOsServicosEEscolheOsDesenhosPeloNome() {
        migrarAte("2");
        jdbc.update("""
                INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente, ativo)
                VALUES ('Carlos', '09:00', '18:00', TRUE), ('Pedro', '09:00', '11:00', FALSE)""");
        DESENHO_ESPERADO.keySet().forEach(nome ->
                jdbc.update("INSERT INTO servicos (nome, duracao_minutos, preco) VALUES (?, 30, 45.00)", nome));
        jdbc.update("UPDATE servicos SET ativo = FALSE WHERE nome = 'Luzes'");

        migrarAte("latest");

        List<Map<String, Object>> ligacoes = jdbc.queryForList("""
                SELECT b.nome, count(*) AS servicos
                FROM barbeiros_servicos bs JOIN barbeiros b ON b.id = bs.barbeiro_id
                GROUP BY b.nome""");
        assertThat(ligacoes).extracting(linha -> linha.get("nome"), linha -> linha.get("servicos"))
                .containsExactlyInAnyOrder(
                        tuple("Carlos", (long) DESENHO_ESPERADO.size()), tuple("Pedro", (long) DESENHO_ESPERADO.size()));
        assertThat(desenhos()).containsExactlyInAnyOrderEntriesOf(DESENHO_ESPERADO);
    }

    @Test
    void osAgendamentosAntigosContinuamIguais() {
        migrarAte("4");
        jdbc.execute("""
                INSERT INTO clientes (nome, telefone) VALUES ('João', '21999991234');
                INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente) VALUES ('Carlos', '09:00', '18:00');
                INSERT INTO servicos (nome, duracao_minutos, preco) VALUES ('Corte', 30, 45.00);
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco, status)
                VALUES (1, 1, 1, '2027-01-15 14:00', '2027-01-15 14:30', 45.00, 'AGENDADO'),
                       (1, 1, 1, '2027-01-15 14:00', '2027-01-15 14:20', 40.00, 'CANCELADO')""");
        List<Map<String, Object>> antes = agendamentos();

        migrarAte("latest");

        assertThat(agendamentos()).hasSize(2).isEqualTo(antes);
        assertThat(contar("agendamentos WHERE codigo_resumo IS NOT NULL OR nome_digitado IS NOT NULL")).isZero();
        assertThat(contar("agendamentos_adicionais")).isZero();
    }

    /** Os desativados também, para voltarem com os dias certos quando forem reativados. */
    @Test
    void osBarbeirosJaCadastradosComecamDeSegundaASabado() {
        migrarAte("9");
        jdbc.execute("""
                INSERT INTO barbeiros (nome, inicio_expediente, fim_expediente, ativo)
                VALUES ('Carlos', '09:00', '18:00', TRUE), ('Pedro', '09:00', '11:00', FALSE);
                INSERT INTO clientes (nome, telefone) VALUES ('João', '21999991234');
                INSERT INTO servicos (nome, duracao_minutos, preco) VALUES ('Corte', 30, 45.00);
                INSERT INTO agendamentos (cliente_id, barbeiro_id, servico_id, inicio, fim, preco)
                VALUES (1, 1, 1, '2027-01-17 14:00', '2027-01-17 14:30', 45.00)""");
        List<Map<String, Object>> antes = agendamentos();

        migrarAte("latest");

        for (long barbeiro : List.of(1L, 2L)) {
            assertThat(jdbc.queryForList("SELECT dia FROM barbeiros_dias WHERE barbeiro_id = ?", String.class, barbeiro))
                    .containsExactlyInAnyOrder("SEGUNDA", "TERCA", "QUARTA", "QUINTA", "SEXTA", "SABADO");
        }
        assertThat(agendamentos()).as("o de domingo continua marcado").isEqualTo(antes);
        assertThat(contar("datas_fechadas")).isZero();
    }

    @Test
    void osNomesFicamEmOrdemAlfabetica() {
        migrarAte("8");
        jdbc.execute("""
                INSERT INTO clientes (nome, telefone)
                VALUES ('Zé', '21900000001'), ('bia', '21900000002'), ('Álvaro', '21900000003'), ('Caio', '21900000004')""");

        migrarAte("latest");

        assertThat(jdbc.queryForList("SELECT nome FROM clientes ORDER BY nome", String.class))
                .containsExactly("Álvaro", "bia", "Caio", "Zé");
        assertThat(contar("information_schema.columns WHERE column_name = 'nome' AND table_schema = 'public'"))
                .isEqualTo(contar("information_schema.columns WHERE column_name = 'nome' AND collation_name = 'pt-BR-x-icu'"));
    }

    private List<Map<String, Object>> agendamentos() {
        return jdbc.queryForList("""
                SELECT id, cliente_id, barbeiro_id, servico_id, inicio, fim, preco, status
                FROM agendamentos ORDER BY id""");
    }

    private int contar(String oQue) {
        return jdbc.queryForObject("SELECT count(*) FROM " + oQue, Integer.class);
    }

    private void migrarAte(String versao) {
        Flyway.configure().dataSource(origem).target(versao).load().migrate();
    }

    private Map<String, String> desenhos() {
        return jdbc.query("SELECT nome, desenho FROM servicos", linhas -> {
            Map<String, String> porNome = new HashMap<>();
            while (linhas.next()) {
                porNome.put(linhas.getString("nome"), linhas.getString("desenho"));
            }
            return porNome;
        });
    }
}
