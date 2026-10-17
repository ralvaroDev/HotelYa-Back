package pe.ralvaro.hotelyaback;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Tag("integration")
@SpringBootTest(properties = {
    "spring.flyway.default-schema=hotelya_test", "spring.flyway.schemas=hotelya_test",
    "spring.flyway.placeholders.catalogSchema=hotelya_test", "spring.jpa.properties.hibernate.default_schema=hotelya_test",
    "owner.jwt.secret=hotelya-test-secret-not-for-production-123456789", "owner.upload-dir=${java.io.tmpdir}/hotelya-admin-test-uploads"
})
@AutoConfigureMockMvc
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class AdminAuthIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    private Long accountId;
    private final String credentials = "{\"email\":\" Admin@Example.com \",\"password\":\"password123\"}";
    record Session(String token, Cookie cookie) {}
    private Session session(MvcResult result, String cookieName) throws Exception {
        String cookie = result.getResponse().getHeaders("Set-Cookie").stream().filter(c -> c.startsWith(cookieName + "=")).findFirst().orElseThrow();
        return new Session(JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken"), MockCookie.parse(cookie));
    }
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder csrfPost(String path) throws Exception {
        String csrfPath = path.startsWith("/api/admin/") ? "/api/admin/auth/csrf" : "/api/auth/csrf";
        var response = mvc.perform(get(csrfPath)).andExpect(status().isOk()).andReturn().getResponse();
        String token = JsonPath.read(response.getContentAsString(), "$.token");
        String header = JsonPath.read(response.getContentAsString(), "$.headerName");
        var cookie = MockCookie.parse(response.getHeader("Set-Cookie"));
        return post(path).cookie(cookie).header(header, token);
    }
    private Session login() throws Exception {
        return session(mvc.perform(csrfPost("/api/admin/auth/login").contentType("application/json").content(credentials))
            .andExpect(status().isOk()).andReturn(), "HOTELYA_ADMIN_REFRESH");
    }
    @BeforeEach void setup() {
        accountId = jdbc.queryForObject("INSERT INTO hotelya_test.admin_account(email,password_hash,created_at) VALUES(?,?,now()) RETURNING id", Long.class, "admin@example.com", passwords.encode("password123"));
    }
    @AfterEach void cleanup() {
        for (var table : List.of("admin_session", "admin_account", "hotel", "owner_session", "owner_account")) jdbc.update("DELETE FROM hotelya_test." + table);
    }
    @Test void loginRequiresCsrfAndOnlyAcceptsAdminAccounts() throws Exception {
        mvc.perform(post("/api/admin/auth/login").contentType("application/json").content(credentials)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/hotels")).andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/api/admin/auth/register").contentType("application/json").content(credentials)).andExpect(status().isUnauthorized());
        for (String body : List.of(credentials.replace("password123", "wrong"), credentials.replace("Admin@Example.com", "missing@example.com")))
            mvc.perform(csrfPost("/api/admin/auth/login").contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM hotelya_test.admin_session", Integer.class));
        var s = login();
        mvc.perform(get("/api/admin/auth/me").header("Authorization", "Bearer " + s.token())).andExpect(status().isOk()).andExpect(jsonPath("$.email").value("admin@example.com"));
        assertTrue(s.cookie().isHttpOnly());
        assertEquals("/api/admin/auth", s.cookie().getPath());
    }
    @Test void realCsrfCookieIsSeparateAndRequired() throws Exception {
        var result = mvc.perform(get("/api/admin/auth/csrf")).andExpect(status().isOk()).andReturn();
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        var cookie = MockCookie.parse(result.getResponse().getHeader("Set-Cookie"));
        assertEquals("HOTELYA_ADMIN_XSRF", cookie.getName());
        assertTrue(cookie.isHttpOnly());
        assertEquals("/api/admin/auth", cookie.getPath());
        mvc.perform(post("/api/admin/auth/login").cookie(cookie).header("X-XSRF-TOKEN", token).contentType("application/json").content(credentials)).andExpect(status().isOk());
    }
    @Test void ownerAndAdminStayIsolatedEvenWithIdenticalIdsAndCoexistingCookies() throws Exception {
        jdbc.update("INSERT INTO hotelya_test.owner_account(id,email,password_hash,created_at) VALUES(?,?,?,now())", accountId, "owner@example.com", passwords.encode("password123"));
        var owner = session(mvc.perform(csrfPost("/api/auth/login").contentType("application/json").content("{\"email\":\"owner@example.com\",\"password\":\"password123\"}")).andExpect(status().isOk()).andReturn(), "HOTELYA_REFRESH");
        var admin = login();
        mvc.perform(get("/api/admin/hotels").header("Authorization", "Bearer " + owner.token())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/owner/hotel").header("Authorization", "Bearer " + admin.token())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + admin.token())).andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/api/admin/auth/login").contentType("application/json").content("{\"email\":\"owner@example.com\",\"password\":\"password123\"}")).andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/api/admin/auth/refresh").cookie(new Cookie("HOTELYA_ADMIN_REFRESH", owner.cookie().getValue()))).andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/api/auth/refresh").cookie(new Cookie("HOTELYA_REFRESH", admin.cookie().getValue()))).andExpect(status().isUnauthorized());
        mvc.perform(csrfPost("/api/admin/auth/logout").cookie(admin.cookie(), owner.cookie())).andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/hotels").header("Authorization", "Bearer " + admin.token())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + owner.token())).andExpect(status().isOk());
    }
    @Test void rotationReplayAndExpiryInvalidateAccess() throws Exception {
        var first = login();
        var rotated = session(mvc.perform(csrfPost("/api/admin/auth/refresh").cookie(first.cookie())).andExpect(status().isOk()).andReturn(), "HOTELYA_ADMIN_REFRESH");
        assertNotEquals(first.cookie().getValue(), rotated.cookie().getValue());
        mvc.perform(csrfPost("/api/admin/auth/refresh").cookie(first.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/auth/me").header("Authorization", "Bearer " + rotated.token())).andExpect(status().isUnauthorized());
        var expired = login();
        jdbc.update("UPDATE hotelya_test.admin_session SET expires_at = now() - interval '1 minute'");
        mvc.perform(csrfPost("/api/admin/auth/refresh").cookie(expired.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/hotels").header("Authorization", "Bearer " + expired.token())).andExpect(status().isUnauthorized());
    }
    @Test void catalogOnlyExposesPublishedHotelsAndHasNoWriteOperations() throws Exception {
        var s = login();
        Long published = jdbc.queryForObject("INSERT INTO hotelya_test.hotel(code,name,description,address,location,published) VALUES('admin-published','Publicado','','','Lima',true) RETURNING id", Long.class);
        Long draft = jdbc.queryForObject("INSERT INTO hotelya_test.hotel(code,name,description,address,location,published) VALUES('admin-draft','Borrador','','','Lima',false) RETURNING id", Long.class);
        mvc.perform(get("/api/admin/hotels").header("Authorization", "Bearer " + s.token())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/api/admin/hotels/" + published).header("Authorization", "Bearer " + s.token())).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Publicado"));
        mvc.perform(get("/api/admin/hotels/" + draft).header("Authorization", "Bearer " + s.token())).andExpect(status().isNotFound());
        mvc.perform(get("/api/hotels")).andExpect(status().isOk());
        mvc.perform(csrfPost("/api/admin/hotels").header("Authorization", "Bearer " + s.token()).contentType("application/json").content("{}")).andExpect(status().isForbidden());
    }
}
