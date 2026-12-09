# ToolsChallenge

API REST para processamento, consulta e estorno de pagamentos com cartão de crédito, desenvolvida para o Tools Java Challenge [C].

## Tecnologias

- Java 21
- Spring Boot 4.1.3
- Maven
- Spring Data JPA
- H2
- JUnit

## Pré-requisitos

- JDK 21
- Maven 3.6.3 ou superior (ou o Maven integrado ao IntelliJ IDEA)

## Execução

Na raiz do projeto, execute:

```bash
mvn spring-boot:run
```

A aplicação inicia na porta 8080. Nesta etapa inicial, ainda não há endpoints implementados.

No IntelliJ IDEA, também é possível executar a classe `ToolsChallengeApplication` após importar o projeto Maven.

## Testes

```bash
mvn clean test
```

Os testes verificam o carregamento do contexto, a persistência das transações,
a unicidade do ID e os contratos JSON de pagamento e estorno.
No IntelliJ IDEA, use a janela Maven, em `Lifecycle`, para executar `clean` e `test`.
Os testes utilizam um banco H2 em memória, independente do banco da aplicação.

## Persistência e modelagem

O H2 grava os dados localmente em `data/`, pasta ignorada pelo Git.
Não é necessário instalar um servidor de banco de dados. O Hibernate atualiza
as tabelas automaticamente para simplificar a execução deste desafio.

A entidade `PaymentTransaction` representa uma transação, com ID textual único,
valor em `BigDecimal`, data e hora em `LocalDateTime` e status e modalidade
representados por enums. O repositório Spring Data JPA oferece as operações
básicas de persistência. Os DTOs preservam os nomes e os tipos textuais do JSON
especificado no desafio, sem expor a entidade diretamente.

O status de estorno `CANCELADO` está previsto no exemplo do desafio. O valor
original do pagamento será preservado mesmo após o estorno, apesar da divergência
entre os valores dos exemplos de solicitação e resposta no PDF.

Nesta etapa, a modelagem está pronta; os endpoints, as validações e o autorizador
serão implementados nos próximos incrementos. O banco local e a atualização
automática do esquema são escolhas para o desafio, não uma configuração de produção.

## Escopo

O projeto será desenvolvido incrementalmente, contemplando pagamento, consulta de transações por ID e listagem, estorno e validações de negócio. A autorização de pagamentos será simulada, sem integração com sistemas financeiros reais.
