# lkd-validacao-erros-6-java · Validação e tratamento de erros no Spring Boot 4 (Bean Validation)

[![CI](https://github.com/LeaoSomogyi/lkd-validacao-erros-6-java/actions/workflows/ci.yml/badge.svg)](https://github.com/LeaoSomogyi/lkd-validacao-erros-6-java/actions/workflows/ci.yml)

![Java 25](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![Bean Validation 3.1](https://img.shields.io/badge/Bean%20Validation-3.1-59666C?logo=hibernate&logoColor=white)
![RFC 9457](https://img.shields.io/badge/ProblemDetail-RFC%209457-6B5FC7)
![MongoDB 8](https://img.shields.io/badge/MongoDB-8-47A248?logo=mongodb&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-compose-2496ED?logo=docker&logoColor=white)
![k6](https://img.shields.io/badge/k6-load%20test-7D64FF?logo=k6&logoColor=white)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)

Este repositório é o **post #6** da série **"ASP.NET Core vs Spring Boot"** no LinkedIn. A ideia da série
**não é eleger um vencedor**: é mostrar, com código rodando, como cada stack resolve o mesmo problema e
onde cada uma brilha. Este é o lado **Java 25 + Spring Boot 4.2 (Spring MVC) + Bean Validation**. O repo irmão, com o
**mesmo contrato HTTP e o mesmo formato de dados no MongoDB**, é o
[`lkd-validacao-erros-6-net`](https://github.com/LeaoSomogyi/lkd-validacao-erros-6-net) (.NET 10 + ASP.NET Core, com
**DataAnnotations e FluentValidation**). O índice da série e os textos dos posts ficam no
[`lkd-java-vs-net-posts`](https://github.com/LeaoSomogyi/lkd-java-vs-net-posts).

Tema deste post: **validação e tratamento de erros**. As duas stacks validam com anotações e respondem no mesmo padrão
(ProblemDetails, RFC 9457), mas cada uma deixa um pedaço diferente para você escrever:

- **O Spring** deixa a **exceção carregar o próprio erro**: `ProductNotFoundException` já sabe que é um 404, e ninguém
  escreve um handler para ela. Em troca, a **lista de campos inválidos** do 400 é montada à mão.
- **O .NET** entrega o 400 com a **lista de campos pronta** e pede código para mapear as **suas** exceções.

---

## Sumário

1. [O que este repo demonstra](#1-o-que-este-repo-demonstra)
2. [Arquitetura](#2-arquitetura)
3. [Como rodar](#3-como-rodar)
4. [Tour pelo código](#4-tour-pelo-código)
5. [Quem responde primeiro?](#5-quem-responde-primeiro)
6. [Anatomia de um ProblemDetails](#6-anatomia-de-um-problemdetails)
7. [Pegadinhas](#7-pegadinhas)
8. [Lado a lado com o .NET](#8-lado-a-lado-com-o-net)
9. [Pronto x à mão](#9-pronto-x-à-mão)
10. [E o FluentValidation do Java?](#10-e-o-fluentvalidation-do-java)
11. [Testes](#11-testes)
12. [Performance (k6)](#12-performance-k6)
13. [Estrutura de pastas](#13-estrutura-de-pastas)
14. [Licença](#14-licença)

---

## 1. O que este repo demonstra

1. **Validação declarativa** do corpo (`@Valid`) e de parâmetros (`limit`), com as mesmas regras e mensagens do .NET.
2. **O formato do 400:** `errors` por campo, em ordem estável. **À mão no Spring.**
3. **Exceção que já sabe o próprio erro:** 404 e 409 sem nenhum `@ExceptionHandler`. **Pronto no Spring.**
4. **Regra de negócio sem try/catch no controller:** o índice único do Mongo recusa o SKU repetido, e isso vira 409.
5. **Erros do próprio framework** no mesmo formato: JSON inválido, 401, 404 de rota, 405, 415 e 500.
6. **Quem responde primeiro:** sem chave **e** com corpo inválido, a resposta é 401.
7. **Configuração validada no startup:** chave de API em branco e o app não sobe.

### As regras de `POST` e `PUT`

| Campo | Regra | Mensagem |
|---|---|---|
| `name` | obrigatório (ausente, vazio ou só espaços) | `name is required` |
| `name` | até 100 caracteres | `name must have at most 100 characters` |
| `sku` | obrigatório (ausente, vazio ou só espaços) | `sku is required` |
| `sku` | `[A-Z0-9-]{3,20}` | `sku must be 3 to 20 characters: A-Z, 0-9 or '-'` |
| `price` | obrigatório | `price is required` |
| `price` | maior que 0 | `price must be greater than 0` |
| `price` | 6 dígitos inteiros e 2 decimais (zeros à direita não contam) | `price must have at most 6 integer digits and 2 decimals` |
| `stock` | obrigatório | `stock is required` |
| `stock` | de 0 a 100000 | `stock must be between 0 and 100000` |
| `limit` (query, padrão 20) | de 1 a 100 | `limit must be between 1 and 100` |

---

## 2. Arquitetura

### Camadas

```mermaid
flowchart LR
    Client(["Cliente HTTP"])

    subgraph Web["Camada web"]
        direction TB
        F["CorrelationIdFilter"]
        I["ApiKeyInterceptor<br/><i>POST/PUT/DELETE em /api/products</i>"]
        PC["ProductController<br/><i>@Valid · @Min/@Max</i>"]
        ADV["ApiExceptionHandler<br/><i>exceção → ProblemDetail</i>"]
    end

    PS["ProductService<br/><i>lança ProductNotFoundException</i>"]
    MR["MongoProductRepository<br/><i>DuplicateKeyException → DuplicateSkuException</i>"]
    DB[("MongoDB · lkd.products<br/>índice único sku_unique")]
    IDX["SkuIndexInitializer<br/><i>startup</i>"]

    Client --> F --> I --> PC --> PS --> MR --> DB
    IDX --> DB
    I -. 401 .-> ADV
    PC -. 400 .-> ADV
    PS -. 404 .-> ADV
    MR -. 409 .-> ADV
```

O controller não tem `if (inválido)`, `try/catch` nem `ResponseEntity.status(404)`. A única tradução de exceção do projeto
fica no repository, onde "o índice recusou" (infraestrutura) vira "o SKU já existe" (domínio).

### Por onde passa um erro

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente
    participant F as CorrelationIdFilter
    participant D as DispatcherServlet
    participant I as ApiKeyInterceptor
    participant PC as ProductController
    participant R as Service e Repository
    participant H as ApiExceptionHandler

    C->>F: POST /api/products
    F->>D: header e atributo X-Correlation-Id
    Note over D: HandlerMapping procura a rota
    D-->>H: 405 (método não existe na rota) · 404 (rota não existe)
    D->>I: preHandle
    I-->>H: 401 (sem chave ou chave errada)
    Note over D: lê o corpo
    D-->>H: 415 (Content-Type) · 400 Invalid JSON
    Note over D: @Valid / @Min / @Max
    D-->>H: 400 com errors por campo
    D->>PC: create(request)
    PC->>R: service.create
    R-->>H: 404 (não existe) · 409 (sku_unique recusou) · 500 (não previsto)
    Note over H: createResponseEntity põe type, instance e correlationId
    H-->>C: application/problem+json
```

### Formato no MongoDB (compartilhado com o .NET)

```js
{ _id: ObjectId("..."), name: "Teclado", sku: "KB-001", price: NumberDecimal("199.90"), stock: 10, createdAt: ISODate("...") }
```

**Novo neste post:** o índice único `sku_unique` em `{ sku: 1 }`, criado no startup pelos dois apps com a **mesma**
definição. Se a coleção já tiver SKUs repetidos (um volume antigo da série), o app avisa no log e sobe assim mesmo; qualquer
outro erro derruba o startup.

**Por que não consultar antes (`existsBySku`)?** Porque há uma corrida: duas requisições simultâneas passam pela consulta e
as duas gravam. O índice é a única checagem que o banco faz junto com a escrita, então ele é a fonte da verdade. (No .NET, um
`MustAsync` do FluentValidation consultando o banco tem o mesmo problema.)

---

## 3. Como rodar

**Pré-requisito: só Docker** (com Docker Compose v2). Nada de JDK ou Maven na máquina.

```bash
git clone https://github.com/LeaoSomogyi/lkd-validacao-erros-6-java.git
cd lkd-validacao-erros-6-java
docker compose up --build
```

A API sobe em **http://localhost:8081** (o repo .NET usa a 8082, então dá para rodar os dois juntos).

**Swagger UI: http://localhost:8081/swagger** (documento em
[`/openapi/v1.json`](http://localhost:8081/openapi/v1.json)). Para testar uma escrita por lá:

1. Clique em **Authorize**.
2. Informe `lkd-demo-key`, confirme em **Authorize** e feche a janela.
3. Abra `POST /api/products`, clique em **Try it out** e em **Execute** (o corpo de exemplo já vem preenchido).

| Variável | Default | Para quê |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017/lkd` (no compose: `mongodb://mongo:27017/lkd`) | conexão com o Mongo |
| `APP_API_KEY` | `lkd-demo-key` | chave exigida em POST/PUT/DELETE. Vazia, o app não sobe |

Para depurar na IDE, rode `docker run --rm -p 27017:27017 mongo:8` e a classe `LkdValidacaoErrosApplication` direto: este
projeto não depende de nenhum arquivo gerado pelo Maven.

### Todos os erros, com `curl`

```bash
BASE=http://localhost:8081
KEY='X-Api-Key: lkd-demo-key'
JSON='Content-Type: application/json'

curl -s $BASE/health                      # {"status":"UP","stack":"spring-boot-4"}
curl -s $BASE/api/validation              # {"engine":"bean-validation"}

# 201 + Location. Zeros à direita não contam: 199.900 também passaria
curl -si -X POST $BASE/api/products -H "$JSON" -H "$KEY" \
  -d '{"name":"Teclado","sku":"KB-001","price":199.90,"stock":10}'
ID=$(curl -s "$BASE/api/products?limit=1" | jq -r '.[0].id')

# 400: um erro por campo. O sku só com espaços leva duas mensagens (vazio E fora do formato)
curl -s -X POST $BASE/api/products -H "$JSON" -H "$KEY" \
  -d '{"name":"","sku":"   ","price":0.001,"stock":-1}'

# 400: validação de parâmetro (outra exceção no Spring, mesmo formato de resposta)
curl -s "$BASE/api/products?limit=0"

# 400 Invalid JSON: quebrado, tipo errado e corpo vazio dão a mesma resposta, sem "errors"
curl -s -X POST $BASE/api/products -H "$JSON" -H "$KEY" -d '{"name":'
curl -s -X POST $BASE/api/products -H "$JSON" -H "$KEY" -d '{"name":"Teclado","sku":"KB-002","price":"abc","stock":1}'
curl -s -X POST $BASE/api/products -H "$JSON" -H "$KEY"

# 401: sem chave, MESMO com o corpo inválido
curl -s -X POST $BASE/api/products -H "$JSON" -d '{"name":""}'
curl -s -X POST $BASE/api/products -H "$JSON" -H 'X-Api-Key: errada' -d '{}'

# 409: o SKU já existe (repare na extensão "sku")
curl -s -X POST $BASE/api/products -H "$JSON" -H "$KEY" \
  -d '{"name":"Outro","sku":"KB-001","price":5,"stock":1}'

# 404: produto inexistente, id que não é ObjectId e rota inexistente
curl -s $BASE/api/products/000000000000000000000000
curl -s $BASE/api/products/nao-e-objectid
curl -s $BASE/api/nada

# 405 com o header Allow, 415 e 500 (a mensagem da exceção só aparece no log)
curl -si -X PATCH $BASE/api/products/$ID -H "$JSON" -H "$KEY" -d '{}'
curl -s -X POST $BASE/api/products -H 'Content-Type: text/plain' -H "$KEY" -d 'oi'
curl -s $BASE/api/errors/boom
```

O mesmo roteiro, automatizado, está em [`scripts/smoke.sh`](scripts/smoke.sh) (idêntico ao do repo .NET):

```bash
docker compose up --build -d --wait mongo app
BASE_URL=http://localhost:8081 EXPECTED_ENGINE=bean-validation ./scripts/smoke.sh
```

### Configuração validada

```bash
docker compose run --rm -e APP_API_KEY= app     # não sobe: "app.api-key is required"
```

---

## 4. Tour pelo código

Base: `src/main/java/br/com/leaosomogyi/lkd/validacaoerros/`.

| Peça | Arquivo | O que olhar |
|---|---|---|
| Regras do corpo | [`dto/ProductRequest.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/dto/ProductRequest.java) | As anotações, com o equivalente .NET ao lado de cada campo. |
| Zeros à direita | [`validation/BigDecimalDigitsValidator.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/validation/BigDecimalDigitsValidator.java) + [`META-INF/services`](src/main/resources/META-INF/services/jakarta.validation.ConstraintValidator) | Troca o **validador** do `@Digits` sem trocar a **anotação**. |
| Regras do parâmetro | [`controller/ProductController.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/controller/ProductController.java) | `@Min`/`@Max` direto no `limit`, sem `@Validated` na classe. |
| O 400 por campo | [`web/ApiExceptionHandler.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/web/ApiExceptionHandler.java) | `handleMethodArgumentNotValid` e `handleHandlerMethodValidationException`. |
| O gancho único | o mesmo arquivo, `createResponseEntity` | `type`, `instance` e `correlationId` de **todo** erro. |
| 404 e 409 | [`domain/ProductNotFoundException.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/domain/ProductNotFoundException.java), [`domain/DuplicateSkuException.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/domain/DuplicateSkuException.java) | `extends ErrorResponseException`: status, title, detail e extensão viajam com a exceção. |
| 401 | [`web/ApiKeyInterceptor.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/web/ApiKeyInterceptor.java) | Roda antes da leitura do corpo. |
| Tradução do Mongo | [`repository/MongoProductRepository.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/repository/MongoProductRepository.java) | `catch (DuplicateKeyException)`, já traduzida pelo Spring Data. |
| Índice único | [`config/SkuIndexInitializer.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/config/SkuIndexInitializer.java) | Aviso para dados repetidos; qualquer outro erro derruba o app. |
| Configuração | [`config/AppProperties.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/config/AppProperties.java) | `@ConfigurationProperties` + `@Validated` + `@NotBlank`. |
| 500 proposital | [`controller/ErrorsController.java`](src/main/java/br/com/leaosomogyi/lkd/validacaoerros/controller/ErrorsController.java) | A mensagem fica no log, com o correlation id. |

---

## 5. Quem responde primeiro?

Uma requisição pode estar errada de várias formas ao mesmo tempo. Quem responde é a **primeira etapa que falha**:

| Ordem | Etapa no Spring MVC | Status | No ASP.NET Core |
|---|---|---|---|
| 1 | `Filter` (`CorrelationIdFilter`) | nenhum: só põe o id | middlewares (`UseExceptionHandler`, `UseStatusCodePages`) |
| 2 | `HandlerMapping` | 405 (e 404 de rota, quando nada mais atende) | roteamento (404/405) |
| 3 | `HandlerInterceptor` (`ApiKeyInterceptor`) | 401 | authorization filter |
| 4 | leitura do corpo (`HttpMessageConverter`) | 415, 400 `Invalid JSON` | model binding |
| 5 | `@Valid` / `@Min` / `@Max` | 400 com `errors` | `ModelStateInvalidFilter` (ou o filtro do FluentValidation) |
| 6 | controller, service e repository | 404, 409, 500 | action, `IExceptionHandler` |

Na prática:

- **Sem chave e com corpo inválido dá 401.** Quem não se identificou não recebe dicas sobre o formato do corpo. Do post #1 ao
  #5, o .NET respondia 400 nesse caso, porque a checagem da chave era um action filter; neste post ela virou authorization
  filter, e as duas stacks ficaram iguais.
- **`PATCH` dá 405 com ou sem chave:** a rota não aceita o método, então o interceptor nem chega a rodar.

---

## 6. Anatomia de um ProblemDetails

```json
{
  "type": "https://tools.ietf.org/html/rfc9110#section-15.5.1",
  "title": "One or more validation errors occurred.",
  "status": 400,
  "detail": "See the 'errors' field for details.",
  "instance": "/api/products",
  "errors": { "name": ["name is required"], "price": ["price must be greater than 0"] },
  "correlationId": "3f0c..."
}
```

| Campo | O que é | De onde vem aqui | No .NET |
|---|---|---|---|
| `type` | URI que identifica o **tipo** do problema | `createResponseEntity`: o Spring deixa vazio, o que pela RFC equivale a `about:blank` | padrão do framework |
| `title` | resumo do tipo, igual em todas as ocorrências | a exceção; sem title, o nome do status | padrão do framework, ou o `switch` |
| `status` | repete o status HTTP | a exceção | idem |
| `detail` | explicação **desta** ocorrência | a exceção | idem |
| `instance` | onde aconteceu (caminho, sem query string) | `createResponseEntity` | `CustomizeProblemDetails` |
| `errors` | extensão: mensagens por campo | `ApiExceptionHandler`, à mão | `ValidationProblemDetails`, pronto |
| `sku` | extensão do 409 | `setProperty` na própria exceção | `Extensions`, no `switch` |
| `correlationId` | extensão: o mesmo valor do header `X-Correlation-Id` | `createResponseEntity` | `CustomizeProblemDetails` |

- **RFC 9457 ou 7807?** A 9457 (2023) substituiu a 7807 (2016). O formato é o mesmo; a nova esclarece pontos como a resposta com
  mais de um problema e cria um registro de tipos comuns. O media type continua `application/problem+json`.
- **Extensões ficam na raiz do JSON**, ao lado de `title` e `detail`, e não dentro de um objeto `extensions`.
- **`title` e `detail` podem ser traduzidos:** o Spring procura no `MessageSource` as chaves
  `problemDetail.title.<classe da exceção>` e `problemDetail.<classe da exceção>`. Não é usado aqui.
- **Diferença conhecida:** o .NET acrescenta um `traceId` (padrão dele); o Spring não tem esse campo.

---

## 7. Pegadinhas

1. **O 400 padrão do Spring não diz quais campos falharam.** Com o `ProblemDetail` ligado e nenhum override, a resposta é
   `"detail": "Invalid request content."` e mais nada. Os campos estão na exceção; publicá-los é com você. O teste
   [`SpringDefaultProblemDetailTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/web/SpringDefaultProblemDetailTest.java)
   mostra esse "antes".
2. **`@Digits` conta zeros à direita em `BigDecimal`.** O validador do Hibernate Validator só os remove dos outros tipos
   numéricos: `10.500` seria recusado por ter três casas. O `BigDecimalDigitsValidator` corrige, registrado por
   `META-INF/services`; o tipo mais específico vence, e o DTO continua com a anotação padrão.
3. **`@Validated` na classe do controller muda a exceção.** Desde o Spring 6.1, o MVC valida os parâmetros sozinho e lança
   `HandlerMethodValidationException` (400). Com `@Validated` na classe, quem valida é o proxy AOP, a exceção vira
   `ConstraintViolationException` e, sem um handler para ela, o resultado é **500**.
4. **Corpo e parâmetro lançam exceções diferentes.** `@Valid @RequestBody` dá `MethodArgumentNotValidException`; `@Min` no
   parâmetro dá `HandlerMethodValidationException`. Tratar só a primeira deixa o `limit=0` sem `errors`.
5. **`@Pattern` valida a string vazia** (só ignora `null`). Daí o `^$|` no começo de `^$|^[A-Z0-9-]{3,20}$`: `""` recebe só "sku is
   required", como no .NET. As âncoras são para o OpenAPI: o `@Pattern` já exige a string inteira, mas no documento a regex não é
   ancorada, e um `|[A-Z0-9-]{3,20}` casaria com qualquer texto.
6. **O `type` e o `instance` não vêm do Spring.** No Framework 7, o `type` nasce nulo e é omitido do JSON. E no 7.1 o `instance`
   deixou de ser preenchido com o caminho da requisição, como era até o 7.0. O `createResponseEntity` cuida dos dois.
7. **Conflito de definição de índice não é duplicidade.** Os erros 85 e 86 do Mongo viram `DataIntegrityViolationException`, a
   classe **mãe** da `DuplicateKeyException`. Capturar a mãe esconderia um erro de configuração.
8. **JSON "quase certo" passa pelo Jackson.** `"stock": 1.5` vira `1` e `"name": 123` vira `"123"`, porque a coerção entre tipos
   simples vem ligada. O `System.Text.Json` do .NET recusa os dois com `Invalid JSON`. O contrato da série não usa esses casos;
   quem quiser rigor desliga `accept-float-as-int` e a coerção de escalares (o tema foi o post #3).
9. **`limit=abc` não é erro de validação.** A conversão falha antes: 400 com `title: "Bad Request"` e
   `Failed to convert 'limit' with value: 'abc'`, sem `errors`. No .NET o erro de binding entra no `ModelState`, e o corpo é outro.
10. **Exceção de domínio com `ErrorResponseException` conhece HTTP.** É o preço do atalho. Se a regra do projeto for "domínio
    sem web", use uma exceção pura e um `@ExceptionHandler`, que é o caminho do .NET.

---

## 8. Lado a lado com o .NET

| Assunto | Spring (este repo) | .NET com DataAnnotations | .NET com FluentValidation |
|---|---|---|---|
| Ligar a validação do corpo | `@Valid` no parâmetro | `[ApiController]` na classe | `IValidator<T>` + filtro à mão |
| Obrigatório | `@NotBlank` / `@NotNull` | `[Required]` | `NotEmpty()` / `NotNull()` |
| Tamanho | `@Size(max = 100)` | `[MaxLength(100)]` | `MaximumLength(100)` |
| Formato | `@Pattern` | `[RegularExpression]` | `Matches(...)` |
| Maior que zero | `@DecimalMin(value = "0", inclusive = false)` | `[Range(..., MinimumIsExclusive = true)]` | `GreaterThan(0)` |
| Dígitos | `@Digits(integer = 6, fraction = 2)` | `[DecimalDigits(6, 2)]`, à mão | `PrecisionScale(8, 2, true)` |
| Faixa | `@Min(0)` + `@Max(100000)` | `[Range(0, 100000)]` | `InclusiveBetween(0, 100000)` |
| Onde ficam os erros | `BindingResult` / `FieldError` | `ModelState` / `ModelError` | `ValidationResult` / `ValidationFailure` |
| Corpo inválido | `MethodArgumentNotValidException` | `ModelStateInvalidFilter` + `InvalidModelStateResponseFactory` | a mesma fábrica, chamada pelo filtro |
| Parâmetro inválido | `HandlerMethodValidationException` | o mesmo `ModelState` | continua no `[Range]` |

| Assunto | Spring (este repo) | .NET |
|---|---|---|
| Tratamento central | `@RestControllerAdvice` + `@ExceptionHandler` | `IExceptionHandler` + `UseExceptionHandler` |
| Erros do framework em RFC 9457 | `ResponseEntityExceptionHandler` | `AddProblemDetails` + `UseStatusCodePages` + client error mapping |
| Exceção com o próprio erro | `ErrorResponseException` | à mão (o `StatusCodeSelector` escolhe só o status) |
| O objeto do erro | `ProblemDetail` | `ProblemDetails` / `ValidationProblemDetails` |
| Ligar | `spring.mvc.problemdetails.enabled` | `AddProblemDetails()` |
| Gancho comum a todo erro | `createResponseEntity` | `CustomizeProblemDetails` |
| Tradução das mensagens | `MessageSource`, `ValidationMessages.properties` | `IStringLocalizer`, `AddDataAnnotationsLocalization` (e o `LanguageManager` do FluentValidation) |
| Configuração validada no startup | `@ConfigurationProperties` + `@Validated` | `ValidateDataAnnotations().ValidateOnStart()` |
| Chave duplicada no Mongo | `DuplicateKeyException`, traduzida pelo Spring Data | `MongoWriteException` + `ServerErrorCategory.DuplicateKey` |
| Checagem da API key | `HandlerInterceptor` | authorization filter |
| Regras no OpenAPI | o springdoc lê o Bean Validation | o `Microsoft.AspNetCore.OpenApi` lê os DataAnnotations; o FluentValidation não chega lá sozinho |

---

## 9. Pronto x à mão

### O que o Spring tem pronto

- **Exceção que carrega o próprio ProblemDetail.** Esta classe é tudo o que o 409 precisa; não existe handler para ela:

  ```java
  public class DuplicateSkuException extends ErrorResponseException {
      public DuplicateSkuException(String sku) {
          super(HttpStatus.CONFLICT, problem(sku), null);   // status, title, detail e a extensão "sku"
      }
      // ...
  }
  ```

  O teste
  [`ErrorResponseExceptionsNeedNoHandlerTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/web/ErrorResponseExceptionsNeedNoHandlerTest.java)
  prova isso por reflexão. No .NET, é um `switch` por tipo de exceção no `GlobalExceptionHandler`: veja **"O que o .NET não tem
  pronto (e tudo bem)"** no [README do repo irmão](https://github.com/LeaoSomogyi/lkd-validacao-erros-6-net#readme).
- **`@Digits`:** o DataAnnotations não tem equivalente, e o repo irmão escreve o atributo inteiro. Aqui a anotação é pronta, e só o
  tratamento dos zeros à direita precisou de um validador próprio (pegadinha 2).
- **A tradução do erro do banco:** o Spring Data entrega `DuplicateKeyException`, a mesma para qualquer banco que ele suporta.

### O que o Spring não tem pronto (e tudo bem)

- **O `errors` por campo.** No ASP.NET Core, o `[ApiController]` já devolve `ValidationProblemDetails` com a lista. Aqui são dois
  overrides no `ApiExceptionHandler`, um para o corpo e um para os parâmetros, que percorrem os erros da exceção:

  ```java
  for (FieldError error : ex.getBindingResult().getFieldErrors()) {
      add(errors, error.getField(), error);
  }
  ```

  É código que se escreve uma vez por projeto. Em troca, o formato é seu, sem o padrão do framework no caminho.

---

## 10. E o FluentValidation do Java?

O equivalente programático existe e é mais antigo que o Bean Validation no Spring: a interface
`org.springframework.validation.Validator`, com `supports(Class<?>)` e `validate(Object, Errors)`, ligada ao controller por
`@InitBinder` e `binder.addValidators(...)`. As regras ficam em código, numa classe separada do DTO, e os erros caem no mesmo
`BindingResult` das anotações, então o `ApiExceptionHandler` deste repo não mudaria.

Ela ficou pouco usada depois que o Bean Validation virou o padrão. Regra entre campos ou condicional, que no .NET costuma levar
ao FluentValidation, em Java normalmente vira uma **constraint própria** na classe (anotação + `ConstraintValidator`). Há também
bibliotecas da comunidade com API fluente. Este repo só cita essas opções; a comparação entre anotações e regras em código, com os
dois motores rodando, está no [repo .NET](https://github.com/LeaoSomogyi/lkd-validacao-erros-6-net#readme).

---

## 11. Testes

```bash
mvn verify      # precisa do JDK 25
```

Sem JDK na máquina:

```bash
docker run --rm -v "$PWD":/app -w /app maven:3.9-eclipse-temurin-25 mvn -B verify
```

Nenhum teste precisa do Mongo: o repository é trocado por um fake em memória que respeita a regra do índice único.

| Teste | O que prova |
|---|---|
| [`ValidationApiTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/ValidationApiTest.java) | Os 6 casos de referência (os mesmos do repo .NET), a ordem do `errors` e o `limit`. |
| [`DomainErrorsApiTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/DomainErrorsApiTest.java) | 404 e 409 em GET, POST, PUT e DELETE; PUT que mantém o próprio SKU dá 200. |
| [`FrameworkErrorsApiTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/FrameworkErrorsApiTest.java) | 401 antes de 400, `Invalid JSON`, 415, 405 com `Allow`, 404 de rota, 500 sem vazar a mensagem. |
| [`ErrorResponseExceptionsNeedNoHandlerTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/web/ErrorResponseExceptionsNeedNoHandlerTest.java) | Não há handler escrito para 401, 404 e 409. |
| [`SpringDefaultProblemDetailTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/web/SpringDefaultProblemDetailTest.java) | Como seria o 400 sem o `ApiExceptionHandler`. |
| [`BigDecimalDigitsValidatorTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/validation/BigDecimalDigitsValidatorTest.java) | O validador do `@Digits` é achado sem Spring, pelo `META-INF/services`. |
| [`SkuIndexInitializerTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/config/SkuIndexInitializerTest.java) | Definição do índice e o classificador "é duplicidade?", com a tradução real do Spring Data. |
| [`AppPropertiesTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/config/AppPropertiesTest.java) | Chave ausente ou em branco: o app não sobe. |
| [`OpenApiTest`](src/test/java/br/com/leaosomogyi/lkd/validacaoerros/config/OpenApiTest.java) | `maxLength`, `pattern` e limites chegam ao schema; os erros estão documentados. |

O caminho real da duplicidade (Mongo → driver → Spring Data → 409) é coberto pelo smoke test, que o CI roda no Docker.

---

## 12. Performance (k6)

A pergunta deste post: **quanto custa errar?** O [`perf/load.js`](perf/load.js) (idêntico ao do repo .NET) roda 50 usuários por 30
segundos, e cada iteração faz cinco chamadas:

| Endpoint no resultado | O que mede |
|---|---|
| `get-ok` | GET de um produto que existe (200): a linha de base |
| `invalid` | POST com 4 campos inválidos: validação + montagem do `errors` |
| `not-found` | GET de um id inexistente: exceção de domínio até o tratamento central |
| `duplicate` | POST com SKU repetido: ida ao Mongo, índice e tradução da exceção |
| `malformed` | POST com JSON quebrado: erro do framework, antes do controller |

```bash
docker compose up --build -d --wait mongo app
docker compose --profile perf run --rm k6       # 1ª rodada: inclui o aquecimento da JVM
docker compose --profile perf run --rm k6       # 2ª rodada: JIT quente
```

Os 4xx são esperados e não contam como falha (`http.setResponseCallback`). O resumo vai para
`perf/results/summary-spring-boot-4-bean-validation.json`.

NÃO é benchmark definitivo de Java vs .NET. Rode na mesma máquina, um app por vez, com os mesmos limites (`cpus: "2"`,
`mem_limit: 1g`), e compare fria com fria e quente com quente.

**O container usa o G1 explicitamente** (`-XX:+UseG1GC` no [`Dockerfile`](Dockerfile)): com 2 CPUs e 1 GB, a JVM escolheria o
SerialGC sozinha. A medição que motivou a escolha está em
[`posts/04-mapeamento`](https://github.com/LeaoSomogyi/lkd-java-vs-net-posts/tree/main/posts/04-mapeamento). O app loga o heap
máximo e os coletores no startup, e o CI confere.

### Resultados

| Rodada | req/s | p95 `get-ok` | p95 `invalid` | p95 `not-found` | p95 `duplicate` | p95 `malformed` |
|---|---|---|---|---|---|---|
| Fria (mediana usada no artigo) | 4.235 | 78,2 ms | 72,5 ms | 78,9 ms | 77,3 ms | 71,9 ms |
| Quente | 21.127 | 3,5 ms | 2,1 ms | 3,5 ms | 2,9 ms | 2,2 ms |

Medianas das rodadas 2 a 5 (5 rodadas, `down -v` entre elas; a quente é a segunda carga no mesmo container), 21/12/2026, Apple M5, Docker 29.9.3, k6 v2.4.0, 2 CPUs e 1 GB por app, Java 25.0.5 (G1) e Spring Boot 4.2.1.

---

## 13. Estrutura de pastas

```text
lkd-validacao-erros-6-java/
├── pom.xml
├── src/main/java/br/com/leaosomogyi/lkd/validacaoerros/
│   ├── config/         # AppProperties, SkuIndexInitializer, MongoConfig, OpenApiConfig, WebConfig
│   ├── controller/     # ProductController, ValidationController, ErrorsController, HealthController
│   ├── domain/         # Product, ProductNotFoundException (404), DuplicateSkuException (409)
│   ├── dto/            # ProductRequest (as regras), ProductResponse, HealthResponse, ValidationEngineResponse
│   ├── repository/     # ProductRepository, MongoProductRepository (tradução da chave duplicada)
│   ├── service/        # ProductService, RuntimeSettingsLogger
│   ├── validation/     # BigDecimalDigitsValidator
│   └── web/            # ApiExceptionHandler, ApiKeyInterceptor, InvalidApiKeyException (401), CorrelationIdFilter
├── src/main/resources/
│   ├── application.yml
│   └── META-INF/services/jakarta.validation.ConstraintValidator
├── src/test/java/...
├── scripts/smoke.sh    # contrato HTTP (idêntico ao do repo .NET)
├── perf/
│   ├── load.js         # script k6 (idêntico ao do repo .NET)
│   └── results/
├── Dockerfile          # multi-stage, G1 fixo
├── docker-compose.yml  # mongo:8 + app (8081) + k6 (profile "perf")
└── .github/workflows/ci.yml   # mvn verify; smoke no Docker, G1 e índice conferidos
```

---

## 14. Licença

Distribuído sob a licença **MIT**. Veja [`LICENSE`](LICENSE).

Feito por **Leão Somogyi** ([@LeaoSomogyi](https://github.com/LeaoSomogyi)) como parte da série *ASP.NET Core vs Spring Boot*.
