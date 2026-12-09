# Especificações técnicas de benefícios e resgates (Release 3)

O Puclim já emite o cupom, envia os dados do resgate por e-mail e aplica as políticas de concessão com Strategy (2.2). O ciclo de vida do cupom usa State (2.3). A composição com Decorator (2.5) está detalhada como proposta. A emissão de um comprovante separado é a proposta complementar 2.4, com Factory Method. [Seleção da Release 3](release-3-lab05s01-selecao-gof.md)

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

Cada adicional (`AdditionalBenefitConfig`) contém `key`, `type`, `position` e parâmetros. A chave é única por vantagem, a posição é única e consecutiva a partir de zero, e a empresa pode cadastrar até 20 adicionais ou nenhum. Os tipos são `BRINDE` (`gift`), `DESCONTO_EXTRA` (`discountCoins`) e `CASHBACK` (`cashbackCoins`). Valores em Pucoins são inteiros positivos. `AdvantageService` valida os parâmetros e verifica a titularidade da empresa no servidor. A migration aditiva `V17` persiste a configuração; qualquer alteração na lista, inclusive apenas na ordem, incrementa `benefitVersion` e invalida a prévia anterior mesmo que o custo não mude.

`BaseBenefit` implementa `BenefitComponent` com o resultado de Strategy calculado uma única vez por avaliação. `BenefitDecorator` envolve outro componente. `GiftDecorator`, `ExtraDiscountDecorator` e `CashbackDecorator` chamam `inner.evaluate()` antes de acrescentar seu efeito e preservam as concessões anteriores. `BenefitComposer` encadeia os adicionais elegíveis por `position`. Descontos são subtraídos em sequência do custo retornado por Strategy; a validação da configuração garante custo final inteiro e positivo para qualquer resultado permitido pela política. Sem adicionais elegíveis, o resultado é o de Strategy.

Prévia e emissão usam `BenefitService.calculate`. O aluno confirma `version` e `cost`; alteração de parâmetros ou ordem exige nova confirmação mesmo se o preço permanecer igual. Na mesma transação do débito `RESGATE`, `FinancialService` salva no snapshot imutável do cupom o custo, a ordem, a chave, o tipo, os valores e as descrições concedidos. Histórico do aluno e conferência da empresa leem o snapshot do cupom, não a configuração atual da vantagem. Assim, edições futuras valem apenas para emissões novas, e o cancelamento estorna exatamente `Coupon.cost`. O replay idempotente retorna o cupom existente e não recria débitos ou promessas.

Cada adicional de cashback gera uma linha única por cupom e chave em `cashback_promises`, com valor, descrição e status inicial `PENDENTE`, na transação da emissão. A consulta do código ou QR é somente leitura. A confirmação de uso registra `confirmedAt` apenas depois que a empresa titular confirma a transição State; ela não paga o cashback. Doação, cancelamento e expiração marcam todas as promessas pendentes como `INVALIDADO`, dentro da transação da transição. O cancelamento continua estornando somente o custo debitado do resgate.

**Dependência de financiamento:** [`gamificacao-implementacao.md`](../gamificacao-implementacao.md) define fontes autorizadas para o Fundo e recompensas, mas não define uma fonte autorizada para cashback de vantagem. Portanto, não existe pagamento de cashback nesta implementação: mesmo após uso confirmado, a promessa permanece `PENDENTE`. Saldo disponível no Fundo, sozinho, não autoriza pagamento. Quando uma origem for aprovada pelo projeto, o pagamento deverá exigir essa autorização e uso confirmado, lançar crédito conciliado no extrato e impedir crédito duplicado por cupom e adicional. A tabela já garante a unicidade da promessa com `cashback_promises(coupon_id, additional_key)`; o fluxo futuro de pagamento ainda precisará aplicar idempotência a esse crédito.

Os testes de integração cobrem a composição de custo 100 − 20 − 10 = 70, a inversão da ordem, a preservação do primeiro snapshot, a remoção dos adicionais (custo 80), replay sem duplicidade, cashback pendente antes e depois do uso sem financiamento e invalidação nos três estados terminais aplicáveis. O teste de navegador exercita cadastro, reordenação por teclado, reabertura da vantagem e prévia. Banco dedicado é obrigatório para os testes de integração.

### 2.3 · Ciclo de vida dos resgates com State

`RedemptionContext` envolve o cupom e delega pelo código em `Coupon.status`. `RequestedState` aceita a emissão e `AwaitingUseState` aplica as regras de prazo, uso, doação e cancelamento. Os estados terminais compartilham o comportamento de rejeição. `RedemptionStatus` reúne os códigos gravados como texto no banco. [Implementação do contexto](../../backend/src/main/java/br/pucminas/puclim/redemption/RedemptionContext.java)

| Origem | Quando a ação é permitida | Destino e efeitos |
| --- | --- | --- |
| `SOLICITADO` | O aluno é elegível, tem saldo para o custo efetivo e a vantagem está disponível. | `VALIDO`. Grava o prazo, o benefício concedido, o cupom, o débito e a operação. Enfileira os e-mails. |
| `VALIDO` | A empresa titular confirma dentro do prazo. | `UTILIZADO`. Grava `usedAt` e `closedAt`. Nos novos cupons, publica `AdvantageConfirmed` para atualizar o progresso. |
| `VALIDO` | O aluno titular doa dentro do prazo a uma beneficiária ativa. | `DOADO`. Grava `closedAt`, a doação, o lançamento `DOACAO` de valor zero e as notificações. |
| `VALIDO` | O aluno titular cancela dentro do prazo um cupom emitido sob a nova regra. | `CANCELADO`. Grava `closedAt` e estorna `Coupon.cost` com um lançamento `ESTORNO_RESGATE` vinculado ao cupom. |
| `VALIDO` | O job encontra um cupom com `expiresAt` definido e `now >= expiresAt`. | `EXPIRADO`. Grava `closedAt` quando processa o vencimento. O débito é preservado. |

`FinancialService` conduz emissão, confirmação, cancelamento e expiração. `CommunityService` conduz a doação. As transições disputam o mesmo lock de escrita do cupom. Quando uma ação precisa bloquear contas, esses locks vêm primeiro e seguem a ordem dos IDs. O serviço lê o relógio depois dos locks. Repetir o cancelamento retorna o mesmo cupom e o mesmo `closedAt`, com um único estorno. [Serviço financeiro](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java) · [Doação](../../backend/src/main/java/br/pucminas/puclim/service/CommunityService.java)

A conferência usa `GET /api/cupons/{code}`. A confirmação usa `POST /api/cupons/{code}/utilizar`, a doação usa `POST /api/gamificacao/cupons/{code}/doar` e o cancelamento usa `POST /api/cupons/{code}/cancelar`. `GamificationJobs` busca até 100 códigos vencidos por execução e processa cada cupom em uma transação própria. A partir do instante do vencimento, conferência e histórico exibem `EXPIRADO` e o servidor recusa uso, doação e cancelamento, mesmo se o job ainda estiver pendente. Itens, filtros e totais do histórico usam o mesmo horário de referência.

`SOLICITADO` existe em memória durante a emissão. No cadastro, a empresa pode informar a validade em dias ou deixar o campo em branco. O contrato recebe `validitySeconds` inteiro entre 1 e 31.536.000. Omissão ou `null` em `POST`/`PUT` significa emissão sem vencimento. O serviço fixa `expiresAt` ao emitir o cupom. Alterações posteriores afetam as próximas emissões. O React mostra o prazo na prévia, no histórico do aluno e na conferência pela empresa.

A migration `V16` identifica emissões anteriores por `lifecycleManaged = false`, inclusive as que já guardavam `BenefitSnapshot` do Strategy. Cupons legados válidos seguem disponíveis para uso e doação, sem expiração automática. O cancelamento vale para as novas emissões. Para os novos cupons, `REDEMPTIONS` conta uma vez por cupom em `UTILIZADO` ou `DOADO`. O progresso legado e as conquistas já concedidas são preservados. O estorno aparece no extrato e fica fora do mérito e do ranking. [Migration V16](../../backend/src/main/resources/db/migration/V16__coupon_lifecycle.sql) · [Testes de integração](../../backend/src/test/java/br/pucminas/puclim/integration/RedemptionLifecycleIntegrationTest.java)

## Conferência dos diagramas

A leitura dos PDFs e do código encontrou os pontos abaixo. Os testes descritos nas seções anteriores são critérios de aceite para as propostas.

| Artefato | O que o desenho mostra e onde ajustar |
| --- | --- |
| [Diagrama de classes, páginas 3 a 6](diagrama_de_classe.pdf#page=3) | Cupom e doação correspondem a `Coupon` e `CouponDonation`. Os contratos de política, componente e comportamento correspondem a Strategy, Decorator e State. Emissores e documentos pertencem à proposta 2.4. Se ela for adotada, o diagrama deve mostrar a generalização dos emissores concretos para `DocumentIssuer` e a realização de `RedemptionDocument` pelos produtos. |
| [Sequência das US13, US16 e US19](D.Sequencia.pdf#page=4) | Na US13, o cadastro passa por `AdvantageController` e `AdvantageService`. Na US16, o aluno vem da sessão e a transação aparece no código como `LedgerEntry` e `Operation`. O passo `exibirCupomEComprovante()` deve distinguir a exibição do cupom, que já existe, da consulta proposta do comprovante. Na US19, separar a consulta do código da confirmação explícita em outra requisição. |
| [Diagrama de atividades](Diagrama%20de%20Atividades.pdf) | O desenho de Strategy confere saldo antes do cálculo final. Para autorizar o débito, a comparação deve usar o custo efetivo depois de Strategy e Decorator. O fluxo dos adicionais mostra a composição e o cashback pendente. O vencimento parte do job do servidor. As notificações e os eventos dependem dos efeitos da transição. |
| [Diagrama de estados do resgate](Estado/puclim_resgate_estado.pdf) | Os seis estados do resgate coincidem com `EstadoResgate`. A escolha da política acompanha a configuração e a ativação da vantagem. O número de adicionais determina se há componentes a encadear. [Estado da política](Estado/puclim_2_2_strategy.pdf) · [Estado dos adicionais](Estado/puclim_2_5_decorator.pdf) |
| [Componentes](diagrama_componetes.pdf) e [implantação](diagrama-de-implanta%C3%A7%C3%A3o.pdf) | Vantagens cuida do cadastro, Financeiro do débito, Cupons do uso e Conquistas do progresso. A implantação mostra a SPA, a API Spring Boot, a persistência e a Outbox no backend. Na proposta, os emissores rodam no mesmo processo Spring Boot e aproveitam a fila de envio. |
