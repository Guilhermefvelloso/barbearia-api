package br.com.barbearia.acesso;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.function.SingletonSupplier;

/** O único usuário da área da barbearia. A senha só sai daqui como um resumo, que não serve para descobri-la. */
@Component
class Administrador {

    /** O BCrypt, mais comum, recusa senhas com mais de 72 bytes. O PBKDF2 aceita uma frase longa. */
    private final PasswordEncoder resumidor = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    private final AdministradorProperties dados;
    // Cada resumo demora de propósito, para atrapalhar quem tenta adivinhar. Por isso, este só é feito quando alguém
    // precisa, sem atrasar o início da API, e os que vêm das sessões são conferidos uma vez só.
    private final Supplier<String> resumoDaSenha = SingletonSupplier.of(this::resumirSenha);
    private final Map<String, Boolean> conferidos = new ConcurrentHashMap<>();

    Administrador(AdministradorProperties dados) {
        this.dados = dados;
    }

    private String resumirSenha() {
        String resumo = resumidor.encode(dados.senha());
        conferidos.put(resumo, true);
        return resumo;
    }

    /** Os nomes das variáveis que faltam. Vazio se não falta nenhuma. */
    String oQueFalta() {
        return dados.oQueFalta();
    }

    String nome() {
        return dados.usuario();
    }

    String resumoDaSenha() {
        return resumoDaSenha.get();
    }

    PasswordEncoder resumidor() {
        return resumidor;
    }

    /** Se o usuário e a senha de um login antigo ainda são os da configuração. Cada instância faz um resumo diferente. */
    boolean continuaCom(String nome, String resumo) {
        return oQueFalta().isEmpty() && nome().equals(nome)
                && conferidos.computeIfAbsent(resumo, outro -> resumidor.matches(dados.senha(), outro));
    }
}
