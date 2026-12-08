# Seleção de funcionalidades e padrões GoF (Release 3, Lab05S01)

No Puclim, o aluno troca por vantagens as moedas que recebe por reconhecimento acadêmico e pela participação em atividades. Os níveis e as conquistas registram seu progresso, e a doação de cupons entra na parte de solidariedade. O grupo escolheu três funcionalidades para trabalhar nesse fluxo.

| Funcionalidade | Padrão GoF | Por que usar no Puclim |
| --- | --- | --- |
| 2.2 · Diferentes políticas de concessão de benefícios | Strategy (comportamental) | Cada vantagem pode ter uma regra de cálculo e elegibilidade. Uma oferta por mérito pode aproveitar o total que já conta para a progressão do aluno. |
| 2.5 · Composição de vantagens e benefícios adicionais | Decorator (estrutural) | A empresa pode combinar brinde, desconto extra e outros adicionais em uma ordem definida. Uma promessa de cashback fica condicionada ao uso do cupom e a financiamento autorizado. |
| 2.3 · Controle do ciclo de vida dos resgates | State (comportamental) | A situação do cupom define se ele pode ser usado, doado ou cancelado. A expiração encerra sua validade, e as transições determinam quando o resgate conta para as conquistas. |

## Onde os padrões entram

O React é a View e consome a API REST do monólito Spring Boot. No servidor, o fluxo é `Controller → Service → Repository/Entity → MySQL`. Os controllers do Spring MVC recebem as requisições e trabalham com DTOs. Os serviços cuidam da autorização, das regras e das transações. Os repositórios persistem as entidades. Os três padrões entram no domínio e nos serviços.

- A empresa autenticada cadastra e atualiza suas vantagens. [`AdvantageService.save`](../../backend/src/main/java/br/pucminas/puclim/service/AdvantageService.java)
- No resgate, o serviço autoriza o aluno e obtém os locks. Depois de verificar a chave de idempotência, registra o débito, o cupom e a operação, enfileira os e-mails e publica o evento de gamificação. [`FinancialService.redeem`](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java)
- A empresa titular consulta o código e confirma o uso em requisições separadas. O aluno titular pode doar um cupom válido. A doação tem histórico e evento próprios. [`FinancialService.checkCoupon` e `useCoupon`](../../backend/src/main/java/br/pucminas/puclim/service/FinancialService.java) · [`CommunityService.donate`](../../backend/src/main/java/br/pucminas/puclim/service/CommunityService.java)
- A Outbox grava as mensagens e tenta entregá-las depois. Se o envio falhar, a mensagem fica disponível para uma nova tentativa. [`OutboxService`](../../backend/src/main/java/br/pucminas/puclim/service/OutboxService.java)
- O recálculo de níveis e conquistas é síncrono. Acontece nas transações que publicam os eventos de recebimento, resgate e doação. [`GamificationListener`](../../backend/src/main/java/br/pucminas/puclim/service/GamificationListener.java) · [`ProgressionService`](../../backend/src/main/java/br/pucminas/puclim/service/ProgressionService.java)
- O pagamento de bônus e recompensas usa recursos do Fundo institucional. O cálculo do desconto de uma vantagem tem regras próprias. [`RewardService`](../../backend/src/main/java/br/pucminas/puclim/service/RewardService.java)

## 1. Políticas de concessão com Strategy

Hoje, `FinancialService.redeem` copia para o cupom o custo fixo de `Advantage` e depois debita o aluno. Se as fórmulas ficassem nesse método, ele também passaria a calcular benefícios e consultar mérito. Com Strategy, cada fórmula implementa o mesmo contrato. `BenefitService` escolhe a política cadastrada e passa o resultado ao fluxo financeiro. Cada fórmula pode ser testada à parte e novas políticas usam o fluxo existente de autorização, débito e emissão. [Entidade `Advantage`](../../backend/src/main/java/br/pucminas/puclim/entity/Advantage.java)

| Participante | O que fará |
| --- | --- |
| `BenefitPolicy` | Define `calculate(BenefitContext)`, que retorna um `BenefitResult`. |
| `FixedCostPolicy` | Usa o custo cadastrado e funciona como padrão para as vantagens existentes. |
| `GiftPolicy` | Concede um brinde como benefício principal e registra a condição da concessão. |
| `PercentageDiscountPolicy` | Aplica um percentual sobre o preço monetário de referência informado pela empresa. |
| `FixedCoinDiscountPolicy` | Subtrai um valor fixo em moedas dentro dos limites definidos. |
| `ProgressiveBenefitPolicy` | Aplica faixas de benefício conforme o total de moedas elegíveis do aluno. |
| `MeritBenefitPolicy` | Confere o requisito de mérito e calcula o benefício correspondente. |
| `BenefitContext` | Reúne o custo-base, o preço de referência quando houver, os parâmetros e as métricas do aluno calculadas no servidor. |
| `BenefitResult` | Informa a elegibilidade, o custo em moedas e as condições do desconto, com as respectivas unidades. |
| `BenefitService` | É o contexto do Strategy. Reúne os dados, encontra a política pelo tipo e delega o cálculo. |
| `AdvantageService` | Valida e grava o tipo e os parâmetros definidos pela empresa titular. |
| `FinancialService` | Usa o resultado validado na transação do resgate, com os controles de saldo, extrato e idempotência. |

A empresa escolhe a política ao cadastrar a vantagem. Uma migration aditiva grava o tipo, os parâmetros e a versão. `AdvantageRequest`, `AdvantageResponse`, a entidade e os contratos React recebem os campos da configuração. O Spring injeta as implementações de `BenefitPolicy` em um registro por tipo, que rejeita tipos desconhecidos e registros duplicados.

Depois da autorização, dos locks e da verificação de uma eventual repetição, `FinancialService.redeem` chama `BenefitService`. O servidor consulta as métricas de elegibilidade e calcula o custo. O cupom guarda o custo efetivo e as condições da emissão. Uma edição posterior da vantagem vale para cupons futuros. Repetir a mesma operação recupera o resultado gravado.

Um desconto fixo de 20 moedas reduz uma vantagem de 100 para 80 moedas. Já 10% sobre um preço de R$ 50,00 dá R$ 5,00 de desconto monetário. São campos com unidades próprias. O custo em moedas usa inteiros, com proteção contra overflow, e continua positivo após os descontos. Os valores monetários usam representação decimal e arredondamento explícito.

### Mérito acumulado e saldo

O resgate diminui o saldo disponível. Para calcular o mérito, `ProgressionService` usa `totalEligibleReceived`, que soma créditos positivos de `RECEBIMENTO`, `MISSAO`, `BONUS`, `RECOMPENSA` e `PREMIO`. As transferências entre alunos ficam fora dessa soma. `BenefitService` consulta o mesmo repositório para usar a mesma medida de mérito e evitar uma dependência circular entre serviços. [`GamificationRepository.totalEligibleReceived`](../../backend/src/main/java/br/pucminas/puclim/repository/GamificationRepository.java)

Na demonstração proposta, a empresa oferece 20 moedas de desconto em uma vantagem de 100 para quem acumulou pelo menos 700 moedas elegíveis. Para um aluno com mérito de 750 e saldo de 100, `MeritBenefitPolicy` calcula um custo de 80. Sobram 20 moedas no saldo e o mérito permanece em 750. O requisito e o desconto ficam na política da vantagem. As faixas de nível fazem parte da configuração de gamificação.

Bônus por quiz, doação e constância seguem as regras de recebimento e financiamento pelo Fundo. As personalizações de perfil têm função visual. A autorização de benefícios financeiros cabe às regras do resgate.

## 2. Benefícios adicionais com Decorator

Uma vantagem pode ter zero ou mais adicionais. `BaseBenefit` implementa `BenefitComponent` e devolve o resultado que a política já calculou. `BenefitDecorator` implementa o mesmo contrato e guarda um componente interno. Assim, um decorador pode envolver o benefício-base ou outro decorador. Em cada etapa, `inner.evaluate()` devolve o resultado ao qual o decorador acrescenta sua concessão.

| Participante | O que fará |
| --- | --- |
| `AdditionalBenefitConfig` | Guarda chave, tipo, posição e parâmetros do adicional. |
| `BenefitComposer` | Seleciona os adicionais elegíveis e os encadeia na ordem cadastrada. Se nenhum se aplicar, devolve o componente base. |
| `ExtraGiftDecorator` | Acrescenta um brinde. |
| `ExtraDiscountDecorator` | Aplica o desconto em moedas dentro dos limites da vantagem. |
| `CashbackDecorator` | Registra uma promessa de devolução em moedas, sujeita à confirmação do uso e a financiamento autorizado. |

`AdvantageService` valida a configuração. No resgate, `BenefitService` calcula a política principal uma vez, compõe os adicionais de uma oferta elegível e valida o resultado. O custo final é inteiro, positivo e sujeito aos limites financeiros do sistema. `FinancialService` debita esse custo e grava as concessões e o cashback pendente na própria transação de emissão. Os diagramas mostram a composição na ordem cadastrada e o retorno ao benefício-base quando o último adicional é removido. [Estados dos adicionais](Estado/puclim_2_5_decorator.pdf) · [Diagrama de atividades](Diagrama%20de%20Atividades.pdf)

## 3. Ciclo de vida dos resgates com State

O cupom nasce em `VALIDO`. Hoje, `FinancialService.useCoupon` grava `UTILIZADO` em `Coupon.status`, e `CommunityService.donate` grava `DOADO`. A modelagem acrescenta solicitação, cancelamento e expiração. [Diagrama de estados do resgate](Estado/puclim_resgate_estado.pdf)

Na proposta, `RedemptionContext` envolve o cupom e, a partir do código gravado, encontra a implementação de `RedemptionState` que recebe o comando. É o estado atual que decide se a transição pode ocorrer. O serviço autoriza o responsável e registra os efeitos no histórico e nas finanças. [Diagrama de classes e especificação de State](release-3-lab05s02-diagrama-de-classes-e-state.md)

## Resgate com os três padrões

O aluno solicita o resgate na View React, e `FinancialController` encaminha o pedido. Depois de autorizar a operação, `FinancialService` pede o cálculo a `BenefitService`. A política (Strategy) avalia a elegibilidade e calcula o benefício principal. Os decoradores acrescentam as concessões elegíveis.

Com o valor final, `RedemptionContext` pede ao estado solicitado a decisão sobre a emissão. Na mesma transação, o serviço grava cupom, débito, operação, condições concedidas e mensagens da Outbox. Depois da emissão, a empresa pode consultar e confirmar o uso. O aluno titular pode doar ou cancelar conforme as condições do cupom. O servidor processa os vencimentos. O estado que recebe cada comando determina a transição que vai para o histórico e para o cálculo da gamificação.
