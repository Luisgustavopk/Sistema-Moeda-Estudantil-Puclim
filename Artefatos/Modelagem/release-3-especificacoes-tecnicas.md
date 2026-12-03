# Especificações técnicas de benefícios e resgates (Release 3)

O Puclim já emite o cupom e envia os dados do resgate por e-mail. Neste documento, a emissão de um comprovante separado é a proposta complementar 2.4, com Factory Method. As classes GoF e as novas transições descritas a seguir também são propostas de implementação. Para a Release 3, o grupo escolheu Strategy (2.2), Decorator (2.5) e State (2.3). [Seleção da Release 3](release-3-lab05s01-selecao-gof.md)

## Emissão de cupons e comprovantes com Factory Method (2.4)

### Como o cupom é emitido hoje

1. `RedeemDialog` envia `POST /api/vantagens/{id}/resgates` com `Idempotency-Key`. O servidor identifica o aluno pela sessão. `FinancialController` passa o ID da vantagem e a chave a `FinancialService.redeem`. [Tela de resgate](../../frontend/src/features/vantagens/components/RedeemDialog.tsx) · [FinancialController](../../backend/src/main/java/br/pucminas/puclim/controller/FinancialController.java)
2. O serviço bloqueia as contas por ID e verifica se a chave já foi usada. Para emitir um novo cupom, bloqueia a vantagem e confere se ela está disponível. O `Coupon` nasce em `VALIDO`, com código único, titular, empresa, nomes, custo e data do resgate. O débito `RESGATE` vai para o extrato, e a `Operation` guarda o ID do cupom como resultado. [FinancialService](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java) · [Coupon](../../backend/src/main/java/br/pucminas/puclim/entity/Coupon.java) · [Restrições do banco](../../backend/src/main/resources/db/migration/V1__existing_schema.sql)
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

`PoliticaBeneficio` (`BenefitPolicy`) define `calculate(BenefitContext): BenefitResult`. As políticas cobrem custo fixo, desconto em moedas, desconto percentual monetário, brinde, faixas progressivas e mérito. `ConfiguracaoPolitica` guarda tipo, versão e parâmetros. `BenefitContext` reúne o custo-base e os dados da política e do aluno. `BenefitResult` informa a elegibilidade, o custo em moedas, o desconto monetário e as concessões.

A empresa escolhe a política no cadastro. `AdvantageService` valida e grava a configuração. Uma migration aditiva cria os campos da política e dos parâmetros, que aparecem nos DTOs da vantagem e nos tipos React. No resgate, depois de validar a sessão e resolver eventual replay, `FinancialService` chama `BenefitService`. O serviço escolhe a fórmula pelo tipo cadastrado e entrega o resultado à composição de adicionais. Para regras de mérito, consulta `GamificationRepository.totalEligibleReceived`, que soma créditos positivos de `RECEBIMENTO`, `MISSAO`, `BONUS`, `RECOMPENSA` e `PREMIO`. É o mesmo critério usado em `ProgressionService`. [Cadastro de vantagens](../../backend/src/main/java/br/pucminas/puclim/service/AdvantageService.java) · [Métrica de mérito](../../backend/src/main/java/br/pucminas/puclim/repository/GamificationRepository.java)

Com a fórmula em `BenefitPolicy`, o servidor pode calcular benefícios diferentes por vantagem. As vantagens existentes começam com a política de custo fixo. O catálogo mostra o custo-base como referência, e o serviço confere o valor no resgate. Moedas usam inteiros com limites verificados. O desconto monetário é decimal e tem campo próprio.

Para o aceite, uma vantagem de 100 moedas com desconto elegível de 20 deve gerar débito de 80 e manter o mérito acumulado. A API recusa o pedido se o aluno for inelegível ou o saldo ficar abaixo do custo efetivo. Editar a política afeta as próximas emissões. O replay recupera o valor gravado.

### 2.5 · Benefícios adicionais com Decorator

Cada adicional tem chave, tipo, posição e parâmetros em `ConfiguracaoAdicional`. `BeneficioBase` (`BaseBenefit`) implementa `ComponenteBeneficio` (`BenefitComponent`) e devolve o resultado que a política calculou. `DecoradorBeneficio` (`BenefitDecorator`) também implementa o contrato e envolve um componente interno. Seus subtipos acrescentam brinde, desconto em moedas ou uma promessa de cashback.

`AdvantageService` valida as configurações. Com o resultado da política em mãos, `BenefitService` chama `BenefitComposer`, que seleciona os adicionais elegíveis e os encadeia pela ordem do cadastro. Cada decorador chama `inner.evaluate()` antes de aplicar seu adicional. Se nenhum se aplicar, vale o benefício-base. O custo final em moedas deve ser positivo. Depois de validar os limites, `FinancialService` grava o resultado junto da emissão.

A composição permite combinar adicionais em uma vantagem e deixa a fórmula principal na estratégia. Na emissão, cada cashback é gravado por adicional como `PENDENTE`. Para pagar, o sistema exige uso confirmado e financiamento autorizado. Doação, cancelamento e expiração invalidam a promessa.

No aceite, compor dois adicionais elegíveis na ordem cadastrada e conferir o custo e as concessões gravadas. Ao remover o último adicional, as novas emissões devem voltar ao resultado-base. Conferir o cashback em `PENDENTE` na emissão e em `INVALIDADO` após doação, cancelamento ou expiração.

### 2.3 · Ciclo de vida dos resgates com State

`ContextoResgate` (`RedemptionContext`) envolve `Coupon`. O código guardado em `Coupon.status` indica qual implementação de `ComportamentoResgate` (`RedemptionState`) recebe o comando. O estado decide se pode atendê-lo e devolve ao contexto a transição permitida. Os serviços aplicam os efeitos na transação. No domínio, `EstadoResgate` reúne os códigos. O banco guarda o valor textual.

| Origem | Quando a ação é permitida | Destino e efeitos |
| --- | --- | --- |
| `SOLICITADO` | Aluno e empresa estão ativos, a vantagem está disponível, o aluno é elegível e tem saldo para o custo final. | `VALIDO`. Grava cupom, custo, concessões, débito e operação. Enfileira os e-mails. |
| `VALIDO` | A empresa titular, com conta ativa, confirma antes do vencimento. | `UTILIZADO`. Grava `usedAt` e `closedAt`. A confirmação permite analisar o pagamento do cashback. |
| `VALIDO` | O aluno titular, com conta ativa, doa a uma beneficiária ativa antes do vencimento. | `DOADO`. Grava `closedAt`, a doação única, o lançamento `DOACAO` de valor zero e as notificações. Invalida o cashback pendente. |
| `VALIDO` | O aluno titular, com conta ativa, cancela antes do vencimento. O cupom precisa ter sido emitido sob a regra da Release 3. | `CANCELADO`. Grava `closedAt` e invalida o cashback. Estorna `Coupon.cost` com um lançamento `ESTORNO_RESGATE`. |
| `VALIDO` | O job encontra um cupom com `expiresAt` definido e `now >= expiresAt`. | `EXPIRADO`. Grava `closedAt` e invalida o cashback. O débito e o saldo são preservados. |

`FinancialService` conduz emissão e confirmação. Na proposta, também cuida do cancelamento e da expiração. `CommunityService` conduz a doação. Para confirmar, doar, cancelar ou expirar, o serviço obtém o mesmo lock de escrita do cupom. Se a operação precisar bloquear contas, esses locks vêm primeiro e seguem a ordem dos IDs. Depois dos locks, o serviço lê o relógio e passa a ação ao contexto. `UTILIZADO`, `DOADO`, `CANCELADO` e `EXPIRADO` são estados terminais. [Uso do cupom](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java) · [Doação](../../backend/src/main/java/br/pucminas/puclim/service/CommunityService.java) · [Lock do cupom](../../backend/src/main/java/br/pucminas/puclim/repository/CouponRepository.java)

A conferência usa `GET /api/cupons/{code}`. A confirmação usa `POST /api/cupons/{code}/utilizar` e a doação usa `POST /api/gamificacao/cupons/{code}/doar`. A proposta acrescenta `POST /api/cupons/{code}/cancelar` e deixa a expiração a cargo de `GamificationJobs`. Os novos estados e prazos entram em `CouponResponse`, `HistoryService` e nos tipos React. Se o job atrasar, a consulta usa o prazo para informar o estado efetivo `EXPIRADO`.

Enquanto o serviço emite o cupom, `SOLICITADO` é um estado transitório. O prazo fica definido na emissão. Cupons legados em `VALIDO` com `expiresAt = null` ficam disponíveis para uso ou doação. Para os novos cupons, `REDEMPTIONS` conta somente os que chegam a `UTILIZADO` ou `DOADO`, uma vez por cupom. A confirmação proposta publica `AdvantageConfirmed` para recálculo, e a doação usa o evento existente `AdvantageDonated`. A contagem legada e as conquistas já concedidas são preservadas. O tipo de lançamento do estorno fica fora do mérito e do ranking. [Especificação do ciclo de vida](release-3-lab05s02-diagrama-de-classes-e-state.md#especificação-do-ciclo-de-vida-com-state)

No aceite, testar confirmação, doação, cancelamento e expiração concorrentes para o mesmo cupom. Conferir a rejeição de novas transições depois de um estado terminal. Repetir o cancelamento deve trazer o resultado registrado, com um único estorno. No instante de `expiresAt`, uso, doação e cancelamento já devem ser recusados, mesmo se a expiração ainda estiver pendente no job.

## Conferência dos diagramas

A leitura dos PDFs e do código encontrou os pontos abaixo. Os testes descritos nas seções anteriores são critérios de aceite para as propostas.

| Artefato | O que o desenho mostra e onde ajustar |
| --- | --- |
| [Diagrama de classes, páginas 3 a 6](diagrama_de_classe.pdf#page=3) | Cupom e doação correspondem a `Coupon` e `CouponDonation`. Os contratos de política, componente e comportamento correspondem a Strategy, Decorator e State. Emissores e documentos pertencem à proposta 2.4. Se ela for adotada, o diagrama deve mostrar a generalização dos emissores concretos para `DocumentIssuer` e a realização de `RedemptionDocument` pelos produtos. |
| [Sequência das US13, US16 e US19](D.Sequencia.pdf#page=4) | Na US13, o cadastro passa por `AdvantageController` e `AdvantageService`. Na US16, o aluno vem da sessão e a transação aparece no código como `LedgerEntry` e `Operation`. O passo `exibirCupomEComprovante()` deve distinguir a exibição do cupom, que já existe, da consulta proposta do comprovante. Na US19, separar a consulta do código da confirmação explícita em outra requisição. |
| [Diagrama de atividades](Diagrama%20de%20Atividades.pdf) | O desenho de Strategy confere saldo antes do cálculo final. Para autorizar o débito, a comparação deve usar o custo efetivo depois de Strategy e Decorator. O fluxo dos adicionais mostra a composição e o cashback pendente. O vencimento parte do job do servidor. As notificações e os eventos dependem dos efeitos da transição. |
| [Diagrama de estados do resgate](Estado/puclim_resgate_estado.pdf) | Os seis estados do resgate coincidem com `EstadoResgate`. A escolha da política acompanha a configuração e a ativação da vantagem. O número de adicionais determina se há componentes a encadear. [Estado da política](Estado/puclim_2_2_strategy.pdf) · [Estado dos adicionais](Estado/puclim_2_5_decorator.pdf) |
| [Componentes](diagrama_componetes.pdf) e [implantação](diagrama-de-implanta%C3%A7%C3%A3o.pdf) | Vantagens cuida do cadastro, Financeiro do débito, Cupons do uso e Conquistas do progresso. A implantação mostra a SPA, a API Spring Boot, a persistência e a Outbox no backend. Na proposta, os emissores rodam no mesmo processo Spring Boot e aproveitam a fila de envio. |
