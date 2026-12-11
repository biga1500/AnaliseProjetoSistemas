# Plataforma para o Programa Sistêmico Municipal de Preservação Ambiental

Projeto Integrador da disciplina de Análise e Projeto de Sistemas (UNISC) para Santa Cruz do Sul. A proposta conecta a compensação voluntária de emissões à destinação de recursos para projetos locais ou para o fundo ambiental, com prestação de contas à comunidade.

## Demonstração online

[Abrir a plataforma](https://plataforma-production-3326180f.up.railway.app).

O acesso às áreas restritas usa e-mail e senha. A conta autenticada define as permissões na API Spring Boot. Transparência e Educação Ambiental permanecem públicas. O cálculo, as cobranças simuladas, o histórico, os PDFs, os parâmetros, as destinações e os estornos usam o mesmo ambiente fictício por navegador, persistido em H2. A interface usa React 18, TypeScript e Vite.

| Perfil | E-mail de demonstração |
| --- | --- |
| Cidadão | `cidadao@ppa.test` |
| Empresa | `empresa@ppa.test` |
| Gestor | `gestor@ppa.test` |
| Engenharia | `engenharia@ppa.test` |
| Administrador | `admin@ppa.test` |

Senha pública das cinco contas de demonstração: `PpaDemo2026!`. Digite o e-mail e a senha na tela de login. Para trocar de perfil na apresentação, saia da conta e entre com outro e-mail no mesmo navegador. A sessão expira após 30 minutos de inatividade. As contas internas criadas pelo Administrador usam e-mail fictício em `@ppa.test` e senha própria, válida no mesmo ambiente de navegador.

Em **Usuários e perfis**, o Administrador pode editar nome, e-mail, perfil e senha de uma conta cadastrada, ou excluí-la após confirmar. As cinco contas fixas de demonstração e a conta em uso ficam protegidas.

Use somente dados fictícios. PIX e protocolo de anonimização são simulados. Cadastro público, recuperação de senha por e-mail, integração bancária, armazenamento operacional de PDFs e anonimização efetiva seguem no escopo proposto nas Partes 3 e 4.

### Rodar localmente

Com Java 21 e Maven 3.9, rode `mvn spring-boot:run` na raiz. Em outro terminal, rode `npm ci` e `npm run dev` em `web/`. Abra o endereço mostrado pelo Vite. Use `mvn test` e `npm run build` para verificar os dois projetos.

## Entregas

| Parte | Documento | Versão |
| --- | --- | --- |
| 1 | [Documento de Visão e Lista de Requisitos Priorizados](docs/parte-1-visao-e-requisitos.pdf) | 1.1 · 09/12/2026 |
| 2 | [Especificação de Requisitos: Histórias de Usuário e Casos de Uso](docs/parte-2-especificacao-de-requisitos.pdf) | 1.2 · 09/12/2026 |
| 3 | [Documento de Arquitetura e Diagramas UML](docs/parte-3-arquitetura-e-diagramas-uml.pdf) | 1.2 · 09/12/2026 |
| 4 | [Especificação Técnica, Interfaces e Plano de Testes](docs/parte-4-especificacao-tecnica-e-plano-de-testes.pdf) | 1.2 · 09/12/2026 |
| 5 | [Documentação completa, roteiro, login e gestão de usuários](docs/parte-5-documentacao-completa.pdf) | 1.2 · 11/12/2026 |

## Escopo do MVP

1. Cidadãos e empresas registram o consumo de combustível, consultam a estimativa de emissão e podem compensá-la voluntariamente via PIX. O histórico reúne comprovantes e permite emitir a declaração anual.
2. A Engenharia mantém os parâmetros de cálculo por combustível, com histórico e vigência. O Administrador cadastra usuários internos e controla os perfis de acesso.
3. O Gestor consulta o painel, mantém o cadastro básico e a aptidão de projetos e vincula o saldo confirmado a um projeto apto ou ao fundo. O estorno cria um novo lançamento rastreável.
4. A comunidade consulta dados agregados na área pública. Conteúdo educativo é opcional no MVP (RF12).

Visitas técnicas, laudos fotográficos, evolução física das áreas e gestão de contratos de Pagamento por Serviços Ambientais (PSA) ficam fora do escopo inicial.

## Diagramas

Os diagramas de arquitetura e o de classes têm fontes editáveis em PlantUML e versões em SVG e PNG. O [diagrama de casos de uso](diagramas/casos-de-uso.png) é a figura da Parte 2.

### Componentes

![Diagrama de componentes](diagramas/componentes.svg)

[Fonte PlantUML](diagramas/componentes.puml) · [PNG](diagramas/componentes.png)

### Implantação

![Diagrama de implantação](diagramas/implantacao.svg)

[Fonte PlantUML](diagramas/implantacao.puml) · [PNG](diagramas/implantacao.png)

### Pacotes

![Diagrama de pacotes](diagramas/pacotes.svg)

[Fonte PlantUML](diagramas/pacotes.puml) · [PNG](diagramas/pacotes.png)

### Classes do domínio

![Diagrama de classes do domínio](diagramas/classes.svg)

[Fonte PlantUML](diagramas/classes.puml) · [PNG](diagramas/classes.png)

## Decisões de arquitetura

- [ADR-001: Estilo arquitetural](docs/arquitetura/ADR-001-estilo-arquitetural.md) registra a escolha do monólito modular em quatro camadas.
- [ADR-002: Stack tecnológica](docs/arquitetura/ADR-002-stack-tecnologica.md) reúne a proposta de tecnologias para o MVP e as alternativas consideradas.

## Rastreabilidade

| Caso de uso | Requisitos funcionais | Módulo |
| --- | --- | --- |
| UC-01 · Calcular emissão de carbono | RF03, RF04 | Emissões e Parâmetros |
| UC-02 · Realizar compensação via PIX | RF05, RF06, RF07 | Compensação e Pagamentos |
| UC-03 · Cadastrar e autenticar usuário | RF01, RF02 | Identidade e Acesso |
| UC-04 · Gerenciar parâmetros de cálculo | RF04 | Emissões e Parâmetros |
| UC-05 · Consultar histórico e emitir declaração anual | RF07, RF10 | Documentos |
| UC-06 · Vincular recursos a projetos ou ao fundo | RF08 | Recursos e Projetos |
| UC-07 · Visualizar dashboard gerencial | RF02, RF09 | Indicadores e Transparência |
| UC-08 · Consultar transparência pública | RF11 | Indicadores e Transparência |
| UC-09 · Consultar conteúdos educativos | RF12 | Conteúdo Educativo |

As Partes 2 a 4 detalham 12 requisitos funcionais, 5 não funcionais, 14 histórias, 9 casos de uso e 36 testes planejados. Os testes de conteúdo educativo integram o aceite se o RF12 estiver na versão.

## Validações pendentes

O patrocinador precisa validar as regras do fundo e os critérios de aptidão dos projetos, o limiar mínimo de agregação pública, a política de retenção, o volume de referência para o ensaio de carga e a escolha do provedor PIX. O projeto automatiza verificações de cálculo, vencimento de cobrança e autenticação. A campanha completa da Parte 4 segue pendente.

## Editar e renderizar

Com o PlantUML instalado, execute `plantuml -charset UTF-8 -tsvg diagramas/*.puml` e depois repita com `-tpng` para atualizar os dois formatos. Os fontes usam o motor Smetana.
