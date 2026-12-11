package br.edu.unisc.ppa;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;

import br.edu.unisc.ppa.Workspace.Credential;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class DemoCredentials {
    // These public accounts intentionally grant access only to the browser's fictitious workspace.
    static final Map<String, Long> ACCOUNTS = Map.of(
        "cidadao@ppa.test", 1L,
        "empresa@ppa.test", 2L,
        "gestor@ppa.test", 3L,
        "engenharia@ppa.test", 4L,
        "admin@ppa.test", 5L
    );
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String demoHash = encoder.encode("PpaDemo2026!");
    private final String unknownHash = encoder.encode(java.util.UUID.randomUUID().toString());

    Long authenticate(Workspace workspace, String email, String password) {
        Long id = ACCOUNTS.get(email);
        String hash = id == null ? unknownHash : demoHash;
        if (id == null && workspace != null) {
            for (var entry : workspace.credentials.entrySet()) {
                if (entry.getValue().email().equals(email)) {
                    id = entry.getKey();
                    hash = entry.getValue().hash();
                    break;
                }
            }
        }
        return encoder.matches(password, hash) ? id : null;
    }

    void register(Workspace workspace, long id, String emailInput, String password) {
        save(workspace, id, normalize(emailInput), password, null);
    }

    void update(Workspace workspace, long id, String emailInput, String password) {
        if (emailInput == null && (password == null || password.isEmpty())) return;
        Credential current = workspace.credentials.get(id);
        String email = emailInput == null && current != null ? current.email() : normalize(emailInput);
        save(workspace, id, email, password, current);
    }

    private void save(Workspace workspace, long id, String email, String password, Credential current) {
        if (!email.matches("[a-z0-9][a-z0-9._+-]{0,62}@ppa\\.test"))
            throw new ResponseStatusException(BAD_REQUEST, "Use um e-mail fictício com o domínio @ppa.test.");
        boolean changingPassword = password != null && !password.isEmpty();
        if ((current == null || changingPassword) && (!validPassword(password) || password.length() < 8))
            throw new ResponseStatusException(BAD_REQUEST, "Informe uma senha com pelo menos 8 caracteres e no máximo 72 bytes.");
        if (ACCOUNTS.containsKey(email) || workspace.credentials.entrySet().stream()
                .anyMatch(entry -> entry.getKey() != id && entry.getValue().email().equals(email)))
            throw new ResponseStatusException(CONFLICT, "Já existe uma conta com esse e-mail.");
        String hash = changingPassword ? encoder.encode(password) : current.hash();
        workspace.credentials.put(id, new Credential(email, hash));
    }

    String emailFor(Workspace workspace, long id) {
        Credential saved = workspace.credentials.get(id);
        if (saved != null) return saved.email();
        return ACCOUNTS.entrySet().stream().filter(e -> e.getValue() == id)
            .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    static String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    static boolean validPassword(String password) {
        return password != null && !password.isEmpty() && password.length() <= 72
            && password.getBytes(StandardCharsets.UTF_8).length <= 72 && password.indexOf('\0') < 0;
    }
}
