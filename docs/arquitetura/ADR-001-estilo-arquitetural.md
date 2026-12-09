# ADR-001: Estilo arquitetural

**Status:** proposto para o MVP.

**Referência:** [Parte 3, v1.1, seção 5](../parte-3-arquitetura-e-diagramas-uml.pdf#page=5).

## Contexto

O MVP integra identidade, cálculo de emissões, compensação via PIX e destinação de recursos. Pagamentos, saldo e registros de auditoria precisam manter consistência, com proteção de dados pessoais (RNF01, RNF02) e capacidade de crescimento gradual (RNF04).

## Decisão

Adotar um monólito modular com quatro camadas: apresentação, aplicação, domínio e infraestrutura. A apresentação chama os casos de uso, a aplicação controla autorização e transações, o domínio concentra as regras e define as portas, e a infraestrutura implementa os adaptadores. A composição conecta as camadas no início da aplicação.

| Alternativa | Avaliação |
| --- | --- |
| Monólito em camadas sem módulos | Implantação simples, com maior acoplamento entre PIX, auditoria e consultas públicas. |
| Monólito modular em camadas | Escolhido. Permite uma única implantação, escopo transacional local e módulos com responsabilidades separadas. |
| Microsserviços | Aumentam o custo de operação e exigem mecanismos de consistência distribuída para pagamento e saldo. |
| Serverless | Acrescenta dependência do provedor e dificulta testar webhooks e transações no contexto do MVP. |
| Eventos e CQRS completo | Acrescentam consistência eventual e complexidade. A leitura agregada é atendida por views. |

## Consequências

Os módulos compartilham implantação e banco de dados. Os limites de dependência serão verificados por ArchUnit no CI. A decisão deve ser revista se a carga superar a capacidade da implantação mesmo após escalar a API, ou se houver necessidade de implantação independente de módulos.
