package br.edu.unisc.ppa;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import java.time.Clock;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Repository
class WorkspaceStore {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final Clock clock;

    WorkspaceStore(JdbcTemplate db, ObjectMapper json, Clock clock) {
        this.db = db;
        this.json = json;
        this.clock = clock;
    }

    @PostConstruct
    void createTable() {
        db.execute("""
            CREATE TABLE IF NOT EXISTS workspaces (
                workspace_id VARCHAR(36) PRIMARY KEY,
                contents TEXT NOT NULL,
                touched BIGINT NOT NULL
            )
            """);
    }

    @Transactional
    String create() {
        String id = UUID.randomUUID().toString();
        long now = clock.instant().getEpochSecond();
        db.update("DELETE FROM workspaces WHERE touched < ?", now - 7 * 24 * 3600);
        db.update("INSERT INTO workspaces VALUES (?, ?, ?)", id, encode(Workspace.sample()), now);
        return id;
    }

    boolean exists(String id) {
        if (id == null || id.length() != 36) return false;
        return Boolean.TRUE.equals(db.queryForObject(
            "SELECT COUNT(*) > 0 FROM workspaces WHERE workspace_id = ?", Boolean.class, id));
    }

    @Transactional
    <T> T use(String id, boolean write, Function<Workspace, T> action) {
        String lookup = "SELECT contents FROM workspaces WHERE workspace_id = ?";
        try {
            String contents = db.queryForObject(write ? lookup + " FOR UPDATE" : lookup, String.class, id);
            Workspace state = json.readValue(contents, Workspace.class);
            T result = action.apply(state);
            if (write) {
                db.update("UPDATE workspaces SET contents = ?, touched = ? WHERE workspace_id = ?",
                    encode(state), clock.instant().getEpochSecond(), id);
            }
            return result;
        } catch (EmptyResultDataAccessException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sessão expirada. Entre novamente.", e);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao ler dados de demonstração.", e);
        }
    }

    private String encode(Workspace state) {
        try {
            return json.writeValueAsString(state);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao guardar dados de demonstração.", e);
        }
    }
}
