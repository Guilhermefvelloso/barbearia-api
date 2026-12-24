<div align="center">

# 💈 Barbearia API

**API REST de agendamento para barbearias**

![Java](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_4-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_17-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-CC0200?style=for-the-badge&logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Swagger](https://img.shields.io/badge/Swagger-85EA2D?style=for-the-badge&logo=swagger&logoColor=black)
![JUnit](https://img.shields.io/badge/JUnit-25A162?style=for-the-badge&logo=junit5&logoColor=white)

</div>

## ✨ Funcionalidades

- **Clientes:** cadastro com telefone único, guardado só com números.
- **Barbeiros:** cadastro com horário de início e fim do expediente.
- **Serviços:** catálogo com duração em minutos e preço.
- **Agendamentos:** marcação sem horários sobrepostos, com agenda do dia e cancelamento.
- **Horários livres:** opções de 15 em 15 minutos, dentro do expediente do barbeiro.
- **Erros claros:** a resposta mostra qual campo está errado e por quê.
- **Documentação interativa:** todos os endpoints podem ser testados pelo Swagger.

## 🏗️ Como funciona

```mermaid
flowchart LR
    A[Cliente HTTP] --> B[Controller]
    B --> C[Service]
    C --> D[Repository]
    D --> E[(PostgreSQL)]
```

| Camada | Responsabilidade |
|---|---|
| **Controller** | Recebe o pedido e valida os campos |
| **Service** | Aplica as regras e controla a transação |
| **Repository** | Conversa com o banco |
| **Flyway** | Cria e versiona as tabelas |

## 🔗 Endpoints

| Método | Rota | O que faz |
|---|---|---|
| `GET` | `/clientes` · `/barbeiros` · `/servicos` | Lista |
| `GET` | `/clientes/{id}` · `/barbeiros/{id}` · `/servicos/{id}` | Busca um |
| `POST` | `/clientes` · `/barbeiros` · `/servicos` | Cadastra |
| `PUT` | `/clientes/{id}` · `/barbeiros/{id}` · `/servicos/{id}` | Atualiza |
| `DELETE` | `/clientes/{id}` | Exclui |
| `DELETE` | `/barbeiros/{id}` · `/servicos/{id}` | Desativa, mantendo o registro |
| `POST` | `/agendamentos` | Marca um horário |
| `GET` | `/agendamentos?barbeiroId=1&data=2027-01-15` | Mostra a agenda do dia de um barbeiro |
| `GET` | `/agendamentos/{id}` | Busca um |
| `PATCH` | `/agendamentos/{id}/cancelar` | Cancela, mantendo o registro |
| `GET` | `/barbeiros/{id}/horarios-livres?data=2027-01-15&servicoId=1` | Mostra os horários livres, de 15 em 15 minutos |

## 🚀 Como rodar

Você precisa do **JDK 21** e do **Docker** aberto.

```bash
# 1. Suba o banco
docker compose up -d

# 2. Rode a API
./mvnw spring-boot:run
```

No Windows, use `.\mvnw spring-boot:run`.

Depois, abra **http://localhost:8080/swagger-ui.html**.

## 🧪 Testes

```bash
./mvnw test
```

Os testes de integração criam um PostgreSQL descartável no Docker. Com o Docker fechado, eles são ignorados.

## 🗺️ Próximos passos

- [x] Cadastros de clientes, barbeiros e serviços
- [x] Agendamento sem horários sobrepostos
- [x] Consulta de horários livres
- [ ] Notificações
- [ ] Login e interface web
