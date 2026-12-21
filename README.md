# ms-workspace-management

Microserviço responsável pela gestão de workspaces, RBAC e convites por e-mail do ecossistema **Switchboard**. Faz parte da **Fase 2** da plataforma (adaptado para ms-auth na **Fase 3.1**).

> **ms-auth gerencia:** autenticação (JWT, refresh token, sessão, login, logout, registro).
> **Este serviço gerencia:** workspaces, papéis por workspace e convites por e-mail.

---

## Stack

| Componente        | Tecnologia                              |
|-------------------|-----------------------------------------|
| Linguagem         | Java 25                                 |
| Framework         | Spring Boot 4.0.6                       |
| Banco de dados    | PostgreSQL 16                           |
| Migrations        | Flyway                                  |
| Event Bus         | Kafka 4.0 (KRaft, sem ZooKeeper)        |
| Autenticação      | ms-auth (Spring Authorization Server)   |
| E-mail            | Resend (SMTP) / MailHog (dev)           |
| Testes            | JUnit 5 · Mockito · Testcontainers      |

---

## Arquitetura

O serviço segue **arquitetura hexagonal** com pacotes organizados por feature dentro de cada camada:

```
domain/
  workspace/    ← Workspace, WorkspaceMember, WorkspaceRole
  invite/       ← Invite, InviteStatus
  exception/    ← exceções de domínio

application/
  TenantContext.java   ← contexto de workspace e usuário por request (ThreadLocal)
  port/in/             ← interfaces de casos de uso
  port/out/            ← interfaces de repositórios e publishers
  service/             ← orquestração dos casos de uso

adapter/
  in/web/
    workspace/  ← WorkspaceController, InviteController
    invite/     ← InviteAcceptController
    config/     ← SecurityConfig
    filter/     ← TenantExtractorFilter, WorkspaceMembershipFilter, CorrelatorFilter
    request/    ← DTOs de entrada
    response/   ← DTOs de saída
  out/
    persistence/
      workspace/ ← adapters e repositórios JPA de workspace
      invite/    ← adapters e repositórios JPA de invite
      entity/    ← entidades JPA
    messaging/  ← eventos gravados no banco e enviados ao Kafka
    mail/       ← envio de e-mail via Resend/JavaMailSender
```

### Regra de dependências

```
adapter/in/web  →  port/in  →  service  →  port/out  →  adapter/out/*
domain          ←  nunca importa camadas acima
```

---

## Multi-tenancy: schema compartilhado

Todas as tabelas vivem no schema `public`. O isolamento por workspace é feito via coluna `workspace_id` em cada tabela, filtrada pelos adapters de persistência com base no `TenantContext`.

| Schema   | Tabelas                                                                     |
|----------|-----------------------------------------------------------------------------|
| `public` | `workspaces`, `workspace_members`, `invites`, `invite_tokens`, `invite_emails`, `applications` |

### Como o contexto de workspace funciona

O papel vem sempre do banco, nunca do token, então mudanças valem na hora. Se o token tiver `workspace_id` (emitido pelo ms-auth na troca por workspace), ele só é aceito nas rotas daquele workspace. O isolamento é feito na cadeia de filtros:

```
Request /workspaces/{id}/...
  ↓
BearerTokenAuthenticationFilter   valida assinatura JWT via JWKS do ms-auth
  ↓
TenantExtractorFilter              lê claims do JWT emitidos pelo ms-auth:
                                     TenantContext.setUserId(sub)
                                     TenantContext.setUserEmail(email)
                                     TenantContext.setUserName(name)
  ↓
WorkspaceMembershipFilter          extrai {id} do path
                                   → 403 se o token for de outro workspace
                                   SELECT role FROM workspace_members
                                     WHERE workspace_id = {id} AND user_id = sub
                                   → 403 se não for membro
                                   → TenantContext.setWorkspaceId({id})
                                   → concede ROLE_<papel> à requisição
  ↓
Controller / Service               usa TenantContext sem tocar em workspace_id
  ↓
Adapters de persistência           workspaceId = TenantContext.getWorkspaceId()
                                   todas as queries filtram por workspace_id
  ↓
TenantExtractorFilter (finally)    TenantContext.clear()
```

`POST /workspaces` (criação) é excluído do `WorkspaceMembershipFilter` — o usuário ainda não é membro. Rotas de convite sem workspace no path (`/invites/accept`, `/invites/info`) resolvem o workspace via lookup no `invite_tokens`.

---

## Endpoints

Base path: `/users/v1`

### Workspaces e membros

| Método   | Rota                                        | Descrição              | Auth        |
|----------|---------------------------------------------|------------------------|-------------|
| `POST`   | `/workspaces`                               | Cria workspace         | JWT         |
| `GET`    | `/workspaces/{id}/members`                  | Lista membros          | JWT         |
| `PATCH`  | `/workspaces/{id}/members/{userId}/role`    | Altera papel do membro | JWT (admin) |
| `DELETE` | `/workspaces/{id}/members/{userId}`         | Remove membro          | JWT (admin) |
| `GET`    | `/me/workspaces`                            | Workspaces do usuário, do último acessado ao nunca acessado | JWT |
| `POST`   | `/workspaces/{id}/access`                   | Registra a entrada ou troca de workspace | JWT (membro) |

### Convites

| Método  | Rota                       | Descrição                             | Auth        |
|---------|----------------------------|---------------------------------------|-------------|
| `POST`  | `/workspaces/{id}/invites` | Convida por e-mail                    | JWT (admin) |
| `GET`   | `/workspaces/{id}/invites` | Lista convites pendentes, inclusive vencidos, com a situação do e-mail | JWT (admin) |
| `POST`  | `/workspaces/{id}/invites/{inviteId}/resend` | Põe o e-mail de volta na fila e renova a validade (72 h, mesmo link) | JWT (admin) |
| `DELETE` | `/workspaces/{id}/invites/{inviteId}` | Revoga o convite e invalida o link | JWT (admin) |

### Aplicações

| Método | Rota | Descrição | Auth |
|--------|------|-----------|------|
| `POST` | `/workspaces/{id}/applications` | Cria a aplicação e mostra o secret uma única vez | JWT (admin) |
| `GET` | `/workspaces/{id}/applications` | Lista as aplicações ativas, sem secret | JWT (admin) |
| `POST` | `/workspaces/{id}/applications/{applicationId}/secret` | Gera um secret novo e invalida o anterior | JWT (admin) |
| `DELETE` | `/workspaces/{id}/applications/{applicationId}` | Revoga a credencial e mantém o registro | JWT (admin) |

A criação garante o acesso de leitura no `ms-feature-flags-management` (`FEATURE_FLAGS_URL`) e cria o client no `ms-auth` (`MS_AUTH_URL`), com a credencial `MS_AUTH_CLIENT_ID`/`MS_AUTH_CLIENT_SECRET` e o escopo `applications:manage`. Se um deles falhar, a resposta é 503 e o cadastro é desfeito. Depois de revogada, a aplicação não obtém novos tokens, mas um acesso já aberto ao Consul pode durar até cerca de 20 min.

| Método | Rota | Descrição | Auth |
|--------|------|-----------|------|
| `POST`  | `/invites/info`            | Retorna o convite (e-mail, workspace, papel, validade, situação e quem convidou); o token vai no corpo | público     |
| `POST`  | `/invites/accept`          | Aceita o convite e entra no workspace; responde `{"workspaceId": "..."}` | JWT         |

### RBAC

| Papel    | Permissões                                             |
|----------|--------------------------------------------------------|
| `ADMIN`  | Acesso total: membros, convites, configurações |
| `EDITOR` | Cria e edita flags; não gerencia membros               |
| `VIEWER` | Leitura apenas                                         |

O papel é exigido no endpoint com `@MinimumRole(WorkspaceRole.ADMIN)`, que vale para o papel indicado e os acima dele (`ADMIN > EDITOR > VIEWER`). Papel insuficiente recebe `403`. Toda rota de escrita em `/workspaces/{id}/**` precisa da annotation; `MinimumRoleTest` falha se uma rota nova ficar sem ela.

O workspace sempre mantém ao menos um `ADMIN`: remover ou rebaixar o último recebe `409`.

---

## Convites

Fluxo completo:

1. **Admin envia convite** → `POST /workspaces/{id}/invites`
   - Token UUID gerado, salvo em `invites` e `invite_tokens`
   - O e-mail entra na fila na mesma transação e sai em segundo plano (veja [E-mail de convite](#e-mail-de-convite)); o convite vale mesmo antes do envio
   - E-mail HTML com link para o frontend: `{frontend-url}/invites#{token}`. O token vai depois do `#`, que o navegador não envia ao servidor, então ele não aparece nos logs de acesso
   - Evento `INVITED` gravado para envio ao tópico `user.invited`
   - Convite expira em **72 horas**. Vencido, aparece como `EXPIRED` nas respostas: o status é calculado na leitura, e o banco mantém `PENDING`
   - Convidar de novo um e-mail com convite vencido renova o convite (novo papel, mesmo link); com convite ainda válido, recebe `409`

2. **Convidado abre o link** → `POST /invites/info` com `{"token": "..."}` (público)
   - Frontend exibe quem convidou, workspace, papel e expiração

3. **Convidado se registra/autentica** no ms-auth via `POST /auth/register` (público) ou tela de login

4. **Convidado aceita** → `POST /invites/accept`
   - Valida: token existente, status PENDING, não expirado, e-mail do JWT == e-mail do convite
   - Adiciona membro ao workspace, marca convite como ACCEPTED, invalida o token

---

## E-mail de convite

Template HTML responsivo em `src/main/resources/templates/email/invite.html`. O envio é por SMTP, configurado por variáveis; sem elas, vai para um Mailpit em `localhost:1025`.

| Variável | Padrão | Prod (Resend) | dev e e2e (Mailpit) |
|---|---|---|---|
| `EMAIL_SMTP_HOST` | `localhost` | `smtp.resend.com` | `mailpit` |
| `EMAIL_SMTP_PORT` | `1025` | `465` | `1025` |
| `EMAIL_SMTP_SSL` | `false` | `true` | `false` |
| `EMAIL_SMTP_AUTH` | `false` | `true` | `false` |
| `EMAIL_USERNAME` | vazio | `resend` | vazio |
| `EMAIL_API_KEY` | vazio | Secret `switchboard` | vazio |
| `EMAIL_FROM` | `Switchboard <onboarding@resend.dev>` | o padrão | o padrão |
| `INVITE_FRONTEND_URL` | `http://localhost:5173` | `http://app.switchboard.io` | endereço do dashboard do ambiente |

| `EMAIL_QUEUE_INTERVAL` | `5s` | o padrão | o padrão |

### Fila de envio

Convidar ou reenviar grava o pedido de envio em `invite_emails`, na mesma transação do convite; a resposta volta sem esperar o provedor. Um schedule (`EMAIL_QUEUE_INTERVAL`) pega até 5 envios vencidos com `SELECT … FOR UPDATE SKIP LOCKED`, então várias réplicas nunca mandam o mesmo e-mail. Cada conversa com o provedor tem limite de 10 s, para um provedor travado não prender a fila.

| Resultado do envio | O que acontece |
|---|---|
| Aceito pelo provedor | `SENT` |
| Recusa definitiva (SMTP `5xx`, como endereço recusado) | `FAILED` na hora, com `emailFailure` `REJECTED` |
| Falha passageira (SMTP `4xx`, sem conexão) | Tenta de novo depois de 1 min, 5 min, 15 min e 1 h; na 5ª falha, `FAILED` com `UNAVAILABLE` |
| Convite revogado, aceito ou vencido antes do envio | O pedido sai da fila sem enviar |

`GET /workspaces/{id}/invites` traz `emailStatus` (`SENDING`, `SENT` ou `FAILED`) e `emailFailure`. Reenviar põe o e-mail de volta na fila e zera as tentativas. Convites criados antes da fila aparecem como `SENT`. Os logs de envio levam só o `inviteId`, nunca o endereço.

`INVITE_FRONTEND_URL` é o início do link do e-mail e precisa ser igual ao `PUBLIC_URL` do BFF do mesmo ambiente; senão, quem abre o link não consegue entrar. No cluster, os valores ficam em `k8s/common.env` e `k8s/<ambiente>.env`. Para mudar só um valor, faça o merge na `main` com um commit `chore` (não gera versão) e rode o job `deploy` do Jenkins com o serviço e a versão em branco. Todo deploy, automático ou manual, usa as variáveis da `main` daquele momento.

---

## Eventos Kafka

| Tópico             | Consumido por | `action`                                        | Campos próprios         |
|--------------------|---------------|-------------------------------------------------|-------------------------|
| `user.invited`     | ms-audit      | `INVITED`, `RESENT`, `REVOKED`, `ACCEPTED`      | `inviteeEmail`, `role`  |
| `workspace.events` | ms-audit      | `WORKSPACE_CREATED`, `MEMBER_ROLE_CHANGED`, `MEMBER_REMOVED`, `APPLICATION_CREATED`, `APPLICATION_REVOKED`, `APPLICATION_SECRET_RENEWED` | `resourceId`, `details` |

Todos trazem `eventId`, `occurredAt`, `correlator`, `workspaceId`, `actorId` (o UUID do `sub`) e `actorName` (o nome de quem fez a ação). Mudança de papel e remoção de membro trazem também `details.memberName`. O secret das aplicações nunca entra no evento.

O evento é gravado em `event_outbox` na mesma transação da mudança, e um schedule o envia (`KAFKA_RELAY_INTERVAL`, padrão de 5s). Com o Kafka fora do ar, ele espera no banco e sai quando o Kafka voltar. Um envio pode se repetir; quem consome descarta pelo `eventId`.

-----------------|---------------------------|---------------|-----------------------------------------------------|
| `user.invited`  | `InviteEventKafkaAdapter` | ms-audit      | `action` (`INVITED` ou `REVOKED`), `workspaceId`, `inviteeEmail`, `role`, `invitedBy`/`revokedBy` |

---

## Migrations Flyway

| Versão | Arquivo                                  | Conteúdo                                             |
|--------|------------------------------------------|------------------------------------------------------|
| V1     | `V1__create_workspaces.sql`              | Tabela `workspaces`                                  |
| V2     | `V2__create_invite_tokens.sql`           | Tabela `invite_tokens` (mapa token → workspace)      |
| V3     | `V3__create_workspace_scoped_tables.sql` | Tabelas `workspace_members`, `invites`, `api_tokens` |
| V4     | `V4__add_last_accessed_at_to_workspace_members.sql` | Coluna `last_accessed_at` e índice por usuário |
| V5     | `V5__drop_api_tokens.sql` | Remove a tabela `api_tokens` |
| V6     | `V6__create_applications.sql` | Tabela `applications`, com nome único entre as ativas do workspace |
| V7     | `V7__create_event_outbox.sql` | Tabela `event_outbox`, com os eventos à espera de envio |
| V8     | `V8__add_invited_by_to_invites.sql` | Coluna `invited_by` (nome de quem convidou) |
| V9     | `V9__create_invite_emails.sql` | Tabela `invite_emails`, a fila de envio dos e-mails de convite |

---

## Configuração

```yaml
spring:
  application:
    name: ms-workspace-management
  datasource:
    url: jdbc:postgresql://localhost:5432/ms_users_management
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://ms-auth:9000
  kafka:
    bootstrap-servers: localhost:9094
  mail:
    host: ${EMAIL_SMTP_HOST:localhost}
    port: ${EMAIL_SMTP_PORT:1025}
    username: ${EMAIL_USERNAME:}
    password: ${EMAIL_API_KEY:}

users:
  kafka:
    topics:
      user-invited: user.invited
      workspace-events: workspace.events
    relay-interval: 5s
  invite:
    base-url: http://localhost:8082/users/v1
    frontend-url: ${INVITE_FRONTEND_URL:http://localhost:5173}
    expiration-hours: 72
  mail:
    from: ${EMAIL_FROM:Switchboard <onboarding@resend.dev>}
    queue-interval: ${EMAIL_QUEUE_INTERVAL:5s}

server:
  port: 8082
  servlet:
    context-path: /users/v1
```

---

## Testes

```bash
./mvnw test
```

| Tipo                  | Ferramentas                          | Exemplo                                 |
|-----------------------|--------------------------------------|-----------------------------------------|
| Serviço (unit)        | JUnit 5 + Mockito                    | `WorkspaceServiceTest`                  |
| Persistence (integr.) | Testcontainers (PostgreSQL real)     | `WorkspaceMemberPersistenceAdapterTest` |
| Eventos (integração)  | Testcontainers (PostgreSQL + Kafka)  | `EventDeliveryTest`                     |
| Web (slice)           | `@WebMvcTest` + `@WithMockUser`      | `WorkspaceControllerTest`               |
| Smoke test            | Testcontainers (PostgreSQL + Kafka)  | `MsWorkspaceManagementApplicationTests` |
| OpenAPI spec          | `@SpringBootTest` + MockMvc + Testcontainers | `OpenApiSpecGeneratorTest`      |

> Nunca usa H2 ou bancos in-memory — todos os testes de persistência rodam contra PostgreSQL real via Testcontainers.

---

## Contexto no ecossistema Switchboard

```
Fase 1 — ms-feature-flags          ✅ concluída
Fase 2 — ms-workspace-management   ✅ concluída
Fase 3 — ms-auth                   ✅ concluída
Fase 3.1 — adaptação para ms-auth  ✅ este serviço, concluída
Fase 4 — Spring Cloud Gateway      ✅ concluída
Fase 4.1 — OpenAPI specs + pipelines ✅ este serviço, concluída
Fase 4.2 — Dockerfiles             ⏳
Fase 5 — ms-audit                  ⏳
Fase 6 — ms-dashboard (BFF)        ⏳
```

Documentação completa da plataforma: [`platform-ops/docs/architecture`](../platform-ops/docs/architecture)
