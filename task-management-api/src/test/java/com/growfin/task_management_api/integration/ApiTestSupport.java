package com.growfin.task_management_api.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.growfin.task_management_api.repository.EmailJobRepository;
import com.growfin.task_management_api.repository.IdempotencyKeyRepository;
import com.growfin.task_management_api.repository.TaskRepository;
import com.growfin.task_management_api.repository.UserRepository;
import com.growfin.task_management_api.security.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ApiTestSupport.SignedInRequests.class)
abstract class ApiTestSupport {
    static final String PASSWORD = "Secret-password-1";

    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepository users;

    @Autowired
    TaskRepository tasks;

    @Autowired
    EmailJobRepository emailJobs;

    @Autowired
    IdempotencyKeyRepository idempotencyKeys;

    @Autowired
    ObjectMapper json;

    @Autowired
    TokenService tokenService;

    @Autowired
    SignedInRequests signedIn;

    // The app reads the test key pair, just as it reads the real PEM files in production.
    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        registry.add("jwt.public-key", () -> TestJwtKeys.PUBLIC_KEY.toUri().toString());
        registry.add("jwt.private-key", () -> TestJwtKeys.PRIVATE_KEY.toUri().toString());
    }

    @BeforeEach
    void emptyDatabase() {
        // Tasks refer to users, so clear tasks first.
        emailJobs.deleteAllInBatch();
        idempotencyKeys.deleteAllInBatch();
        tasks.deleteAllInBatch();
        users.deleteAllInBatch();
        signedIn.userId = null;
    }

    // Signs up a user. The first user a test creates becomes the logged-in user for its requests.
    long createUser(String email) throws Exception {
        String body = json.createObjectNode().put("name", "Gideon").put("email", email)
                .put("password", PASSWORD).toString();
        String response = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        long id = json.readTree(response).get("id").asLong();
        if (signedIn.userId == null) {
            signedIn.userId = id;
        }
        return id;
    }

    // From now on, send this test's requests as another user.
    void actAs(long userId) {
        signedIn.userId = userId;
    }

    // A request with no Authorization header at all.
    static RequestPostProcessor withoutToken() {
        return request -> {
            request.removeHeader(HttpHeaders.AUTHORIZATION);
            return request;
        };
    }

    long createTask(long userId, String title) throws Exception {
        return createTask(taskBody(userId, title));
    }

    long createTask(ObjectNode body) throws Exception {
        String response = mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return json.readTree(response).get("id").asLong();
    }

    ObjectNode taskBody(long userId, String title) {
        return json.createObjectNode()
                .put("title", title)
                .put("assignedUserId", userId)
                .put("dueDate", "2026-12-18")
                .put("priority", "HIGH");
    }

    // Adds "Authorization: Bearer <token>" to every request, signed with the app's real private key,
    // like a client that has logged in. A request that sets its own Authorization header keeps it.
    @TestConfiguration
    static class SignedInRequests implements MockMvcBuilderCustomizer {
        // Before a test creates any user, requests carry a valid token for a user ID that does not exist.
        private static final long NO_USER_YET = 999_999L;

        private final TokenService tokenService;
        Long userId;

        SignedInRequests(TokenService tokenService) {
            this.tokenService = tokenService;
        }

        @Override
        public void customize(ConfigurableMockMvcBuilder<?> builder) {
            builder.defaultRequest(get("/").with(request -> {
                if (request.getHeader(HttpHeaders.AUTHORIZATION) == null) {
                    long subject = userId == null ? NO_USER_YET : userId;
                    request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.createToken(subject));
                }
                return request;
            }));
        }
    }
}
