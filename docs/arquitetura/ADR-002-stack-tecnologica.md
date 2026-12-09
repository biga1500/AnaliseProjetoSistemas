# ADR-002: Stack tecnológica

**Status:** proposta para o MVP.

**Referência:** [Parte 3, v1.1, seções 4 e 8](../parte-3-arquitetura-e-diagramas-uml.pdf#page=4).

| Área | Escolha e motivo | Alternativas consideradas |
| --- | --- | --- |
| Front-end | React 18, TypeScript e Vite. Uma SPA responsiva cobre as áreas do participante, da gestão e pública. | Angular, Vue, Thymeleaf |
| Back-end | Java 21 e Spring Boot 3. Dão suporte a transações, autorização por perfil e testes dos limites entre módulos. | Node.js/NestJS, .NET, Django |
| Banco de dados | PostgreSQL 16, JPA e Flyway. Permitem precisão decimal, restrições de integridade e migrações versionadas. | MySQL, SQL Server, MongoDB |
| Arquivos e documentos | MinIO com API S3 e bucket privado. OpenPDF gera comprovantes e declarações. | Arquivos em banco ou disco local, PDFBox, navegador headless |
| Segurança | Spring Security, BCrypt com custo de pelo menos 12 e JWT de curta duração em cookie HttpOnly. | Sessão no servidor, Keycloak |
| PIX | PSP com API Pix, OAuth2, mTLS e confirmação por webhook autenticado. Resilience4j trata o tempo-limite e as falhas do provedor. | Banco direto, QR Code estático |
| E-mail | SMTP sobre TLS via Spring Mail para links de definição e redefinição de senha. | API de e-mail transacional |
| Implantação | Docker Compose em VM Linux com Nginx e TLS. Backup criptografado de banco e arquivos em destino externo. | Kubernetes, PaaS |
| Qualidade | JUnit 5, Testcontainers, ArchUnit, GitHub Actions e k6. Cobrem regras, banco, dependências de código e a meta de desempenho da Parte 2. | Ferramentas de API e interface complementares estão no plano da Parte 4. |

A familiaridade da equipe com Java/Spring e React é uma premissa da escolha. Hospedagem, PSP, retenção de backups e o limiar mínimo de agregação dependem de validação antes da operação.
