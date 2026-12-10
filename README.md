# ToolsChallenge

API REST de pagamentos com cartão de crédito, desenvolvida em Java para o Tools Java Challenge [C]. A aplicação permite registrar pagamentos, consultar transações e realizar estornos. A autorização é simulada, sem comunicação com sistemas bancários reais.

## Tecnologias

- Java 21 e Spring Boot 4.1.3
- Spring Web MVC, Spring Data JPA e Hibernate
- H2 e Maven
- JUnit, Mockito, AssertJ e JaCoCo

## Como executar

É necessário ter o JDK 21. Não é preciso instalar um banco de dados nem o Maven separadamente: o projeto inclui o Maven Wrapper, que baixa a versão 3.9.12 na primeira execução e verifica a integridade do download.

**Pelo IntelliJ IDEA:** abra o `pom.xml` como projeto Maven, configure o Project SDK e o JRE do Maven Runner para Java 21 e execute a classe `ToolsChallengeApplication`. O Maven integrado à IDE pode ser utilizado.

**Pelo terminal:** configure o JDK 21 no `JAVA_HOME` ou no `PATH` e execute um dos comandos abaixo na raiz do projeto. A primeira execução precisa de acesso à internet para baixar o Maven e as dependências. Em Linux/macOS, é necessário ter `unzip` e `sha256sum` ou `shasum` disponíveis.

Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run
```

Linux/macOS:

```bash
./mvnw spring-boot:run
```

A API fica disponível em `http://localhost:8080/api/v1/pagamentos`. Não há interface web na raiz da aplicação.

O H2 armazena os dados em `data/`, uma pasta ignorada pelo Git. As transações permanecem disponíveis após reiniciar a aplicação. O Hibernate cria e atualiza as tabelas automaticamente.

## Endpoints

| Método | Caminho | Retorno de sucesso |
| --- | --- | --- |
| POST | `/api/v1/pagamentos` | `201 Created` e transação registrada |
| GET | `/api/v1/pagamentos` | `200 OK` e lista de transações |
| GET | `/api/v1/pagamentos/{id}` | `200 OK` e transação |
| POST | `/api/v1/pagamentos/{id}/estorno` | `200 OK` e transação cancelada |

A consulta e o estorno por ID utilizam o identificador enviado no pagamento. O estorno não recebe corpo e não exclui o registro do banco.

As respostas de sucesso são JSON (`application/json`). Se informar o cabeçalho `Accept`, inclua `application/json` ou aceite qualquer formato (`*/*`). Um formato incompatível retorna HTTP 406 antes do processamento do pagamento ou estorno.

### Exemplo de pagamento

Envie um `POST /api/v1/pagamentos` com `Content-Type: application/json`:

```json
{
  "transacao": {
    "cartao": "4444********1234",
    "id": "0001",
    "descricao": {
      "valor": "500.50",
      "dataHora": "01/05/2021 18:30:00",
      "estabelecimento": "PetShop Mundo cão"
    },
    "formaPagamento": {
      "tipo": "AVISTA",
      "parcelas": "1"
    }
  }
}
```

Resposta de exemplo (`201 Created`):

```json
{
  "transacao": {
    "cartao": "4444********1234",
    "id": "0001",
    "descricao": {
      "valor": "500.50",
      "dataHora": "01/05/2021 18:30:00",
      "estabelecimento": "PetShop Mundo cão",
      "nsu": "1234567890",
      "codigoAutorizacao": "147258369",
      "status": "AUTORIZADO"
    },
    "formaPagamento": {
      "tipo": "AVISTA",
      "parcelas": "1"
    }
  }
}
```

O NSU e o código de autorização são gerados pela aplicação; os valores acima são ilustrativos. O cabeçalho `Location` indica a URL de consulta da transação. Para testar novamente o pagamento manualmente, utilize um ID diferente.

A consulta individual retorna o mesmo formato. A consulta geral retorna uma lista desses objetos, ordenada pelo ID (ou `[]` quando não houver registros). O estorno de um pagamento autorizado retorna o mesmo objeto com `descricao.status` igual a `CANCELADO`.

### Respostas de erro

| HTTP | Quando ocorre |
| --- | --- |
| 400 Bad Request | JSON inválido, campos ausentes ou regras de entrada não atendidas |
| 404 Not Found | ID não encontrado ou endereço inexistente |
| 405 Method Not Allowed | Método HTTP não disponibilizado |
| 406 Not Acceptable | Formato de resposta solicitado não suportado |
| 409 Conflict | ID duplicado, estorno não permitido ou conflito de atualização |
| 413 Content Too Large | Limite de tamanho da solicitação excedido, quando aplicável |
| 415 Unsupported Media Type | Tipo de conteúdo não suportado |
| 500 Internal Server Error | Falha inesperada durante o processamento |
| 503 Service Unavailable | Serviço temporariamente indisponível |

Os erros tratados pela aplicação seguem o formato Problem Details. Os campos `title` e `detail` estão em português e explicam o problema e, quando possível, como corrigi-lo. Os erros gerados fora do Spring MVC podem ter outro formato. Um `Accept` incompatível também pode impedir a entrega do corpo de erro. Por exemplo, para um ID duplicado:

```json
{
  "type": "about:blank",
  "title": "Conflito na transação",
  "status": 409,
  "detail": "Já existe um pagamento com esse ID. Consulte a transação existente ou use outro ID para um novo pagamento.",
  "instance": "/api/v1/pagamentos"
}
```

## Regras de negócio e decisões

O briefing define o contrato JSON e as operações, mas não especifica todas as regras de processamento. Foram adotadas as seguintes premissas:

- O ID é fornecido pelo cliente, tratado como texto e protegido pela chave primária do banco. Aceita de 1 a 255 letras ASCII, números, hífens ou sublinhados.
- Os campos de entrada devem respeitar os tipos textuais do JSON do desafio. Campos desconhecidos, duplicados e conteúdo adicional são rejeitados.
- O valor deve ser positivo, com até 17 dígitos inteiros e duas casas decimais. É tratado como `BigDecimal`, sem arredondamento de entradas inválidas. O valor original é preservado, apesar da divergência entre os exemplos do PDF.
- A data segue o formato `dd/MM/aaaa HH:mm:ss`, sem fuso horário; o estabelecimento deve ser preenchido e ter até 255 caracteres.
- O cartão deve estar mascarado (quatro dígitos iniciais, quatro a onze asteriscos e quatro dígitos finais). Use somente dados fictícios.
- `AVISTA` exige uma parcela; `PARCELADO LOJA` e `PARCELADO EMISSOR` exigem pelo menos duas, dentro do limite do tipo `int`.
- Cartões com final `0000` são negados pelo simulador; os demais cartões válidos são autorizados. Ambos os resultados são persistidos e retornam HTTP 201. O status de negócio é informado no JSON, independentemente do código HTTP de criação.
- O NSU possui dez dígitos e é gerado aleatoriamente, sem garantia de unicidade ou sequência. O código de autorização tem nove dígitos e é nulo em pagamentos negados.
- Apenas transações `AUTORIZADO` podem ser estornadas. O status `CANCELADO` foi incluído por constar no exemplo de estorno do briefing. Um segundo estorno, ou o estorno de um pagamento negado, retorna HTTP 409 com mensagens diferentes para explicar cada caso.

## Organização do código

O projeto utiliza uma arquitetura em camadas. O controller recebe a requisição, o service coordena as regras de negócio e o repository realiza a persistência. Os DTOs são separados da entidade JPA para manter o contrato externo independente do banco.

```text
src/main/java/com/toolschallenge/
├── config/       # Configuração da leitura de JSON
├── controller/   # Endpoints REST
├── dto/          # Contratos de entrada e saída
├── exception/    # Exceções de negócio e respostas HTTP
├── model/        # Entidade e enums
├── repository/   # Persistência
└── service/      # Validação, autorização e operações de pagamento
```

A injeção por construtor facilita os testes das dependências. As operações de escrita são transacionais, e o bloqueio otimista (`@Version`) protege contra atualizações concorrentes. A checagem prévia do ID e a chave primária evitam a criação de registros duplicados.

A estrutura foi mantida pequena, com responsabilidades claras e sem interfaces ou dependências criadas apenas por convenção.

## Testes automatizados

Para executar os testes, empacotar a aplicação e gerar o relatório de cobertura, utilize o Maven Wrapper na raiz do projeto.

Windows (PowerShell):

```powershell
.\mvnw.cmd clean verify
```

Linux/macOS:

```bash
./mvnw clean verify
```

No IntelliJ, abra a janela Maven e execute `clean` e depois `verify` em `Lifecycle`. A execução pelo Maven integrado à IDE continua sendo uma opção.

Os testes utilizam H2 em memória, separado do banco local da aplicação. A suíte inclui testes unitários, de contrato JSON, de persistência e de integração HTTP. São verificados os fluxos autorizados e negados, as modalidades de pagamento, consultas, estornos, validações de entrada, precisão monetária e conflitos de concorrência.

Após um build bem-sucedido, abra `target/site/jacoco/index.html` no navegador para consultar a cobertura de instruções, linhas e condições por pacote e classe. Os resultados dos testes ficam em `target/surefire-reports/`. Os relatórios são gerados localmente e não são versionados. Não há uma meta mínima de cobertura imposta ao build.

Na medição anterior aos últimos ajustes de testes, realizada em 10/12/2026, o relatório apresentou 97% de cobertura de instruções, 94,6% de linhas (228 de 241), 84% de ramificações e 100% das classes. Para conferir os números da versão atual, gere novamente o relatório com `verify`.

## Testando com o Postman

A [collection ToolsChallenge](postman/ToolsChallenge.postman_collection.json) contém 35 requisições com testes das respostas HTTP e dos dados retornados. Ela complementa a suíte Java e também verifica os títulos e as mensagens de erro retornados pela API.

1. Inicie a aplicação na porta 8080.
2. Importe o arquivo `postman/ToolsChallenge.postman_collection.json` no Postman.
3. Confira a variável `baseUrl` (`http://localhost:8080`, sem barra final). Não é necessário criar um environment; evite variáveis de ambiente com os mesmos nomes da collection.
4. Para testar tudo, selecione **Run collection** e mantenha a ordem original das requisições. Os códigos HTTP esperados aparecem nos nomes, inclusive nos cenários de erro.

| Pasta | Cenários |
| --- | --- |
| 01 - Pagamentos | À vista, parcelado loja, parcelado emissor e negado |
| 02 - Consultas | Uma consulta por pagamento, listagem geral e ID inexistente |
| 03 - Validações e erros | Duplicidade, entradas inválidas, JSON, Content-Type e Accept incompatíveis |
| 04 - Estornos | Cancelamento à vista, consulta após estorno, conflitos e ID inexistente |

### Testando manualmente

Execute o pagamento que deseja testar na pasta 01 e sua consulta correspondente na pasta 02. Cada pagamento gera um novo ID e armazena sua resposta em variáveis próprias (`avistaId`, `lojaId`, `emissorId` e `negadoId`). Repetir um pagamento não altera os IDs das outras modalidades.

A listagem geral retorna todos os registros do banco, inclusive os de execuções anteriores, independentemente de modalidade ou status. Ela funciona mesmo com o banco vazio. Não existe um endpoint de filtro por status; as consultas individuais utilizam o ID.

Para testar o estorno, crie um pagamento à vista e execute o primeiro request da pasta 04. O segundo consulta a transação cancelada, e o terceiro tenta repetir o estorno (HTTP 409). Para realizar outro estorno bem-sucedido, crie um novo pagamento à vista. Os parcelados não são cancelados neste roteiro. As verificações de preservação ao final das pastas 03 e 04 precisam dos quatro pagamentos; a verificação final também precisa do estorno e dos cenários de erro.

Cada execução completa bem-sucedida cria quatro registros, sendo um cancelado ao final. A collection não limpa o H2. Use somente dados fictícios no ambiente local. Os cenários de concorrência permanecem na suíte Java, pois o Runner executa o fluxo de forma sequencial.

## Limitações

A aplicação é uma solução para o desafio, não um sistema bancário de produção. Não há integração com emissores reais, autenticação, idempotência de operações externas ou garantia de unicidade do NSU. O H2 local e a atualização automática do esquema foram escolhidos para simplificar a execução e a avaliação.
