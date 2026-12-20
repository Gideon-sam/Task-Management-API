package com.growfin.task_management_api.integration;

import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.enums.TaskStatus;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;

import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Login, the token checks (401) and the ownership rule (403).
class SecurityIT extends ApiTestSupport {
    private static final String LOGIN = "/api/auth/login";
    private static final String TASKS = "/api/tasks";
    private static final String TASK = TASKS + "/{id}";
    private static final String EMAIL = "gideon@gmail.com";

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    JwtDecoder jwtDecoder;

    // ---------- Login ----------

    @Test
    void loginReturnsAnRs256TokenThatLastsFifteenMinutes() throws Exception {
        long userId = createUser(EMAIL);

        MvcResult result = login(" GIDEON@gmail.com ", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.accessToken", not(blankOrNullString())))
                .andReturn();

        // Decode it the same way the app checks every request.
        String token = json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
        Jwt jwt = jwtDecoder.decode(token);
        assertEquals("RS256", jwt.getHeaders().get("alg"));
        assertEquals(String.valueOf(userId), jwt.getSubject());
        assertEquals("growfin-task-api", jwt.getClaimAsString("iss"));
        assertEquals(Duration.ofMinutes(15), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));

        // The token works on a protected endpoint.
        mvc.perform(get(TASKS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void loginIsStatelessAndSetsNoCookie() throws Exception {
        createUser(EMAIL);

        MvcResult result = login(EMAIL, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andReturn();

        assertNull(result.getRequest().getSession(false));
    }

    @Test
    void wrongPasswordReturns401() throws Exception {
        createUser(EMAIL);

        login(EMAIL, "Wrong-password-1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void unknownUsernameGetsTheSameAnswerAsAWrongPassword() throws Exception {
        login("nobody@gmail.com", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    @Test
    void userCreatedBeforeLoginExistedCannotLogIn() throws Exception {
        User olderUser = new User();
        olderUser.setName("Gideon");
        olderUser.setEmail(EMAIL);
        users.saveAndFlush(olderUser);

        login(EMAIL, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void loginRequiresAUsernameAndAPassword() throws Exception {
        mvc.perform(post(LOGIN).with(withoutToken()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"gideon@gmail.com"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("password: Password must not be blank"));
    }

    @ParameterizedTest(name = "Sign-up password of {0} characters is refused")
    @ValueSource(ints = {7, 73})
    void signUpRequiresAPasswordOf8To72Characters(int length) throws Exception {
        String body = json.createObjectNode().put("name", "Gideon").put("email", EMAIL)
                .put("password", "a".repeat(length)).toString();

        mvc.perform(post("/api/users").with(withoutToken()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("password: Password must be 8 to 72 characters"));

        assertEquals(0, users.count());
    }

    @Test
    void signUpResponseNeverIncludesThePassword() throws Exception {
        String body = json.createObjectNode().put("name", "Gideon").put("email", EMAIL)
                .put("password", PASSWORD).toString();

        mvc.perform(post("/api/users").with(withoutToken()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        // Only a BCrypt hash is stored.
        String stored = users.findByEmailIgnoreCase(EMAIL).orElseThrow().getPasswordHash();
        assertTrue(stored.startsWith("$2a$"));
    }

    // ---------- Open endpoints ----------

    @Test
    void healthCheckIsOpenWithoutAToken() throws Exception {
        mvc.perform(get("/actuator/health").with(withoutToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    // ---------- 401: missing, invalid or expired token ----------

    @ParameterizedTest(name = "No token on {0} returns 401")
    @ValueSource(strings = {"/api/tasks", "/api/tasks/1", "/api/users"})
    void requestWithoutATokenReturns401(String path) throws Exception {
        expectUnauthorized(mvc.perform(get(path).with(withoutToken())));
    }

    @Test
    void malformedTokenReturns401() throws Exception {
        expectUnauthorized(mvc.perform(get(TASKS).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token")));
    }

    @Test
    void tokenSignedWithAnotherKeyReturns401() throws Exception {
        KeyPair otherKeys = TestJwtKeys.newKeyPair();
        RSAKey otherKey = new RSAKey.Builder((RSAPublicKey) otherKeys.getPublic())
                .privateKey((RSAPrivateKey) otherKeys.getPrivate()).build();
        JwtEncoder forger = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(otherKey)));

        String token = sign(forger, claims("growfin-task-api", Instant.now(), Instant.now().plusSeconds(900)));

        expectUnauthorized(mvc.perform(get(TASKS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)));
    }

    @Test
    void expiredTokenReturns401() throws Exception {
        // Expired five minutes ago, beyond the one-minute allowance for clock differences.
        Instant issued = Instant.now().minus(Duration.ofMinutes(20));
        String token = sign(jwtEncoder, claims("growfin-task-api", issued, issued.plus(Duration.ofMinutes(15))));

        expectUnauthorized(mvc.perform(get(TASKS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)));
    }

    @Test
    void tokenFromAnotherIssuerReturns401() throws Exception {
        String token = sign(jwtEncoder, claims("someone-else", Instant.now(), Instant.now().plusSeconds(900)));

        expectUnauthorized(mvc.perform(get(TASKS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)));
    }

    // ---------- 403: a user may change or delete only their own tasks ----------

    @Test
    void anotherUserCannotReplaceTheTask() throws Exception {
        long ownerId = createUser(EMAIL);
        long taskId = createTask(ownerId, "Owner's task");
        actAs(createUser("ana@gmail.com"));

        expectForbidden(mvc.perform(put(TASK, taskId).contentType(MediaType.APPLICATION_JSON)
                .content(taskBody(ownerId, "Taken over").put("status", "PENDING").toString())));

        assertEquals("Owner's task", tasks.findById(taskId).orElseThrow().getTitle());
    }

    @Test
    void anotherUserCannotChangeTheStatus() throws Exception {
        long taskId = createTask(createUser(EMAIL), "Owner's task");
        actAs(createUser("ana@gmail.com"));

        expectForbidden(mvc.perform(patch(TASK + "/status", taskId).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status":"COMPLETED"}
                        """)));

        assertEquals(TaskStatus.PENDING, tasks.findById(taskId).orElseThrow().getStatus());
    }

    @Test
    void anotherUserCannotDeleteTheTask() throws Exception {
        long taskId = createTask(createUser(EMAIL), "Owner's task");
        actAs(createUser("ana@gmail.com"));

        expectForbidden(mvc.perform(delete(TASK, taskId)));

        assertTrue(tasks.existsById(taskId));
    }

    @Test
    void anotherUserCanStillReadTheTask() throws Exception {
        long taskId = createTask(createUser(EMAIL), "Owner's task");
        actAs(createUser("ana@gmail.com"));

        mvc.perform(get(TASK, taskId)).andExpect(status().isOk());
    }

    // ---------- Helpers ----------

    private ResultActions login(String username, String password) throws Exception {
        String body = json.createObjectNode().put("username", username).put("password", password).toString();
        return mvc.perform(post(LOGIN).with(withoutToken()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static JwtClaimsSet claims(String issuer, Instant issuedAt, Instant expiresAt) {
        return JwtClaimsSet.builder().issuer(issuer).subject("1").issuedAt(issuedAt).expiresAt(expiresAt).build();
    }

    private static String sign(JwtEncoder encoder, JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static void expectUnauthorized(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Missing, invalid or expired token"));
    }

    private static void expectForbidden(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("You can only change or delete your own tasks"));
    }
}
