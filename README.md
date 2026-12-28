<div align="center">

# 💈 Barbearia API

**API REST e site de agendamento para barbearias**

![Java](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_4-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-6DB33F?style=for-the-badge&logo=springsecurity&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_17-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-CC0200?style=for-the-badge&logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Swagger](https://img.shields.io/badge/Swagger-85EA2D?style=for-the-badge&logo=swagger&logoColor=black)
![JUnit](https://img.shields.io/badge/JUnit-25A162?style=for-the-badge&logo=junit5&logoColor=white)
![JavaScript](https://img.shields.io/badge/JavaScript-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)
![GSAP](https://img.shields.io/badge/GSAP-0AE448?style=for-the-badge&logo=gsap&logoColor=black)

</div>

## ✨ Funcionalidades

- **Site:** agendamento em etapas, agenda e cadastros, feitos primeiro para o celular.
- **Tema claro e escuro:** um botão de sol e lua em todas as páginas. O escuro é o padrão, e a escolha fica salva no navegador.
- **Área da barbearia:** a agenda, os cadastros e a documentação só abrem com usuário e senha.
- **Clientes:** cadastro com telefone único, guardado só com números.
- **Barbeiros:** cadastro com os dias da semana em que cada um trabalha, o expediente e os serviços que faz.
- **Datas fechadas:** feriado ou folga, para a barbearia toda ou para um barbeiro. Nada é cancelado: quem já estava marcado aparece em um aviso.
- **Serviços:** catálogo com preço, duração em minutos e uma foto para cada tipo de serviço. A duração reserva o tempo certo e, no site, só aparece na área da barbearia.
- **Edição sem surpresa:** mudar dias, expediente, preço, duração ou serviços não altera o que já está agendado.
- **Desativar e reativar:** barbeiros e serviços saem do site sem perder o registro e podem voltar depois.
- **Agendamentos:** marcação sem horários sobrepostos e só com quem faz o serviço, com cancelamento.
- **Combos:** quem escolhe Corte ou Barba vê os dois juntos e o completo, com Sobrancelha, já com a economia. Os preços vêm do cadastro, e o combo só aparece quando sai mais barato e há um barbeiro que faz tudo.
- **Serviços adicionais:** o cliente junta vários serviços no mesmo horário e vê o preço total. Só aparecem os barbeiros que fazem todos. Cada agendamento leva um só serviço de cabelo: Corte, Corte e barba, Nevou ou Luzes.
- **Meu horário:** com o código recebido ao agendar e o telefone, o cliente vê e cancela o próprio agendamento.
- **Agenda:** todos os barbeiros juntos, por dia e em ordem de horário, com o total e o valor previsto. Em hoje, mostra quem está na cadeira e quem é o próximo. Um toque no telefone do cliente liga, e outro abre o WhatsApp. Se os dias escolhidos estiverem vazios, mostra quantos vêm nos próximos 30 dias e leva ao primeiro.
- **Novidades na tela:** com a Agenda aberta, um agendamento novo aparece em até 10 segundos, com destaque, contador e som opcional.
- **Aviso no celular:** WhatsApp ou Telegram ao agendar e ao cancelar, com o nome e o telefone do cliente e um link para conversar com ele.
- **Cliente que volta:** quem já tem cadastro agenda de novo usando o mesmo telefone.
- **Horários livres:** opções na hora cheia e na meia hora, dentro do expediente do barbeiro. Agendamentos antigos em outros minutos continuam valendo. Os dias com vaga ficam em destaque, e os lotados e os fechados têm aparências diferentes.
- **Dados da barbearia:** nome, WhatsApp, endereço e Instagram em um só lugar. O site mostra só o que estiver preenchido.
- **Erros claros:** a resposta mostra qual campo está errado e por quê.
- **Várias instâncias:** o login e os limites de tentativas ficam no banco, então duas ou mais cópias da API trabalham juntas.
- **Documentação interativa:** depois de entrar, todos os endpoints podem ser testados pelo Swagger.

## 🏗️ Como funciona

```mermaid
flowchart LR
    S[Site] --> H[Spring Security]
    A[Cliente HTTP] --> H
    H --> B[Controller]
    B --> C[Service]
    C --> D[Repository]
    D --> E[(PostgreSQL)]
    B -. depois de salvar .-> F[Aviso]
    F -.-> G[WhatsApp ou Telegram]
```

| Camada | Responsabilidade |
|---|---|
| **Spring Security** | Exige login em tudo, menos nas rotas da lista pública |
| **Spring Session** | Guarda no banco o login de quem entrou |
| **Controller** | Recebe o pedido e valida os campos |
| **Service** | Aplica as regras e controla a transação |
| **Repository** | Conversa com o banco |
| **Flyway** | Cria e versiona as tabelas |
| **Aviso** | Escolhe o canal com Factory Method e envia antes da resposta, com tempo limite |

## 🖥️ Site

| Página | Acesso | O que faz |
|---|---|---|
| `/` | Livre | Apresenta os serviços e os barbeiros |
| `/agendar.html` | Livre | Agenda em etapas: serviço, adicionais, barbeiro, data, horário, contato e confirmação. A etapa em que não há o que escolher é pulada |
| `/meu-horario.html` | Livre | Mostra e cancela o agendamento de quem informa o código e o telefone |
| `/entrar.html` | Livre | Pede o usuário e a senha. O link **Área da barbearia** fica no topo e no rodapé de todas as páginas |
| `/agenda.html` | Com login | Abre nos próximos 7 dias, separados por dia. Também mostra hoje, amanhã ou uma data, filtra por barbeiro e cancela |
| `/cadastros.html` | Com login | Adiciona, edita, desativa e reativa barbeiros e serviços, e marca as datas fechadas. **Desativar** fica dentro de **Editar** |
| Endereço que não existe | Livre | Mostra a página 404, com links para o Início e para agendar |

Feito com HTML, CSS e JavaScript puros, com animações em GSAP. Tudo fica em `src/main/resources/static` e nada é carregado de outros sites.

Para abrir rápido no celular, o servidor entrega cada página com o CSS e a fonte dos títulos já dentro dela. Isso acontece na classe `Paginas`, e os arquivos continuam separados no projeto. As fotos têm um tamanho menor para o celular, e o filme da capa só começa a baixar depois que a página abre, se a internet estiver boa.

Quem abre uma página protegida sem entrar vai para o login e, depois dele, volta para a página que pediu.

## 📷 Fotos dos serviços

As fotos ficam em `src/main/resources/static/img/fotos`. Cada tipo de serviço tem a sua, em dois tamanhos: um para o computador e outro para o celular. A autoria e a licença de cada uma estão em [CREDITOS.md](CREDITOS.md).

Elas aparecem na página inicial, em cada opção do Agendar e no bilhete da confirmação, do Meu horário e do login. No computador, a foto do serviço escolhido também acompanha todas as etapas.

| Tipo no cadastro | Computador | Celular |
|---|---|---|
| Corte | `corte.jpg` | `corte-celular.jpg` |
| Barba | `barba.jpg` | `barba-celular.jpg` |
| Corte e barba | `corte-e-barba.jpg` | `corte-e-barba-celular.jpg` |
| Sobrancelha | `sobrancelha.jpg` | `sobrancelha-celular.jpg` |
| Nevou | `nevou.jpg` | `nevou-celular.jpg` |
| Luzes | `luzes.jpg` | `luzes-celular.jpg` |
| Outro serviço | `generico.jpg` | `generico-celular.jpg` |

Para trocar uma foto:

1. Escolha uma foto sua ou uma com licença livre. Se aparecer um cliente, peça a autorização dele.
2. Corte na vertical, na proporção 4:5, com o assunto no centro e um pouco acima do meio. Na página inicial, o nome e o preço ficam por cima da parte de baixo.
3. Salve em JPG nos dois tamanhos: 1000 × 1250 para o computador e 480 × 600 para o celular, com até uns 200 KB.
4. Substitua os dois arquivos, com os mesmos nomes, e reinicie a API.
5. Veja como ela ficou no Agendar. O enquadramento de algumas fotos está em `css/agendar.css`, nas linhas com `data-foto`.
6. Atualize a linha da foto no `CREDITOS.md`.

Se um arquivo faltar ou não abrir, o site mostra o desenho do serviço no lugar.

## 🔗 Endpoints

**Livres**, usados pelas páginas do cliente. Nenhum mostra nome ou telefone de clientes:

| Método | Rota | O que faz |
|---|---|---|
| `GET` | `/barbeiros` · `/servicos` | Lista os ativos |
| `GET` | `/barbeiros/{id}/horarios-livres?data=2027-01-15&servicoId=1` | Mostra os horários livres, de 30 em 30 minutos |
| `GET` | `/barbeiros/{id}/dias-livres?de=2027-01-15&ate=2027-01-28&servicoId=1` | Lista os dias que ainda têm horário livre, em até 31 dias |
| `GET` | `/barbeiros/{id}/dias-fechados?de=2027-01-15&ate=2027-01-28` | Lista os dias em que o barbeiro não atende, sem o motivo |
| `POST` | `/agendamentos/por-telefone` | Marca um horário com nome e telefone, sem precisar do ID do cliente |
| `POST` | `/meu-horario` · `/meu-horario/cancelar` | Mostra ou cancela o agendamento do código e do telefone enviados |
| `GET` | `/barbearia` | Mostra os dados da barbearia que estão preenchidos |
| `GET` | `/sessao` | Diz se quem pergunta entrou na área da barbearia |
| `POST` | `/entrar` · `/sair` | Começa e encerra a sessão |

**Só com login:**

| Método | Rota | O que faz |
|---|---|---|
| `GET` | `/clientes?pagina=1` | Lista em ordem alfabética, até 1.000 por página |
| `GET` | `/barbeiros?ativo=false` · `/servicos?ativo=false` | Lista os desativados |
| `GET` | `/clientes/{id}` · `/barbeiros/{id}` · `/servicos/{id}` | Busca um |
| `POST` | `/clientes` · `/barbeiros` · `/servicos` | Cadastra |
| `PUT` | `/clientes/{id}` · `/barbeiros/{id}` · `/servicos/{id}` | Atualiza |
| `DELETE` | `/clientes/{id}` | Exclui |
| `DELETE` | `/barbeiros/{id}` · `/servicos/{id}` | Desativa, mantendo o registro |
| `PATCH` | `/barbeiros/{id}/reativar` · `/servicos/{id}/reativar` | Reativa |
| `GET` | `/datas-fechadas` | Lista as datas fechadas de hoje em diante |
| `POST` | `/datas-fechadas` | Fecha uma data. Sem `barbeiroId`, vale para a barbearia toda |
| `DELETE` | `/datas-fechadas/{id}` | Reabre a data |
| `POST` | `/agendamentos` | Marca um horário |
| `GET` | `/agendamentos?barbeiroId=1&data=2027-01-15` | Mostra a agenda do dia de um barbeiro |
| `GET` | `/agendamentos/agenda?de=2027-01-15&ate=2027-01-21` | Mostra a agenda de todos, com total e valor previsto. Aceita `barbeiroId`, até 31 dias e até 2.500 agendamentos |
| `GET` | `/agendamentos/proximos` | Conta os que ainda vão começar nos próximos 30 dias e mostra o primeiro. Aceita `barbeiroId` |
| `GET` | `/agendamentos/recentes` | Lista os 50 últimos que entraram, do mais novo para o mais antigo |
| `GET` | `/agendamentos/em-dias-fechados` | Lista os que estão marcados em um dia que fechou depois |
| `GET` | `/agendamentos/{id}` | Busca um |
| `PATCH` | `/agendamentos/{id}/cancelar` | Cancela, mantendo o registro |

Um endpoint novo nasce protegido. Para deixá-lo livre, é preciso incluí-lo na lista do `SegurancaConfig`.

Fora do site e do Swagger, todo `POST`, `PUT`, `PATCH` e `DELETE` precisa repetir, no cabeçalho `X-XSRF-TOKEN`, o valor do cookie `XSRF-TOKEN` que a API envia. É a proteção contra CSRF.

Os serviços adicionais são opcionais. Para marcar, envie `"adicionalIds": [2, 3]` junto com o `servicoId`. Para consultar horários e dias livres, acrescente `&adicionalIds=2,3`.

Ao marcar, a resposta traz o `codigo` do cliente, usado em `/meu-horario`.

A API recusa, com status 422 e uma mensagem que diz o motivo:

- um horário que não seja na hora cheia ou na meia hora, como 09:15;
- um dia fechado;
- dois serviços de cabelo juntos, entre Corte, Corte e barba, Nevou e Luzes;
- Barba junto com "Corte e barba", que já inclui a barba;
- Corte e Barba separados, quando o barbeiro também faz "Corte e barba" e ele sai mais barato.

## 🚀 Como rodar

Você precisa do **JDK 21** e do **Docker** aberto.

Antes da primeira vez, crie o usuário e a senha da área da barbearia, como explica a seção [Login](#-login).

```bash
# 1. Suba o banco
docker compose up -d

# 2. Rode a API
./mvnw spring-boot:run
```

No Windows, use `.\mvnw spring-boot:run`.

Depois, abra o site em **http://localhost:8080**. Na primeira vez, clique em **Área da barbearia**, no topo da página, e entre. No celular, é o desenho de uma pessoa. Em **Cadastros**, adicione primeiro os serviços e depois os barbeiros, marcando o que cada um faz e os dias em que trabalha.

A documentação da API fica em **http://localhost:8080/swagger-ui.html** e também pede o login.

## 🔒 Login

A área da barbearia tem um único usuário administrador, definido em duas variáveis de ambiente:

| Variável | Valor |
|---|---|
| `ADMIN_USUARIO` | O nome que você vai digitar para entrar |
| `ADMIN_SENHA` | Uma senha longa, como uma frase com mais de 12 caracteres |

No Windows:

1. No menu Iniciar, procure por **Editar as variáveis de ambiente para sua conta** e abra.
2. Na lista de cima, clique em **Novo**. No nome, escreva `ADMIN_USUARIO`. No valor, o usuário que você escolheu. Clique em **OK**.
3. Clique em **Novo** outra vez e faça o mesmo com `ADMIN_SENHA` e a sua senha.
4. Clique em **OK** para fechar a janela. Depois, feche e abra de novo o terminal ou o editor e rode a API.

Bom saber:

- Não existe senha padrão. Se faltar uma das variáveis, a área fica bloqueada, o log diz qual falta e o site do cliente continua funcionando.
- O login vale por 8 horas sem uso. Com a Agenda aberta, ele não acaba.
- Ele fica no banco e continua valendo quando a API reinicia. Trocar o usuário ou a senha encerra todos os logins abertos.
- Depois de 10 erros em 15 minutos no mesmo endereço de rede, é preciso esperar.
- O cookie da sessão é `HttpOnly` e `SameSite=Lax`, e passa a `Secure` quando o acesso é por HTTPS.
- Na internet, use sempre HTTPS. Na [Vercel](#%EF%B8%8F-vercel-e-neon), tudo já vem configurado. Em outra hospedagem com um proxy na frente da API, defina também `SERVER_FORWARD_HEADERS_STRATEGY=native`, para ela reconhecer o HTTPS e o endereço de cada visitante.
- **Nunca** coloque a senha no código ou no Git.

## 🏪 Dados da barbearia

Ficam em `src/main/resources/application.yml`. Preencha entre as aspas e reinicie a API:

```yaml
barbearia:
  dados:
    nome: "Barbearia do Zé"
    whatsapp: "(21) 99999-1234"
    endereco: "Rua das Flores, 10, Centro"
    instagram: "@barbeariadoze"
```

- O nome aparece no rodapé, no título das páginas e, quando cabe na tela, também no topo. Os contatos aparecem no rodapé, com link.
- O que estiver vazio não aparece no site.
- WhatsApp ou Instagram em um formato inválido também não aparece, e o log explica como corrigir.
- Para não publicar algum dado no Git, deixe o campo vazio e use uma variável de ambiente: `BARBEARIA_DADOS_NOME`, `BARBEARIA_DADOS_WHATSAPP`, `BARBEARIA_DADOS_ENDERECO` ou `BARBEARIA_DADOS_INSTAGRAM`.

## 🔑 Meu horário

- O código tem 10 letras e números sorteados, como `ABCDE-FGHJK`, e aparece uma única vez, na confirmação.
- O banco guarda só um resumo do código (SHA-256). Um código perdido não pode ser recuperado, e nesse caso a barbearia cancela pela Agenda.
- Se o código e o telefone não forem do mesmo agendamento, a mensagem é sempre a mesma e não diz qual dos dois está errado.
- Depois de 10 erros em 15 minutos no mesmo endereço de rede, é preciso esperar.
- Agendamentos feitos antes dessa função continuam valendo, mas não têm código.

## 🔔 Aviso no celular

É opcional e vem desligado. Ao agendar e ao cancelar, a barbearia recebe o que precisa para falar com o cliente:

```text
Novo agendamento
Cliente: Ana Lima
Telefone: (21) 99999-1234
Serviço: Corte
Adicionais: Sobrancelha
Barbeiro: Carlos
Data: 15/01/2027 às 14:00
Conversar: https://wa.me/5521999991234
```

- Os adicionais só aparecem quando existem, e o link, quando o telefone é um celular.
- O nome é o que a pessoa digitou naquele agendamento, mesmo que o telefone já tenha cadastro com outro nome. Quebras de linha, links e formatação são retirados, e um nome muito longo é cortado.
- O código do cliente não vai no aviso. O nome, o telefone e a chave não vão para os logs.
- O nome e o telefone passam pelo serviço do canal escolhido. No site, a etapa Contato avisa que os dados são enviados à barbearia.

Para ligar, crie as variáveis de ambiente do canal escolhido e reinicie a API:

| Variável | Valor |
|---|---|
| `AVISO_CANAL` | `whatsapp`, `telegram` ou `nenhum` (padrão) |
| `AVISO_WHATSAPP_TELEFONE` | Seu número com código do país, como `+5521999991234` |
| `AVISO_WHATSAPP_CHAVE` | A chave que o [CallMeBot](https://www.callmebot.com/blog/free-api-whatsapp-messages/) envia para o seu WhatsApp |
| `AVISO_TELEGRAM_TOKEN` | O token que o [BotFather](https://t.me/BotFather) mostra ao criar o bot |
| `AVISO_TELEGRAM_CHAT` | O ID da conversa que recebe os avisos |

No Windows, o passo a passo é o mesmo do [Login](#-login).

- O aviso sai depois que o agendamento é salvo e antes de a API responder. Ele tem 3 segundos para isso. Se falhar ou demorar, o agendamento continua valendo.
- Se faltar alguma variável, a API funciona normalmente e o log diz qual falta, sem mostrar os valores.
- O CallMeBot é um serviço de terceiros, gratuito só para uso pessoal.
- **Nunca** coloque telefone, chave ou token no código ou no Git.

## ☁️ Vercel e Neon

A API está preparada para rodar no [Container Runtime](https://vercel.com/docs/functions/runtimes/container) da Vercel, com o PostgreSQL no [Neon](https://neon.com). No computador, nada muda.

1. Na Vercel, crie um projeto a partir deste repositório. O `vercel.json` já escolhe o contêiner e a região de São Paulo. A primeira publicação não funciona, porque ainda falta o banco.
2. Na aba **Storage** do projeto, crie e conecte um banco do Neon na região de São Paulo, sem prefixo nas variáveis. As que começam com `PG` aparecem sozinhas.
3. Em **Settings**, **Environment Variables**, crie as outras. Marque as senhas e as chaves como **Sensitive**.
4. Deixe todas só em **Production**, para uma publicação de teste não mexer nos dados de verdade.
5. Publique de novo. Uma variável nova ou alterada só vale para as próximas publicações.

| Variável | Obrigatória | O que é |
|---|---|---|
| `PORT` | Sim | A porta em que a API atende e para onde a Vercel manda os pedidos. Use `8080` |
| `PGHOST` · `PGDATABASE` · `PGUSER` · `PGPASSWORD` | Sim | O banco. O Neon cria as quatro |
| `PGHOST_UNPOOLED` | Não | O endereço direto do banco, usado só para criar as tabelas. O Neon também cria |
| `ADMIN_USUARIO` · `ADMIN_SENHA` | Sim | O [login](#-login) da área da barbearia |
| `AVISO_CANAL` e as outras `AVISO_` | Não | O [aviso no celular](#-aviso-no-celular) |
| `BARBEARIA_DADOS_`… | Não | Os [dados da barbearia](#-dados-da-barbearia), se não estiverem no `application.yml` |

Bom saber:

- O `Dockerfile` liga o perfil `producao`: banco só com SSL e certificado conferido, poucas conexões por instância, cookies `Secure` e Swagger desligado.
- Se faltar uma variável do banco, a API não liga, e o log diz qual falta. O banco começa vazio, e o Flyway cria as tabelas na primeira vez.
- A Vercel desliga as instâncias sem uso. O primeiro acesso depois disso demora alguns segundos a mais.
- Nenhuma resposta pode passar de 4,5 MB. Ao trocar o vídeo da capa, em `static/videos/hero.mp4`, use um arquivo menor que isso. Um teste confere todos os arquivos do site.
- O IP de quem visita vem do cabeçalho que a Vercel escreve. Se outro proxy ficar na frente dela, os limites de tentativas contariam o endereço dele.
- Deixe ligada a **Deployment Protection** padrão, para as publicações antigas não ficarem abertas.

## 🧪 Testes

```bash
./mvnw test
```

Cada rota é testada com e sem login. Os testes de integração criam um PostgreSQL descartável no Docker, e um deles liga duas instâncias da API no mesmo banco. Com o Docker fechado, eles são ignorados. As regras que rodam no navegador são testadas com o Node 22 ou mais novo, se ele estiver instalado. Nenhum teste envia mensagens de verdade.

## 🗺️ Próximos passos

- [x] Cadastros de clientes, barbeiros e serviços
- [x] Agendamento sem horários sobrepostos
- [x] Consulta de horários livres
- [x] Site com agendamento, agenda e cadastros
- [x] Serviços por barbeiro, edição e reativação
- [x] Agenda com todos os barbeiros e avisos de novos agendamentos
- [x] Serviços adicionais, dias com vaga e dados da barbearia
- [x] Consulta e cancelamento pelo próprio cliente
- [x] Login da área da barbearia
- [x] Preparação para a Vercel, com o banco no Neon
- [x] Dias de trabalho, datas fechadas, fotos dos serviços e tema claro
- [x] Publicação na Vercel
- [x] Horários de 30 em 30 minutos e aviso com os dados do cliente
- [x] Combos, visual novo e agendamento feito primeiro para o celular
