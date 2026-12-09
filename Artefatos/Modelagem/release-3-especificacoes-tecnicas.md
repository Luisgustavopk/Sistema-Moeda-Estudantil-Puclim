# Especificações técnicas de benefícios e resgates (Release 3)

O Puclim emite cupons e envia os dados do resgate por e-mail. Strategy (2.2) calcula o benefício principal, Decorator (2.5) acrescenta os adicionais da vantagem e State (2.3) controla o ciclo de vida do cupom. A emissão de um comprovante separado é a proposta complementar 2.4, com Factory Method. [Seleção da Release 3](release-3-lab05s01-selecao-gof.md)

## Emissão de cupons e comprovantes com Factory Method (2.4)

### Como o cupom é emitido hoje

1. `RedeemDialog` consulta a prévia e envia `POST /api/vantagens/{id}/resgates` com `Idempotency-Key`, a versão da política exibida e o custo efetivo. O servidor identifica o aluno pela sessão. `FinancialController` encaminha o pedido a `FinancialService.redeem`. [Tela de resgate](../../frontend/src/features/vantagens/components/RedeemDialog.tsx) · [FinancialController](../../backend/src/main/java/br/pucminas/puclim/controller/FinancialController.java)
2. O serviço bloqueia as contas por ID e verifica se a chave já foi usada. Para emitir um cupom, bloqueia a vantagem, verifica a disponibilidade, recalcula o benefício e confere o saldo. O `Coupon` nasce em `VALIDO`, com código único, titular, empresa, custo efetivo, condições concedidas e data. O débito `RESGATE` vai para o extrato, e a `Operation` guarda o ID do cupom como resultado. [FinancialService](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java) · [Coupon](../../backend/src/main/java/br/pucminas/puclim/entity/Coupon.java)
3. O serviço enfileira na Outbox os e-mails do aluno e da empresa e publica `AdvantageRedeemed` na mesma transação. A API responde com `CouponResponse`. Os e-mails são enviados em texto depois do commit. [OutboxService](../../backend/src/main/java/br/pucminas/puclim/service/OutboxService.java) · [CouponResponse](../../backend/src/main/java/br/pucminas/puclim/dto/response/CouponResponse.java)
4. A tela de sucesso mostra o código e dá acesso a **Meus cupons**. O cartão pode exibir o QR se o cupom estiver válido. [CouponCard](../../frontend/src/features/cupons/components/CouponCard.tsx)

### Classes da proposta

| Classe | Responsabilidade |
| --- | --- |
| `Coupon` | É o registro do resgate. Guarda o ID, o código, a titularidade, a data, o valor debitado e o estado. As condições da emissão ficam no registro do benefício concedido. |
| `DocumentContext` | Reúne os dados de um resgate cujo acesso já foi autorizado. Leva ID, código, nomes, custo efetivo e data. Prazo e condições concedidas entram quando estiverem disponíveis. |
| `RedemptionDocument` | É o contrato comum dos documentos. Expõe o tipo, a referência ao resgate e os dados da emissão. |
| `CouponDocument` | É o documento que o aluno apresenta à empresa, com código, vantagem e as condições de uso disponíveis. |
| `RedemptionReceipt` | Registra a emissão e o débito original. Traz ID do resgate, vantagem, empresa, data e custo. O estado atual acompanha a resposta da consulta. O código de uso e o QR ficam na apresentação do cupom. |
| `DocumentIssuer` | Define `issue(DocumentContext): RedemptionDocument`. Valida os dados comuns e chama `createDocument(DocumentContext): RedemptionDocument`, método protegido e abstrato. |
| `CouponDocumentIssuer` e `ReceiptDocumentIssuer` | Estendem `DocumentIssuer` e sobrescrevem `createDocument`. O primeiro cria `CouponDocument`, e o segundo cria `RedemptionReceipt`. |

### Do controller até a criação do documento

O `FinancialController` segue com a rota de resgate e a resposta `CouponResponse`. Cabe a `FinancialService` aplicar os controles da operação, usar o resultado de Strategy e Decorator e consultar o contexto State sobre a emissão. Se o estado permitir a operação, o serviço prepara os dados e chama o emissor do cupom pelo contrato `DocumentIssuer`.

A criação do documento fica no Model. `DocumentIssuer.issue` chama `createDocument`, que cada subclasse sobrescreve para instanciar seu produto. O serviço autoriza o acesso e coordena a transação. O controller trata o pedido e a resposta HTTP. [Gamma, Helm, Johnson e Vlissides, *Design Patterns*, p. 107–109](https://www.pearson.de/media/muster/ext/9780321700742.pdf#page=4)

O serviço usa o documento para montar o `EmailContent` textual e passá-lo a `OutboxService.enqueue`. Cupom, débito, operação, concessões, notificações na fila e eventos obrigatórios fazem parte da mesma transação. Se o processamento falhar nessa etapa, a emissão sofre rollback. A entrega SMTP ocorre após o commit.

Para consultar o comprovante, a rota proposta é `GET /api/cupons/{code}/comprovante`. O serviço valida a sessão e a titularidade do aluno, carrega o `Coupon` pelo `CouponRepository` e entrega os dados históricos ao emissor de comprovante. A consulta é somente leitura. A API devolve um DTO em JSON, que o React exibe.

Cupom e comprovante usam a mesma referência de resgate. Repetir a emissão com a mesma chave e a mesma entrada (replay) recupera o cupom registrado, com o estado atual. O comprovante continua disponível após uso, doação, cancelamento ou expiração. Se a vantagem mudar, vale o custo gravado no resgate. Em `CANCELADO`, o comprovante exibe o débito original, junto do estado atual. Para cupons legados, usa os nomes, a data e o custo registrados. Os detalhes de benefício e prazo são opcionais.

### O que conferir na implementação

- Emitir o cupom e abrir o comprovante como aluno titular. Depois de editar a vantagem, conferir os dados históricos.
- Repetir o pedido com a mesma chave e confirmar que houve um único débito e um único cupom. Usar a mesma chave com outra vantagem deve retornar `409`.
- Conferir a consulta em transação somente leitura. Antes de retornar os dados, o servidor verifica a titularidade. Um aluno sem vínculo com o cupom recebe `403`.
- Simular falha ao criar o documento e verificar o rollback. Se a falha for no SMTP após o commit, verificar a pendência de envio na Outbox.
- Consultar por código ou QR e usar a rota de confirmação. O QR carrega o identificador do cupom. Só a empresa titular pode confirmar o uso. [Contrato de QR e uso](../../docs/password-recovery-and-coupon-qr.md#apresentar-e-conferir-cupons)

## Funcionalidades selecionadas para a Release 3

### 2.2 · Políticas de concessão com Strategy

`BenefitPolicy` define `normalize`, que valida os parâmetros diante do custo-base, e `calculate`, que recebe um `BenefitContext` com a configuração e o mérito do aluno. Cada implementação devolve um `Adjustment`. `BenefitService` seleciona a política pelo tipo e monta o resultado com a elegibilidade e os dados da concessão. Para as duas políticas de mérito, o serviço usa `GamificationRepository.totalEligibleReceived`. A consulta soma créditos positivos de `RECEBIMENTO`, `MISSAO`, `BONUS`, `RECOMPENSA` e `PREMIO`, como no cálculo de nível. [BenefitPolicy](../../backend/src/main/java/br/pucminas/puclim/benefit/BenefitPolicy.java) · [BenefitService](../../backend/src/main/java/br/pucminas/puclim/benefit/BenefitService.java) · [Métrica de mérito](../../backend/src/main/java/br/pucminas/puclim/repository/GamificationRepository.java)

A empresa titular escolhe o tipo ao cadastrar ou editar a vantagem. `AdvantageService` valida e grava `benefitPolicy`. Em uma criação sem esse campo, aplica `CUSTO_FIXO`. Na edição, omitir o campo preserva a política atual e revalida os parâmetros contra o custo informado. A versão sobe quando o custo-base ou a política muda. [Cadastro de vantagens](../../backend/src/main/java/br/pucminas/puclim/service/AdvantageService.java)

| Tipo em `benefitPolicy.type` | Parâmetros | Regra |
| --- | --- | --- |
| `CUSTO_FIXO` | Nenhum | Debita o custo-base. |
| `DESCONTO_MOEDAS` | `discountCoins` | Subtrai o desconto do custo-base. |
| `DESCONTO_PERCENTUAL` | `percentage`, `referencePrice` | Calcula o desconto em reais sobre o preço de referência e arredonda para centavos com `HALF_UP`. Debita o custo-base em Pucoins. |
| `BRINDE` | `gift` | Registra o brinde concedido e debita o custo-base. |
| `PROGRESSIVA` | `tiers`, com `minimumMerit` e `discountCoins` por faixa | Aplica a maior faixa atingida. Mérito mínimo e desconto sobem a cada faixa. Abaixo da primeira faixa, vale o custo-base. |
| `MERITO` | `minimumMerit`, `discountCoins` | Exige o mérito mínimo e aplica o desconto em Pucoins. |

Os descontos em Pucoins devem ser inteiros, positivos e inferiores ao custo-base. Dessa forma o resgate sempre gera um débito. O catálogo indica quando exibe um custo-base que pode cair. Ao abrir a vantagem, `GET /api/vantagens/{id}/resgates/previa` retorna `balance`, `eligible` e `benefit` para o aluno autenticado, com `Cache-Control: no-store`. Na confirmação, o React envia `quote` com `version` e `cost`, além da chave de idempotência no cabeçalho. O POST continua aceitando pedidos sem `quote` e calcula o preço no servidor.

O serviço checa a elegibilidade, a cotação e o saldo depois de obter os locks. Se a versão ou o custo da prévia divergir, devolve `409` e o React atualiza a prévia para nova confirmação. Editar a validade também muda a versão. Após o débito, repetir a chave para a mesma vantagem recupera o cupom gravado. O resgate de 100 Pucoins com desconto de 20 debita 80 e preserva o mérito acumulado. O snapshot `benefit` registra a versão, o custo-base, o custo efetivo e os detalhes concedidos. Ele acompanha a emissão, o histórico do aluno e a conferência pela empresa. A migration `V15` é aditiva. Vantagens anteriores usam custo fixo e cupons anteriores continuam com o custo registrado na emissão. [Migration V15](../../backend/src/main/resources/db/migration/V15__advantage_benefit_policies.sql) · [Testes de integração](../../backend/src/test/java/br/pucminas/puclim/integration/BenefitPolicyIntegrationTest.java)

### 2.5 · Benefícios adicionais com Decorator

Cada adicional (`AdditionalBenefitConfig`) contém `key`, `type`, `position` e parâmetros. A chave é única por vantagem e diferencia maiúsculas de minúsculas. A posição é única e consecutiva a partir de zero. A empresa pode cadastrar até 20 adicionais. Os tipos são `BRINDE` (`gift`), `DESCONTO_EXTRA` (`discountCoins`) e `CASHBACK` (`cashbackCoins`). Valores em Pucoins são inteiros positivos. `AdvantageService` valida os parâmetros e verifica a titularidade da empresa no servidor. Qualquer alteração na lista, inclusive apenas na ordem, incrementa `benefitVersion` e invalida a prévia anterior mesmo que o custo permaneça igual.

A migration `V17` introduziu o armazenamento dos adicionais e das promessas de cashback. A `V18` amplia as colunas da configuração e do snapshot do cupom para `TEXT` e aplica à chave de cashback a mesma comparação que a API usa. No catálogo, vantagens com desconto extra exibem o rótulo **custo-base**. A prévia mostra quanto o aluno vai pagar.

Ao editar uma vantagem, omitir `additionalBenefits` ou enviar `null` preserva a lista e revalida os descontos com o custo e a política informados. Para remover todos os adicionais, envie `[]`. Se uma configuração antiga reduzir o custo a zero ou menos, o servidor retorna `409` na prévia e no resgate até que a empresa corrija a vantagem.

`BaseBenefit` implementa `BenefitComponent` com o resultado de Strategy calculado uma única vez por avaliação. `BenefitDecorator` envolve outro componente. `GiftDecorator`, `ExtraDiscountDecorator` e `CashbackDecorator` chamam `inner.evaluate()` antes de acrescentar seu efeito e preservam as concessões anteriores. `BenefitComposer` encadeia os adicionais elegíveis por `position`. Descontos são subtraídos em sequência do custo retornado por Strategy; a validação da configuração garante custo final inteiro e positivo para qualquer resultado permitido pela política. Sem adicionais elegíveis, o resultado é o de Strategy.

Prévia e emissão usam `BenefitService.calculate`. O aluno confirma `version` e `cost`; alteração de parâmetros ou ordem exige nova confirmação mesmo se o preço permanecer igual. Na mesma transação do débito `RESGATE`, `FinancialService` salva no snapshot imutável do cupom o custo, a ordem, a chave, o tipo, os valores e as descrições concedidos. Histórico do aluno e conferência da empresa leem o snapshot do cupom, não a configuração atual da vantagem. Assim, edições futuras valem apenas para emissões novas, e o cancelamento estorna exatamente `Coupon.cost`. O replay idempotente retorna o cupom existente e não recria débitos ou promessas.

Cada adicional de cashback gera uma linha única por cupom e chave em `cashback_promises`, com valor, descrição e status inicial `PENDENTE`, na transação da emissão. A consulta do código ou QR é somente leitura. A confirmação de uso registra `confirmedAt` apenas depois que a empresa titular confirma a transição State; ela não paga o cashback. Doação, cancelamento e expiração marcam todas as promessas pendentes como `INVALIDADO`, dentro da transação da transição. O cancelamento continua estornando somente o custo debitado do resgate.

**Dependência de financiamento:** [`gamificacao-implementacao.md`](../gamificacao-implementacao.md) define fontes autorizadas para o Fundo e recompensas, mas não define uma fonte autorizada para cashback de vantagem. Portanto, não existe pagamento de cashback nesta implementação: mesmo após uso confirmado, a promessa permanece `PENDENTE`. Saldo disponível no Fundo, sozinho, não autoriza pagamento. Quando uma origem for aprovada pelo projeto, o pagamento deverá exigir essa autorização e uso confirmado, lançar crédito conciliado no extrato e impedir crédito duplicado por cupom e adicional. A tabela já garante a unicidade da promessa com `cashback_promises(coupon_id, additional_key)`; o fluxo futuro de pagamento ainda precisará aplicar idempotência a esse crédito.

Os testes de integração cobrem a composição de custo 100 − 20 − 10 = 70, a inversão da ordem, a preservação do primeiro snapshot, a remoção dos adicionais (custo 80), a revalidação ao editar a vantagem, o replay sem duplicidade e a invalidação do cashback por doação, cancelamento e expiração. Também verificam que a promessa fica pendente após o uso sem financiamento autorizado. O teste no navegador com API e banco dedicados cadastra uma vantagem, reabre o formulário, reordena os adicionais pelo teclado, confere o cupom de 70 Pucoins e verifica o estorno de 70 no extrato após o cancelamento.

### 2.3 · Ciclo de vida dos resgates com State

`RedemptionContext` envolve o cupom e delega pelo código em `Coupon.status`. `RequestedState` aceita a emissão e `AwaitingUseState` aplica as regras de prazo, uso, doação e cancelamento. Os estados terminais compartilham o comportamento de rejeição. `RedemptionStatus` reúne os códigos gravados como texto no banco. [Implementação do contexto](../../backend/src/main/java/br/pucminas/puclim/redemption/RedemptionContext.java)

| Origem | Quando a ação é permitida | Destino e efeitos |
| --- | --- | --- |
| `SOLICITADO` | O aluno é elegível, tem saldo para o custo efetivo e a vantagem está disponível. | `VALIDO`. Grava o prazo, o benefício concedido, o cupom, o débito e a operação. Enfileira os e-mails. |
| `VALIDO` | A empresa titular ativa confirma dentro do prazo. | `UTILIZADO`. Grava `usedAt` e `closedAt` e registra a confirmação nas promessas de cashback pendentes. Nos novos cupons, publica `AdvantageConfirmed` para atualizar o progresso. |
| `VALIDO` | O aluno titular doa dentro do prazo a uma beneficiária ativa. | `DOADO`. Grava `closedAt`, a doação, o lançamento `DOACAO` de valor zero e as notificações. Invalida o cashback pendente. |
| `VALIDO` | O aluno titular cancela dentro do prazo um cupom emitido sob a nova regra. | `CANCELADO`. Grava `closedAt`, estorna `Coupon.cost` em um lançamento `ESTORNO_RESGATE` vinculado ao cupom e invalida o cashback pendente. |
| `VALIDO` | O job encontra um cupom com `expiresAt` definido e `now >= expiresAt`. | `EXPIRADO`. Grava `closedAt`, invalida o cashback pendente e preserva o débito original. |

`FinancialService` conduz emissão, confirmação, cancelamento e expiração. `CommunityService` conduz a doação. As transições disputam o mesmo lock de escrita do cupom. Quando uma ação precisa bloquear contas, esses locks vêm primeiro e seguem a ordem dos IDs. O serviço lê o relógio depois dos locks. Repetir o cancelamento retorna o mesmo cupom e o mesmo `closedAt`, com um único estorno. [Serviço financeiro](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java) · [Doação](../../backend/src/main/java/br/pucminas/puclim/service/CommunityService.java)

A conferência usa `GET /api/cupons/{code}`. A confirmação usa `POST /api/cupons/{code}/utilizar`, a doação usa `POST /api/gamificacao/cupons/{code}/doar` e o cancelamento usa `POST /api/cupons/{code}/cancelar`. `GamificationJobs` busca até 100 códigos vencidos por execução e processa cada cupom em uma transação própria. A partir do instante do vencimento, conferência e histórico exibem `EXPIRADO` e o servidor recusa uso, doação e cancelamento, mesmo se o job ainda estiver pendente. Itens, filtros e totais do histórico usam o mesmo horário de referência.

`SOLICITADO` existe em memória durante a emissão. No cadastro, a empresa pode informar a validade em dias ou deixar o campo em branco. O contrato recebe `validitySeconds` inteiro entre 1 e 31.536.000. Omissão ou `null` em `POST`/`PUT` significa emissão sem vencimento. O serviço fixa `expiresAt` ao emitir o cupom. Alterações posteriores afetam as próximas emissões. O React mostra o prazo na prévia, no histórico do aluno e na conferência pela empresa.

A migration `V16` identifica emissões anteriores por `lifecycleManaged = false`, inclusive as que já guardavam `BenefitSnapshot` do Strategy. Cupons legados válidos seguem disponíveis para uso e doação, sem expiração automática. O cancelamento vale para as novas emissões. Para os novos cupons, `REDEMPTIONS` conta uma vez por cupom em `UTILIZADO` ou `DOADO`. O progresso legado e as conquistas já concedidas são preservados. O estorno aparece no extrato e fica fora do mérito e do ranking. [Migration V16](../../backend/src/main/resources/db/migration/V16__coupon_lifecycle.sql) · [Testes de integração](../../backend/src/test/java/br/pucminas/puclim/integration/RedemptionLifecycleIntegrationTest.java)

## Conferência dos diagramas

Os diagramas de classes, sequência, atividades e estados foram conferidos com a implementação de Strategy, Decorator e State. A emissão de um comprovante separado continua como proposta da funcionalidade 2.4.

| Artefato | O que o diagrama representa |
| --- | --- |
| [Diagrama de classes, páginas 3 a 6](diagrama_de_classe.pdf#page=3) | As pranchas usam os nomes da implementação. `BenefitPolicy.calculate` devolve `Adjustment`, `BenefitService` monta `BenefitResult` e `BenefitComposer` encadeia os adicionais. `Coupon` guarda `BenefitSnapshot` e pode ter promessas de cashback. `RedemptionContext` usa `RedemptionStatus` para resolver um `RedemptionState`, com `TerminalState` compartilhado pelos quatro estados terminais. |
| [Sequência das US13, US16 e US19](D.Sequencia.pdf#page=4) | A US13 mostra o cadastro da política, dos adicionais e da validade. A US16 usa a chave de idempotência e a cotação, confere o saldo pelo custo final e exibe o cupom. No código, o débito fica em `LedgerEntry` e o resultado idempotente em `Operation`. A US19 tem um quadro para consulta por `GET` e outro para confirmação explícita de uso por `POST`. |
| [Diagrama de atividades](Diagrama%20de%20Atividades.pdf) | O saldo é conferido após o cálculo com Strategy e Decorator. O fluxo de composição mostra o benefício gravado no cupom e a promessa de cashback pendente. O fluxo do ciclo de vida delega a decisão ao State e representa o estorno no cancelamento e os efeitos executados conforme a transição. |
| [Diagrama de estados do resgate](Estado/puclim_resgate_estado.pdf) | Os seis estados correspondem a `RedemptionStatus`. As transições mostram o débito na emissão, as condições de uso e doação, o estorno no cancelamento e a expiração automática. Doação, cancelamento e expiração invalidam o cashback pendente. [Estado da política](Estado/puclim_2_2_strategy.pdf) · [Estado dos adicionais](Estado/puclim_2_5_decorator.pdf) |
| [Componentes](diagrama_componetes.pdf) e [implantação](diagrama-de-implanta%C3%A7%C3%A3o.pdf) | Vantagens cuida do cadastro, Financeiro do débito, Cupons do uso e Conquistas do progresso. A implantação mostra a SPA, a API Spring Boot, o banco de dados e o envio de e-mails via Outbox. |
