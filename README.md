# 🚐 SafeWay — Backend

**SafeWay** é a API REST principal desenvolvida em **Java 21 com Spring Boot 3.5** para auxiliar motoristas de transporte escolar no controle diário de suas atividades.
O sistema oferece gestão de alunos, escolas, responsáveis, convites, chamadas (presenças), itinerários, otimização de rotas com Google Maps e publicação de eventos de alunos para o microserviço financeiro (`safeway-financial-api`).

---

## ✨ Funcionalidades

| Módulo           | Descrição                                                                       |
|------------------|---------------------------------------------------------------------------------|
| **Autenticação** | Registro, login, recuperação de senha (Redis + SMTP) e tokens S2S com JWT RSA. Roles: `DRIVER`, `GUARDIAN`, `ADMIN` (e `SERVICE` para chamadas S2S) |
| **Alunos**       | CRUD de alunos vinculados a escolas e transportes (`monthlyFee` em `BigDecimal`) |
| **Escolas**      | Cadastro de escolas com endereço geocodificado e nível de ensino                |
| **Responsáveis** | Gestão de responsáveis e convites (`GENERIC` e `STUDENT_SPECIFIC`)              |
| **Chamada**      | Controle diário de presença (`PRESENT`, `ABSENT`, `DELIVERED`)                  |
| **Itinerários**  | Criação de itinerários com alunos e escolas associados                          |
| **Rotas**        | Otimização de rotas via Google Maps / Route Optimization API                    |
| **Transportes**  | Cadastro de veículos (modelo, placa única, capacidade)                          |
| **Endereços**    | Gerenciamento de endereços com geocodificação                                   |
| **Usuários**     | Gestão de contas, foto de perfil e contratos Feign para o financeiro            |

---

## 🏗 Arquitetura

O projeto combina Clean Architecture no módulo `auth/` e arquitetura em camadas no domínio operacional:

```
src/main/java/com/safeway/tech/
├── api/
│   ├── controllers/    # REST Controllers
│   └── dto/            # Data Transfer Objects (records)
├── auth/               # Módulo de autenticação (core/application, port, infrastructure)
├── client/             # GoogleOptimizationClient
├── config/             # Security, RateLimit (Redis + fallback), RedisCache, Flyway, Swagger, CORS
├── domain/
│   ├── models/         # Entidades JPA (estendem BaseEntity com UUID CHAR(36) e soft-delete)
│   └── enums/          # Enumerações (UserRole, AttendanceStatusEnum, InvitationStatusEnum...)
├── infra/
│   ├── config/         # SchedulingConfig
│   ├── exception/      # Tratamento global de exceções (400/401/403/404/500)
│   └── messaging/      # RabbitMQ + Transactional Outbox (outbox_events, relay, scheduler)
├── repository/         # Spring Data JPA Repositories + AttendanceSpecs
└── service/
    ├── services/       # Serviços de domínio
    ├── implementations/# Implementações auxiliares
    └── mappers/        # Conversores entidade ↔ DTO
```

---

## 🛠 Tecnologias

| Tecnologia                                   | Versão   | Propósito                             |
|----------------------------------------------|----------|---------------------------------------|
| **Java**                                     | 21       | Linguagem                             |
| **Spring Boot**                              | 3.5.5    | Framework principal                   |
| **Spring Security + OAuth2 Resource Server** | —        | Autenticação JWT (RSA)                |
| **Spring Data JPA**                          | —        | Persistência (ORM)                    |
| **Spring WebFlux**                           | —        | Chamadas HTTP reativas                |
| **Spring Cloud OpenFeign**                   | 2025.0.1 | Client HTTP declarativo               |
| **Spring AMQP**                              | —        | Mensageria com RabbitMQ               |
| **MySQL**                                    | latest   | Banco de dados em produção            |
| **H2**                                       | —        | Banco em memória (desenvolvimento)    |
| **Lombok**                                   | —        | Redução de boilerplate                |
| **SpringDoc OpenAPI**                        | 2.8.13   | Documentação Swagger UI               |
| **Google Maps Services**                     | 2.2.0    | Geocodificação e rotas                |
| **Maven**                                    | —        | Gerenciamento de dependências e build |
| **Docker**                                   | —        | Contêineres MySQL                     |

---

## ⚙ Configuração

```properties
# JWT — configure um par RSA local (nao versionar a chave privada)
jwt.public.key=classpath:keys/pub.key
jwt.private.key=classpath:keys/pri.key
# Banco de dados (H2 para dev ou MySQL para produção)
spring.datasource.url=jdbc:h2:mem:safewaydb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=MySQL
spring.datasource.driver-class-name=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=
# RabbitMQ
spring.rabbitmq.host=localhost
spring.rabbitmq.port=5672
spring.rabbitmq.username=guest
spring.rabbitmq.password=guest
# Google Maps (opcional)
google.projectId=SEU_PROJECT_ID
google.maps.api.key=SEU_API_KEY
```

---

## 🔗 Endpoints principais

Bodies JSON para todos os endpoints que recebem corpo, ordem sugerida de
execucao e lista dos endpoints sem body estao em
[docs/endpoint-bodies/README.md](docs/endpoint-bodies/README.md).
Os exemplos usam enderecos reais de Sao Caetano do Sul/SP e dados pessoais
ficticios; substitua os placeholders pelos IDs retornados pela sua instancia.

### Autenticação (`/auth` e `/auth/v2`) — acesso público (com Rate Limit distribuído no Redis)

| Método | Rota                    | Descrição                                      |
|--------|-------------------------|------------------------------------------------|
| `POST` | `/auth/register`        | Registrar novo motorista e transporte          |
| `POST` | `/auth/login`           | Autenticar e obter token JWT RS256             |
| `POST` | `/auth/forgot-password` | Enviar código de recuperação (6 dígitos, SMTP) |
| `POST` | `/auth/reset-password`  | Validar código e redefinir senha               |
| `POST` | `/auth/token/service`   | Emitir JWT de serviço S2S (`tokenType=service`)|

**Exemplo — Registro:**

POST /auth/register

```json
{
  "name": "Motorista Teste Safeway",
  "email": "motorista.safeway@example.com",
  "password": "TesteLocal2026!",
  "phoneNumber": "11900000001",
  "transport": {
    "licensePlate": "TST1A23",
    "model": "Mercedes-Benz Sprinter",
    "capacity": 20
  }
}
```

**Exemplo — Login:**

POST /auth/login

```json
{
  "email": "motorista.safeway@example.com",
  "password": "TesteLocal2026!"
}
```

---

### Vincular um responsavel existente a um aluno

O `POST /guardians` cadastra um responsavel avulso. Para vincula-lo a um aluno
ja cadastrado, use os IDs retornados pela API:

```http
PUT /students/{studentId}/guardians/{guardianId}
Authorization: Bearer <token>
```

Nao ha corpo na requisicao. O retorno e `204 No Content`. Repetir a chamada
nao duplica o vinculo; um vinculo anteriormente removido e reativado.
O aluno deve estar ativo no transporte atual, e o responsavel deve estar ativo
e acessivel ao usuario autenticado (proprio ou ja vinculado ao transporte).

| Metodo | Rota | Descricao |
|--------|------|-----------|
| `GET` | `/students/{studentId}/guardians` | Listar responsaveis ativos vinculados |
| `DELETE` | `/students/{studentId}/guardians/{guardianId}` | Remover somente o vinculo, sem excluir o responsavel |

Os endpoints exigem autenticacao. Recursos fora do escopo retornam `404`.
O cadastro de aluno continua aceitando novos responsaveis pelo campo `guardian`;
para reutilizar um cadastro existente em outro aluno, use o `PUT` acima.

## 🗄 Banco de dados

### Principais tabelas

`users` · `user_photos` · `transports` · `addresses` · `schools` · `students` · `guardians` ·
`guardian_students` · `guardian_invitations` · `routes` · `route_students` · `route_schools` ·
`attendances` · `attendance_students` · `outbox_events`

*(Mensalidades e pagamentos vivem no banco próprio do microserviço `safeway-financial-api`.)*

### UUIDs no H2 e MySQL

As migracoes usam `CHAR(36)` para IDs e chaves estrangeiras. O `BaseEntity`
mapeia UUIDs explicitamente como texto, preservando o formato
`xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx` nas gravacoes e consultas.

Registros gravados antes dessa correcao podem conter IDs corrompidos no H2.
Em desenvolvimento com H2 em memoria (`jdbc:h2:mem:...`), encerrar e iniciar
a API novamente recria o banco vazio e perde todos os dados dessa instancia.
Depois disso, cadastre o usuario, faca login e substitua o token no Swagger.
Em bancos persistentes, preserve os dados e avalie uma migracao antes de alterar
registros existentes; a mudanca de mapeamento nao repara IDs antigos.

---

## 🐇 Mensageria (RabbitMQ + Transactional Outbox)

O sistema utiliza **RabbitMQ** com o padrão **Transactional Outbox** (`outbox_events`) para eventos assíncronos de alunos: o `EventPublisher` grava o payload JSON na mesma transação `@Transactional` de `StudentService`, e o `OutboxEventRelay`/`OutboxEventScheduler` despacham assincronamente com `SKIP LOCKED`, backoff exponencial e limpeza periódica de eventos enviados.

| Exchange         | Routing Key        | Evento           |
|------------------|--------------------|------------------|
| `aluno.exchange` | `aluno.criado`     | Aluno cadastrado |
| `aluno.exchange` | `aluno.atualizado` | Aluno atualizado |
| `aluno.exchange` | `aluno.inativado`  | Aluno inativado  |

---

## 🗺 Google Maps API

O módulo de rotas utiliza as APIs do Google para:

- **Geocodificação** de endereços (latitude/longitude)
- **Otimização de rotas** via Cloud Fleet Routing / Route Optimization API

### Configuração

1. Crie um projeto no [Google Cloud Console](https://console.cloud.google.com/)
2. Ative as APIs **Geocoding**, **Directions** e **Route Optimization**
3. Gere uma **API Key** e um arquivo de **Service Account** (JSON)
4. Configure no `application.properties`:
   ```properties
   google.projectId=SEU_PROJECT_ID
   google.maps.api.key=SEU_API_KEY
   ```
5. Defina a variável de ambiente para o service account:
   ```bash
   set GOOGLE_APPLICATION_CREDENTIALS=caminho/para/credentials.json
   ```

> Se as credenciais do Google não estiverem configuradas, o restante da aplicação funciona normalmente — apenas os
> endpoints de rotas/otimização retornarão erro.

## Configurar chaves para JWT

O login e a validacao de tokens usam `jwt.private.key` e `jwt.public.key`.
As duas chaves devem pertencer ao mesmo par RSA. A aplicacao recusa a inicializacao
se uma chave estiver ausente, invalida ou nao corresponder ao par; nao gera chaves temporarias.
As propriedades `auth.v2.jwt.*` nao sao usadas para carregar as chaves.

Para criar um novo par local, sem sobrescrever chaves de um ambiente existente:

```powershell
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out pri.key
openssl pkey -in pri.key -pubout -out pub.key
```

Configure `jwt.private.key` e `jwt.public.key` com os caminhos desses arquivos,
ou coloque-os em `src/main/resources/keys/` para os caminhos `classpath:` do exemplo.
Nao versione a chave privada.

Se `/users/me` retornar `401` com `Invalid signature`, confira se o token veio
do mesmo ambiente e se o login e a API usam o mesmo par. Depois de corrigir as
chaves, reinicie a API e faca login novamente: tokens assinados com a chave anterior
nao serao aceitos. No **Authorize** do Swagger, informe apenas o JWT, sem o prefixo
`Bearer` (o Swagger adiciona esse prefixo).

---

## 📁 Estrutura do projeto

```
back-end/
├── docker/
│   └── docker-compose.yml          # MySQL containers
├── src/
│   ├── main/
│   │   ├── java/com/safeway/tech/  # Código-fonte Java
│   │   └── resources/
│   │       ├── application.properties
│   │       └── keys/               # Chaves RSA (pub.key, pri.key)
│   └── test/                       # Testes
├── pom.xml                         # Dependências Maven
├── mvnw / mvnw.cmd                 # Maven Wrapper
└── README.md
```

---

## 📄 Licença

Este projeto é desenvolvido para fins acadêmicos.

---

## 🚀 Publicação da imagem no ECR

### 1) Login no ECR

```bash
AWS_REGION=us-east-1
AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
ECR_REGISTRY="$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"

aws ecr get-login-password --region "$AWS_REGION" \
   | docker login --username AWS --password-stdin "$ECR_REGISTRY"
```

### 2) Build e push da imagem do Core API

```bash
TAG=latest
AWS_REGION=us-east-1
AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
ECR_REGISTRY="$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"

docker build -t "$ECR_REGISTRY/safeway-core:$TAG" .
docker push "$ECR_REGISTRY/safeway-core:$TAG"
```

### 3) Atualizar rollout na infra

No projeto `safeway-infra`, confirme a imagem em `terraform.tfvars`:

```hcl
core_api_image = "<account>.dkr.ecr.us-east-1.amazonaws.com/safeway-core:latest"
```

Depois aplique:

```bash
cd ../safeway-infra
terraform apply
```