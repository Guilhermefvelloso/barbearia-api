package br.com.barbearia.acesso;

import java.util.stream.Stream;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Vem de variáveis de ambiente (veja o application.yml). O toString não mostra os valores, para eles não irem aos logs. */
@ConfigurationProperties("barbearia.admin")
record AdministradorProperties(@DefaultValue("") String usuario, @DefaultValue("") String senha) {

    AdministradorProperties {
        usuario = usuario.strip();
    }

    /** Os nomes das variáveis que faltam, separados por "e". Vazio se não falta nenhuma. */
    String oQueFalta() {
        return String.join(" e ", Stream.of(
                usuario.isEmpty() ? "ADMIN_USUARIO" : "",
                senha.isBlank() ? "ADMIN_SENHA" : "").filter(nome -> !nome.isEmpty()).toList());
    }

    @Override
    public String toString() {
        return "AdministradorProperties[protegido]";
    }
}
