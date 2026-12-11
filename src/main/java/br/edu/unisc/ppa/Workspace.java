package br.edu.unisc.ppa;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Earlier workspaces stored the selected profile here. The login session now supplies the active account.
@JsonIgnoreProperties("personId")
final class Workspace {
    enum Role { CIDADAO, EMPRESA, GESTOR, ENGENHARIA, ADMINISTRADOR }
    enum Status { PENDENTE, PAGA, EXPIRADA, CANCELADA }

    record Factor(long id, String fuel, BigDecimal factor, BigDecimal price, LocalDate from, boolean active) {}
    record Estimate(long id, long owner, String fuel, BigDecimal liters, BigDecimal co2, BigDecimal value, Instant created) {}
    record Payment(long id, long estimateId, String code, Instant expires, Status status, Instant paidAt) {}
    record Project(long id, String name, boolean active) {}
    record Allocation(long id, Long projectId, BigDecimal amount, Long reversalOf, String reason, Instant at) {}
    record Person(long id, String name, Role role) {}
    record Credential(String email, String hash) {}
    record Audit(Instant time, String operation, String detail) {}

    public long nextId = 100;
    long personId;
    public List<Factor> factors = new ArrayList<>();
    public List<Estimate> estimates = new ArrayList<>();
    public List<Payment> payments = new ArrayList<>();
    public List<Project> projects = new ArrayList<>();
    public List<Allocation> allocations = new ArrayList<>();
    public List<Person> people = new ArrayList<>();
    public Map<Long, Credential> credentials = new HashMap<>();
    public List<Audit> audit = new ArrayList<>();

    Person current() {
        return people.stream().filter(p -> p.id() == personId).findFirst().orElseThrow();
    }

    long id() {
        return nextId++;
    }

    static Workspace sample() {
        Workspace w = new Workspace();
        LocalDate start = LocalDate.of(2026, 1, 1);
        w.factors.addAll(List.of(
            new Factor(1, "Gasolina", new BigDecimal("2.577"), new BigDecimal("0.50"), start, true),
            new Factor(2, "Diesel", new BigDecimal("3.338"), new BigDecimal("0.50"), start, true)
        ));
        w.projects.addAll(List.of(
            new Project(1, "Recuperação de Nascentes", true),
            new Project(2, "Preservação do Cinturão Verde", true),
            new Project(3, "Restauração de Matas Ciliares", true)
        ));
        w.people.addAll(List.of(
            new Person(1, "Participante de exemplo", Role.CIDADAO),
            new Person(2, "Empresa de exemplo", Role.EMPRESA),
            new Person(3, "Gestão ambiental", Role.GESTOR),
            new Person(4, "Engenharia ambiental", Role.ENGENHARIA),
            new Person(5, "Administração do programa", Role.ADMINISTRADOR)
        ));
        return w;
    }
}
