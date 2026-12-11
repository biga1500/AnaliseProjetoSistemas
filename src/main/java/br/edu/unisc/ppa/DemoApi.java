package br.edu.unisc.ppa;

import static br.edu.unisc.ppa.Workspace.Role.*;
import static br.edu.unisc.ppa.Workspace.Status.*;
import static org.springframework.http.HttpStatus.*;

import br.edu.unisc.ppa.Workspace.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class DemoApi {
    private static final String SESSION = "ppa_demo";
    private static final String IDENTITY = "ppa.identity";
    private static final BigDecimal MAX_VOLUME = new BigDecimal("100000");
    private static final BigDecimal MAX_PRICE = new BigDecimal("1000");
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final ZoneId LOCAL_ZONE = ZoneId.of("America/Sao_Paulo");
    private final WorkspaceStore store;
    private final Clock clock;
    private final DemoCredentials credentials;
    private final LoginAttempts attempts;
    private final HttpServletRequest request;

    DemoApi(WorkspaceStore store, Clock clock, DemoCredentials credentials, LoginAttempts attempts,
            HttpServletRequest request) {
        this.store = store;
        this.clock = clock;
        this.credentials = credentials;
        this.attempts = attempts;
        this.request = request;
    }

    record Consumption(String fuel, BigDecimal liters) {}
    record FactorInput(String fuel, BigDecimal factor, BigDecimal price, LocalDate from, boolean active) {}
    record NewProject(String name) {}
    record ProjectUpdate(boolean active) {}
    record AllocationInput(Long projectId, BigDecimal amount) {}
    record Reversal(String reason) {}
    record Login(String email, String password) {}
    record Identity(String workspace, long account) {}
    record PersonInput(String name, Role role, String email, String password) {}
    record AccountView(long id, String name, Role role, String email) {}
    record HistoryRow(Estimate estimate, Payment payment) {}
    record DemoSession(Person person, List<Person> profiles, List<Factor> fuels) {}
    record ProjectTotal(String project, BigDecimal amount) {}
    record Totals(BigDecimal collected, BigDecimal allocated, BigDecimal available, long payments, BigDecimal emissions) {}
    record ManagerData(Totals totals, List<Project> projects, List<Allocation> allocations, List<Audit> audit) {}
    record PublicData(BigDecimal collected, BigDecimal applied, BigDecimal fund, List<ProjectTotal> projects, boolean generalOnly) {}

    @GetMapping("/health")
    Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/session")
    ResponseEntity<DemoSession> session(@CookieValue(name = SESSION, required = false) String token) {
        if (identity(token) == null || !store.exists(token)) return ResponseEntity.noContent().build();
        return ResponseEntity.ok(action(token, false, this::sessionInfo));
    }

    @PostMapping("/session/login")
    DemoSession login(@CookieValue(name = SESSION, required = false) String token,
                      @RequestBody Login input, HttpServletResponse response) {
        String email = DemoCredentials.normalize(input.email());
        if (email.isEmpty() || email.length() > 100 || !DemoCredentials.validPassword(input.password()))
            throw failure(UNAUTHORIZED, "E-mail ou senha incorretos.");

        boolean hasWorkspace = store.exists(token);
        Long account = attempts.attempt(request.getRemoteAddr(), email, () -> hasWorkspace
            ? store.use(token, false, w -> credentials.authenticate(w, email, input.password()))
            : credentials.authenticate(null, email, input.password()));
        if (account == null) throw failure(UNAUTHORIZED, "E-mail ou senha incorretos.");

        String id = token;
        if (!hasWorkspace) {
            id = store.create();
            response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(SESSION, id)
                .httpOnly(true).secure(request.isSecure()).sameSite("Lax").path("/").maxAge(7 * 24 * 3600).build().toString());
        }
        DemoSession result = store.use(id, false, w -> {
            setActor(w, account);
            return sessionInfo(w);
        });
        invalidateLogin();
        request.getSession(true).setAttribute(IDENTITY, new Identity(id, account));
        return result;
    }

    @PostMapping("/session/logout")
    ResponseEntity<Void> logout() {
        invalidateLogin();
        return ResponseEntity.noContent().build();
    }

    private void invalidateLogin() {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    private Identity identity(String token) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(IDENTITY) instanceof Identity signedIn
                && signedIn.workspace().equals(token)) return signedIn;
        return null;
    }

    @PostMapping("/estimates")
    Estimate estimate(@CookieValue(name = SESSION, required = false) String token, @RequestBody Consumption input) {
        return action(token, true, w -> {
            require(w, CIDADAO, EMPRESA);
            BigDecimal liters = number(input.liters(), MAX_VOLUME, 3, "Informe um volume entre 0,001 e 100.000 litros.");
            Factor parameter = currentFactors(w).stream().filter(f -> f.fuel().equals(input.fuel()))
                .findFirst().orElseThrow(() -> failure(BAD_REQUEST, "Selecione um combustível ativo e vigente."));
            Estimate estimate = new Estimate(w.id(), w.personId, parameter.fuel(), liters,
                Compensation.emissions(liters, parameter.factor()),
                Compensation.suggestedValue(liters, parameter.factor(), parameter.price()), clock.instant());
            w.estimates.add(estimate);
            return estimate;
        });
    }

    @PostMapping("/estimates/{id}/payment")
    Payment charge(@CookieValue(name = SESSION, required = false) String token, @PathVariable long id) {
        return action(token, true, w -> {
            Estimate estimate = own(w, id);
            if (estimate.value().signum() == 0) throw failure(BAD_REQUEST, "A estimativa ficou abaixo do valor mínimo de R$ 0,01.");
            Payment current = lastPayment(w, id);
            if (current != null && current.status() != EXPIRADA) return current;
            long paymentId = w.id();
            Payment payment = new Payment(paymentId, id, "DEMOSTRACAO-PPA-" + paymentId,
                clock.instant().plusSeconds(900), PENDENTE, null);
            w.payments.add(payment);
            audit(w, "Cobrança simulada emitida", "Referência #" + paymentId);
            return payment;
        });
    }

    @GetMapping(value = "/payments/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    byte[] qr(@CookieValue(name = SESSION, required = false) String token, @PathVariable long id) {
        return action(token, false, w -> {
            Payment payment = payment(w, id);
            own(w, payment.estimateId());
            if (payment.status() != PENDENTE) throw failure(CONFLICT, "Cobrança indisponível.");
            return DemoDocuments.qr(payment.code());
        });
    }

    @PostMapping("/payments/{id}/{operation:confirm|cancel}")
    Payment changePayment(@CookieValue(name = SESSION, required = false) String token, @PathVariable long id, @PathVariable String operation) {
        return action(token, true, w -> {
            Payment payment = payment(w, id);
            own(w, payment.estimateId());
            Status desired = operation.equals("confirm") ? PAGA : CANCELADA;
            if (payment.status() == desired) return payment;
            if (payment.status() != PENDENTE) throw failure(CONFLICT, "A cobrança já foi encerrada.");
            Instant now = clock.instant();
            if (!Compensation.inTime(now, payment.expires())) throw failure(CONFLICT, "O código expirou. Gere outra cobrança.");
            Payment updated = new Payment(id, payment.estimateId(), payment.code(), payment.expires(),
                desired, desired == PAGA ? now : null);
            w.payments.set(w.payments.indexOf(payment), updated);
            audit(w, desired == PAGA ? "Pagamento simulado confirmado" : "Cobrança cancelada", "Referência #" + id);
            return updated;
        });
    }

    @GetMapping("/history")
    List<HistoryRow> history(@CookieValue(name = SESSION, required = false) String token) {
        return action(token, false, w -> {
            require(w, CIDADAO, EMPRESA);
            return w.estimates.reversed().stream().filter(e -> e.owner() == w.personId)
                .map(e -> new HistoryRow(e, lastPayment(w, e.id()))).toList();
        });
    }

    @PostMapping("/privacy")
    Map<String, Long> privacy(@CookieValue(name = SESSION, required = false) String token) {
        return action(token, true, w -> {
            require(w, CIDADAO, EMPRESA);
            long id = w.id();
            audit(w, "Solicitação de anonimização", "Protocolo #" + id + " (simulação)");
            return Map.of("protocol", id);
        });
    }

    @GetMapping("/payments/{id}/receipt")
    ResponseEntity<byte[]> receipt(@CookieValue(name = SESSION, required = false) String token, @PathVariable long id) {
        return action(token, false, w -> {
            Payment payment = payment(w, id);
            Estimate estimate = own(w, payment.estimateId());
            if (payment.status() != PAGA) throw failure(CONFLICT, "Comprovante disponível após a confirmação.");
            return download("comprovante-" + id, "Comprovante de compensação", List.of(
                "Referência: #" + id, "Conta fictícia: " + w.current().name(), "Combustível: " + estimate.fuel(),
                "Emissões estimadas: " + estimate.co2() + " kg CO2e", "Valor simulado: " + money(estimate.value()),
                "Confirmação: " + payment.paidAt().atZone(LOCAL_ZONE).toLocalDate()));
        });
    }

    @GetMapping("/declarations/{year}")
    ResponseEntity<byte[]> declaration(@CookieValue(name = SESSION, required = false) String token, @PathVariable int year) {
        return action(token, false, w -> {
            require(w, CIDADAO, EMPRESA);
            var paid = paidEstimates(w, w.personId, null, null).stream()
                .filter(row -> row.payment().paidAt().atZone(LOCAL_ZONE).getYear() == year).toList();
            if (paid.isEmpty()) throw failure(NOT_FOUND, "Não há compensações pagas no ano selecionado para emissão da declaração.");
            boolean partial = year == today().getYear();
            return download("declaracao-" + year, "Declaração " + (partial ? "parcial" : "anual") + " • " + year, List.of(
                "Conta fictícia: " + w.current().name(),
                "Data de corte: " + (partial ? today() : LocalDate.of(year, 12, 31)),
                "Compensações confirmadas: " + paid.size(),
                "Emissões estimadas: " + sum(paid, Estimate::co2) + " kg CO2e",
                "Valor total simulado: " + money(sum(paid, Estimate::value))));
        });
    }

    @GetMapping("/factors")
    List<Factor> factors(@CookieValue(name = SESSION, required = false) String token) {
        return action(token, false, w -> { require(w, ENGENHARIA); return w.factors.reversed(); });
    }

    @PostMapping("/factors")
    Factor newFactor(@CookieValue(name = SESSION, required = false) String token, @RequestBody FactorInput input) {
        return action(token, true, w -> {
            require(w, ENGENHARIA);
            String fuel = clean(input.fuel(), 45, "Informe o combustível.");
            BigDecimal factor = number(input.factor(), MAX_PRICE, 6, "O fator deve ser positivo e ter até 6 casas decimais.");
            BigDecimal price = number(input.price(), MAX_PRICE, 6, "O valor de referência deve ser positivo.");
            if (input.from() == null || input.from().isBefore(today())) throw failure(BAD_REQUEST, "Informe uma vigência a partir de hoje.");
            if (w.factors.stream().anyMatch(f -> f.fuel().equalsIgnoreCase(fuel) && f.from().equals(input.from()))) {
                throw failure(CONFLICT, "Já existe parâmetro para este combustível nessa data. Informe outra data.");
            }
            String canonical = w.factors.stream().filter(f -> f.fuel().equalsIgnoreCase(fuel))
                .map(Factor::fuel).findFirst().orElse(fuel);
            Factor saved = new Factor(w.id(), canonical, factor, price, input.from(), input.active());
            w.factors.add(saved);
            audit(w, "Nova versão de parâmetro", canonical + " • " + input.from());
            return saved;
        });
    }

    @GetMapping("/manager")
    ManagerData manager(@CookieValue(name = SESSION, required = false) String token, @RequestParam(required = false) String fuel,
                        @RequestParam(required = false) Integer year, @RequestParam(required = false) Long payer,
                        @RequestParam(required = false) Long projectId) {
        return action(token, false, w -> {
            require(w, GESTOR);
            var paid = paidEstimates(w, payer, fuel, year);
            var allocations = w.allocations.stream()
                .filter(a -> projectId == null || Objects.equals(a.projectId(), projectId))
                .filter(a -> year == null || a.at().atZone(LOCAL_ZONE).getYear() == year).toList();
            return new ManagerData(new Totals(sum(paid, Estimate::value), allocated(allocations), available(w),
                paid.size(), sum(paid, Estimate::co2)), w.projects, allocations.reversed(), w.audit.reversed());
        });
    }

    @PostMapping("/projects")
    Project addProject(@CookieValue(name = SESSION, required = false) String token, @RequestBody NewProject input) {
        return action(token, true, w -> {
            require(w, GESTOR);
            String name = clean(input.name(), 70, "Informe o nome do projeto.");
            if (w.projects.stream().anyMatch(p -> p.name().equalsIgnoreCase(name))) throw failure(CONFLICT, "Já existe um projeto com esse nome.");
            Project project = new Project(w.id(), name, true);
            w.projects.add(project);
            audit(w, "Projeto cadastrado", name);
            return project;
        });
    }

    @PatchMapping("/projects/{id}")
    Project updateProject(@CookieValue(name = SESSION, required = false) String token, @PathVariable long id, @RequestBody ProjectUpdate input) {
        return action(token, true, w -> {
            require(w, GESTOR);
            Project project = project(w, id);
            Project updated = new Project(id, project.name(), input.active());
            w.projects.set(w.projects.indexOf(project), updated);
            audit(w, "Aptidão alterada", project.name() + " • " + (input.active() ? "Apto" : "Inapto"));
            return updated;
        });
    }

    @PostMapping("/allocations")
    Allocation allocate(@CookieValue(name = SESSION, required = false) String token, @RequestBody AllocationInput input) {
        return action(token, true, w -> {
            require(w, GESTOR);
            BigDecimal value = number(input.amount(), new BigDecimal("1000000000"), 2, "Informe um valor positivo com até duas casas decimais.");
            if (value.compareTo(available(w)) > 0) throw failure(CONFLICT, "O valor informado excede o saldo disponível para destinação.");
            if (input.projectId() != null && !project(w, input.projectId()).active())
                throw failure(CONFLICT, "O projeto não está disponível para receber recursos.");
            Allocation allocation = new Allocation(w.id(), input.projectId(), value, null, "", clock.instant());
            w.allocations.add(allocation);
            audit(w, "Destinação registrada", "Lançamento #" + allocation.id());
            return allocation;
        });
    }

    @PostMapping("/allocations/{id}/reverse")
    Allocation reverse(@CookieValue(name = SESSION, required = false) String token, @PathVariable long id, @RequestBody Reversal input) {
        return action(token, true, w -> {
            require(w, GESTOR);
            String reason = clean(input.reason(), 160, "Informe o motivo do estorno.");
            Allocation original = w.allocations.stream().filter(a -> a.id() == id && a.reversalOf() == null)
                .findFirst().orElseThrow(() -> failure(NOT_FOUND, "Destinação original não encontrada."));
            if (w.allocations.stream().anyMatch(a -> Objects.equals(a.reversalOf(), id))) throw failure(CONFLICT, "Essa destinação já foi estornada.");
            Allocation reversal = new Allocation(w.id(), original.projectId(), original.amount().negate(), id, reason, clock.instant());
            w.allocations.add(reversal);
            audit(w, "Estorno registrado", "Lançamento #" + id + " • " + reason);
            return reversal;
        });
    }

    @GetMapping("/public")
    PublicData transparency(@CookieValue(name = SESSION, required = false) String token,
                            @RequestParam(required = false) Integer year) {
        if (!store.exists(token)) return publicData(Workspace.sample(), year);
        return store.use(token, false, w -> publicData(w, year));
    }

    private PublicData publicData(Workspace w, Integer year) {
            var paid = paidEstimates(w, null, null, year);
            boolean restricted = year != null && paid.stream().map(r -> r.estimate().owner()).distinct().count() < 3;
            if (restricted) {
                return new PublicData(sum(paidEstimates(w, null, null, null), Estimate::value),
                    allocated(w.allocations), allocated(w.allocations.stream().filter(a -> a.projectId() == null).toList()),
                    List.of(), true);
            }
            var allocations = w.allocations.stream().filter(a -> year == null || a.at().atZone(LOCAL_ZONE).getYear() == year).toList();
            var projects = w.projects.stream().map(p -> new ProjectTotal(p.name(),
                allocated(allocations.stream().filter(a -> Objects.equals(a.projectId(), p.id())).toList()))).toList();
            return new PublicData(sum(paid, Estimate::value), allocated(allocations),
                allocated(allocations.stream().filter(a -> a.projectId() == null).toList()), projects, false);
    }

    @GetMapping("/people")
    List<AccountView> people(@CookieValue(name = SESSION, required = false) String token) {
        return action(token, false, w -> {
            require(w, ADMINISTRADOR);
            return w.people.stream().map(p -> accountView(w, p)).toList();
        });
    }

    @PostMapping("/people")
    AccountView addPerson(@CookieValue(name = SESSION, required = false) String token, @RequestBody PersonInput input) {
        return action(token, true, w -> {
            require(w, ADMINISTRADOR);
            if (input.role() != GESTOR && input.role() != ENGENHARIA && input.role() != ADMINISTRADOR)
                throw failure(BAD_REQUEST, "Escolha um perfil interno.");
            String name = clean(input.name(), 55, "Informe um apelido fictício.");
            Person person = new Person(w.id(), name, input.role());
            credentials.register(w, person.id(), input.email(), input.password());
            w.people.add(person);
            audit(w, "Perfil de demonstração cadastrado", "#" + person.id());
            return accountView(w, person);
        });
    }

    @PatchMapping("/people/{id}")
    AccountView updatePerson(@CookieValue(name = SESSION, required = false) String token,
                             @PathVariable long id, @RequestBody PersonInput input) {
        return action(token, true, w -> {
            Person old = manageablePerson(w, id);
            String name = input.name() == null ? old.name() : clean(input.name(), 55, "Informe um apelido fictício.");
            Role role = input.role() == null ? old.role() : input.role();
            credentials.update(w, id, input.email(), input.password());
            Person updated = new Person(id, name, role);
            w.people.set(w.people.indexOf(old), updated);
            if (role != old.role()) audit(w, "Perfil alterado", "#" + id + " • " + old.role() + " → " + role);
            else audit(w, "Conta atualizada", "#" + id);
            return accountView(w, updated);
        });
    }

    @DeleteMapping("/people/{id}")
    ResponseEntity<Void> deletePerson(@CookieValue(name = SESSION, required = false) String token,
                                      @PathVariable long id) {
        return action(token, true, w -> {
            w.people.remove(manageablePerson(w, id));
            w.credentials.remove(id);
            audit(w, "Conta excluída", "#" + id);
            return ResponseEntity.noContent().build();
        });
    }

    private <T> T action(String token, boolean write, Function<Workspace, T> action) {
        Identity signedIn = identity(token);
        if (signedIn == null) throw failure(UNAUTHORIZED, "Entre com seu e-mail e senha.");
        return store.use(token, write, w -> {
            setActor(w, signedIn.account());
            if (write && w.nextId >= 1200) throw failure(CONFLICT, "Esta demonstração atingiu o limite de registros.");
            expire(w);
            return action.apply(w);
        });
    }

    private static void setActor(Workspace w, long account) {
        if (w.people.stream().noneMatch(person -> person.id() == account))
            throw failure(UNAUTHORIZED, "Conta excluída. Entre com outra conta.");
        w.personId = account;
    }

    private DemoSession sessionInfo(Workspace w) {
        Person actor = w.current();
        List<Person> pagadores = actor.role() == GESTOR
            ? w.people.stream().filter(p -> p.role() == CIDADAO || p.role() == EMPRESA)
                .map(p -> new Person(p.id(), "Conta #" + p.id(), p.role())).toList()
            : List.of();
        return new DemoSession(actor, pagadores, currentFactors(w));
    }

    private AccountView accountView(Workspace w, Person person) {
        return new AccountView(person.id(), person.name(), person.role(), credentials.emailFor(w, person.id()));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(LOCAL_ZONE));
    }

    private List<Factor> currentFactors(Workspace w) {
        return w.factors.stream().filter(f -> !f.from().isAfter(today()))
            .sorted(Comparator.comparing(Factor::from).reversed())
            .filter(f -> w.factors.stream().noneMatch(other -> other.fuel().equals(f.fuel())
                && other.from().isAfter(f.from()) && !other.from().isAfter(today())))
            .filter(Factor::active).toList();
    }

    private static void require(Workspace w, Role... roles) {
        for (Role role : roles) if (w.current().role() == role) return;
        throw failure(FORBIDDEN, "Acesso não autorizado para este perfil.");
    }

    private static Person manageablePerson(Workspace w, long id) {
        require(w, ADMINISTRADOR);
        if (DemoCredentials.ACCOUNTS.containsValue(id) || id == w.personId)
            throw failure(BAD_REQUEST, "Selecione outra conta criada na demonstração.");
        return w.people.stream().filter(p -> p.id() == id).findFirst()
            .orElseThrow(() -> failure(NOT_FOUND, "Conta não encontrada."));
    }

    private static Project project(Workspace w, long id) {
        return w.projects.stream().filter(p -> p.id() == id).findFirst()
            .orElseThrow(() -> failure(NOT_FOUND, "Projeto não encontrado."));
    }

    private static Estimate own(Workspace w, long id) {
        require(w, CIDADAO, EMPRESA);
        return w.estimates.stream().filter(e -> e.id() == id && e.owner() == w.personId).findFirst()
            .orElseThrow(() -> failure(NOT_FOUND, "Estimativa não encontrada."));
    }

    private static Payment payment(Workspace w, long id) {
        return w.payments.stream().filter(p -> p.id() == id).findFirst()
            .orElseThrow(() -> failure(NOT_FOUND, "Cobrança não encontrada."));
    }

    private static Payment lastPayment(Workspace w, long id) {
        return w.payments.reversed().stream().filter(p -> p.estimateId() == id).findFirst().orElse(null);
    }

    private void expire(Workspace w) {
        Instant now = clock.instant();
        w.payments.replaceAll(p -> p.status() == PENDENTE && now.isAfter(p.expires())
            ? new Payment(p.id(), p.estimateId(), p.code(), p.expires(), EXPIRADA, null) : p);
    }

    private static List<HistoryRow> paidEstimates(Workspace w, Long payer, String fuel, Integer year) {
        return w.estimates.stream().filter(e -> (payer == null || e.owner() == payer)
                && (fuel == null || fuel.isBlank() || e.fuel().equals(fuel)))
            .map(e -> new HistoryRow(e, lastPayment(w, e.id())))
            .filter(row -> row.payment() != null && row.payment().status() == PAGA
                && (year == null || row.payment().paidAt().atZone(LOCAL_ZONE).getYear() == year)).toList();
    }

    private static BigDecimal sum(List<HistoryRow> rows, Function<Estimate, BigDecimal> field) {
        return rows.stream().map(r -> field.apply(r.estimate())).reduce(ZERO, BigDecimal::add);
    }

    private static BigDecimal allocated(List<Allocation> allocations) {
        return allocations.stream().map(Allocation::amount).reduce(ZERO, BigDecimal::add);
    }

    private static BigDecimal available(Workspace w) {
        return sum(paidEstimates(w, null, null, null), Estimate::value).subtract(allocated(w.allocations));
    }

    private void audit(Workspace w, String event, String detail) {
        if (w.audit.size() == 3000) throw failure(CONFLICT, "O limite da trilha de demonstração foi atingido.");
        w.audit.add(new Audit(clock.instant(), event, detail));
    }

    private static String clean(String value, int max, String error) {
        if (value == null || value.isBlank() || value.strip().length() > max) throw failure(BAD_REQUEST, error);
        return value.strip().replaceAll("\\p{Cntrl}", "");
    }

    private static BigDecimal number(BigDecimal value, BigDecimal max, int scale, String error) {
        if (value == null || value.signum() <= 0 || value.scale() > scale || value.compareTo(max) > 0)
            throw failure(BAD_REQUEST, error);
        return value;
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(amount);
    }

    private static ResponseEntity<byte[]> download(String filename, String title, List<String> lines) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + ".pdf\"")
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(DemoDocuments.pdf(title, lines));
    }

    private static ResponseStatusException failure(org.springframework.http.HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
