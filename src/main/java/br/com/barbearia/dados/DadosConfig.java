package br.com.barbearia.dados;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DadosDaBarbearia.class)
class DadosConfig {
}
