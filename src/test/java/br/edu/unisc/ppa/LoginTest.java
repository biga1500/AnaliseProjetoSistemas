package br.edu.unisc.ppa;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:for-login-tests;DB_CLOSE_DELAY=-1")
class LoginTest {
    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;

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
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (withHeader) request.header("X-PPA-Request", "1");
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + "/api" + path);
    }
}
