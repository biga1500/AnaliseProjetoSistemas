package br.edu.unisc.ppa;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:for-login-tests;DB_CLOSE_DELAY=-1")
class LoginTest {
    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate db;
    @Autowired private Clock clock;

    @Test
    void signsInWithCredentialsAndChecksPermissionsOnTheServer() throws Exception {
        CookieManager cookies = new CookieManager();
        HttpClient browser = HttpClient.newBuilder().cookieHandler(cookies).build();
        assertThat(get(browser, "/session").statusCode()).isEqualTo(204);
        assertThat(get(browser, "/public").statusCode()).isEqualTo(200);
        assertThat(get(browser, "/history").statusCode()).isEqualTo(401);
        assertThat(post(browser, "/session/login", credentials("cidadao", "senha incorreta"), true).statusCode())
            .isEqualTo(401);
        assertThat(post(browser, "/session/login", credentials("cidadao", "PpaDemo2026!"), false).statusCode())
            .isEqualTo(403);

        assertRole(login(browser, "cidadao", "PpaDemo2026!"), "CIDADAO");
        assertRole(get(browser, "/session"), "CIDADAO");
        assertThat(get(browser, "/history").statusCode()).isEqualTo(200);
        assertThat(get(browser, "/manager").statusCode()).isEqualTo(403);
        assertThat(get(browser, "/people").statusCode()).isEqualTo(403);
        assertThat(post(browser, "/session/profile", Map.of("id", 5), true).statusCode()).isEqualTo(404);
        assertThat(post(browser, "/session/logout", Map.of(), true).statusCode()).isEqualTo(204);
        assertThat(cookies.getCookieStore().getCookies()).anyMatch(cookie -> cookie.getName().equals("ppa_demo"));
        assertThat(get(browser, "/session").statusCode()).isEqualTo(204);
        assertThat(get(browser, "/history").statusCode()).isEqualTo(401);

        assertRole(login(browser, "empresa", "PpaDemo2026!"), "EMPRESA");
        assertRole(login(browser, "gestor", "PpaDemo2026!"), "GESTOR");
        assertThat(get(browser, "/manager").statusCode()).isEqualTo(200);
        assertRole(login(browser, "engenharia", "PpaDemo2026!"), "ENGENHARIA");
        assertThat(get(browser, "/factors").statusCode()).isEqualTo(200);
        assertRole(login(browser, "admin", "PpaDemo2026!"), "ADMINISTRADOR");

        String password = "ContaTeste92!";
        Map<String, String> account = Map.of("name", "Conta interna de teste",
            "email", "operador@ppa.test", "role", "GESTOR", "password", password);
        HttpResponse<String> created = post(browser, "/people", account, true);
        assertThat(created.statusCode()).isEqualTo(200);
        assertThat(created.body()).contains("operador@ppa.test").doesNotContain(password, "hash");
        assertThat(post(browser, "/people", account, true).statusCode()).isEqualTo(409);
        assertThat(login(HttpClient.newHttpClient(), "operador", password).statusCode()).isEqualTo(401);
        assertRole(login(browser, "operador", password), "GESTOR");
        assertThat(get(browser, "/manager").statusCode()).isEqualTo(200);
        assertThat(get(browser, "/people").statusCode()).isEqualTo(403);
    }

    @Test
    void signsInAndPreservesRecordsFromBeforeAuthenticationWasAdded() throws Exception {
        String workspaceId = UUID.randomUUID().toString();
        ObjectNode contents = json.valueToTree(Workspace.sample());
        contents.remove("credentials");
        contents.put("personId", 5);
        contents.put("nextId", 101);
        contents.withArray("estimates").addObject()
            .put("id", 100).put("owner", 1).put("fuel", "Gasolina").put("liters", 50)
            .put("co2", 128.85).put("value", 64.43).put("created", Instant.now(clock).toString());
        db.update("INSERT INTO workspaces (workspace_id, contents, touched) VALUES (?, ?, ?)",
            workspaceId, json.writeValueAsString(contents), clock.instant().getEpochSecond());

        CookieManager cookies = new CookieManager();
        HttpCookie workspace = new HttpCookie("ppa_demo", workspaceId);
        workspace.setVersion(0);
        workspace.setPath("/");
        cookies.getCookieStore().add(uri("/session"), workspace);
        HttpClient browser = HttpClient.newBuilder().cookieHandler(cookies).build();

        assertThat(get(browser, "/public").statusCode()).isEqualTo(200);
        assertThat(get(browser, "/session").statusCode()).isEqualTo(204);
        assertRole(login(browser, "cidadao", "PpaDemo2026!"), "CIDADAO");
        assertThat(get(browser, "/people").statusCode()).isEqualTo(403);
        HttpResponse<String> history = get(browser, "/history");
        assertThat(history.statusCode()).isEqualTo(200);
        assertThat(json.readTree(history.body()).get(0).path("estimate").path("id").asLong()).isEqualTo(100);

        assertThat(post(browser, "/estimates", Map.of("fuel", "Gasolina", "liters", 10), true).statusCode())
            .isEqualTo(200);
        String saved = db.queryForObject("SELECT contents FROM workspaces WHERE workspace_id = ?", String.class, workspaceId);
        assertThat(json.readTree(saved).has("personId")).isFalse();
        assertThat(json.readTree(saved).path("estimates").size()).isEqualTo(2);
    }

    @Test
    void managesAccountsAndRejectsExistingSessionsAfterDeletion() throws Exception {
        CookieManager cookies = new CookieManager();
        HttpClient admin = HttpClient.newBuilder().cookieHandler(cookies).build();
        assertRole(login(admin, "admin", "PpaDemo2026!"), "ADMINISTRADOR");
        String password = "ContaTeste92!";
        HttpResponse<String> created = post(admin, "/people", Map.of("name", "Conta de teste",
            "email", "nova@ppa.test", "role", "GESTOR", "password", password), true);
        assertThat(created.statusCode()).isEqualTo(200);
        String account = "/people/" + json.readTree(created.body()).path("id").asLong();
        assertThat(send(admin, "DELETE", "/people/1", null, true).statusCode()).isEqualTo(400);
        assertThat(send(admin, "PATCH", "/people/5", Map.of("name", "Outro nome"), true).statusCode()).isEqualTo(400);
        assertThat(send(admin, "PATCH", account, Map.of("email", "admin@ppa.test"), true).statusCode())
            .isEqualTo(409);
        HttpResponse<String> changed = send(admin, "PATCH", account,
            Map.of("name", "Conta atualizada", "email", "alterada@ppa.test", "role", "ENGENHARIA"), true);
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(changed.body()).contains("Conta atualizada", "alterada@ppa.test", "ENGENHARIA")
            .doesNotContain(password, "hash");

        CookieManager memberCookies = new CookieManager();
        HttpCookie workspace = cookies.getCookieStore().getCookies().stream()
            .filter(cookie -> cookie.getName().equals("ppa_demo")).findFirst().orElseThrow();
        memberCookies.getCookieStore().add(uri("/session"), workspace);
        HttpClient member = HttpClient.newBuilder().cookieHandler(memberCookies).build();
        assertThat(login(member, "nova", password).statusCode()).isEqualTo(401);
        assertRole(login(member, "alterada", password), "ENGENHARIA");
        assertThat(send(member, "PATCH", account, Map.of("name", "Sem permissão"), true).statusCode())
            .isEqualTo(403);
        assertThat(send(member, "DELETE", account, null, true).statusCode()).isEqualTo(403);

        String newPassword = "OutraSenha2026!";
        assertThat(send(admin, "PATCH", account, Map.of("password", newPassword), true).statusCode())
            .isEqualTo(200);
        assertThat(login(member, "alterada", password).statusCode()).isEqualTo(401);
        assertRole(login(member, "alterada", newPassword), "ENGENHARIA");
        assertThat(send(admin, "DELETE", account, null, true).statusCode()).isEqualTo(204);
        assertThat(get(member, "/factors").statusCode()).isEqualTo(401);
        assertThat(login(member, "alterada", newPassword).statusCode()).isEqualTo(401);
        assertThat(get(admin, "/people").body()).doesNotContain("alterada@ppa.test");
    }

    private HttpResponse<String> login(HttpClient browser, String account, String password) throws Exception {
        return post(browser, "/session/login", credentials(account, password), true);
    }

    private static Map<String, String> credentials(String account, String password) {
        return Map.of("email", account + "@ppa.test", "password", password);
    }

    private void assertRole(HttpResponse<String> response, String role) throws Exception {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.readTree(response.body()).path("person").path("role").asText()).isEqualTo(role);
    }

    private HttpResponse<String> get(HttpClient browser, String path) throws Exception {
        return browser.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(HttpClient browser, String path, Map<String, ?> body, boolean withHeader)
            throws Exception {
        return send(browser, "POST", path, body, withHeader);
    }

    private HttpResponse<String> send(HttpClient browser, String method, String path, Map<String, ?> body,
                                      boolean withHeader) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
        if (body == null) request.method(method, HttpRequest.BodyPublishers.noBody());
        else request.header("Content-Type", "application/json")
            .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (withHeader) request.header("X-PPA-Request", "1");
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + "/api" + path);
    }
}
