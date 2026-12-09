# ToolsChallenge

API REST para processamento, consulta e estorno de pagamentos com cartão de crédito, desenvolvida para o Tools Java Challenge [C].

## Tecnologias

- Java 21
- Spring Boot 4.1.3
- Maven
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

O teste inicial verifica se o contexto do Spring é carregado corretamente.

## Escopo

O projeto será desenvolvido incrementalmente, contemplando pagamento, consulta de transações por ID e listagem, estorno e validações de negócio. A autorização de pagamentos será simulada, sem integração com sistemas financeiros reais.
