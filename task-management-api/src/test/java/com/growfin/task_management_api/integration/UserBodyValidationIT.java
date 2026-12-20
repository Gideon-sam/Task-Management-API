package com.growfin.task_management_api.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserBodyValidationIT extends ApiTestSupport {
    private static final String USERS = "/api/users";
    private static final String TEST_EMAIL = "gideon@gmail.com";

    @ParameterizedTest(name = "Reject search email [{0}]")
    @ValueSource(strings = {
            "", "  ", "not-an-email", "gideon@example.com",
            "gideon@gmail.com.example.com", "@gmail.com", "given name@gmail.com"
    })
    void searchRequiresAValidGmailAddress(String email) throws Exception {
        mvc.perform(get(USERS + "/search").param("email", email))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest(name = "Create with name length {0} returns {1}")
    @CsvSource({"100, 201", "101, 400"})
    void createEnforcesTheNameLengthLimit(int length, int expectedStatus) throws Exception {
        String body = json.createObjectNode().put("name", "a".repeat(length))
                .put("email", TEST_EMAIL).put("password", PASSWORD).toString();

        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "Update with name length {0} returns {1}")
    @CsvSource({"100, 200", "101, 400"})
    void updateEnforcesTheNameLengthLimit(int length, int expectedStatus) throws Exception {
        long id = createUser(TEST_EMAIL);
        String body = json.createObjectNode().put("name", "a".repeat(length))
                .put("email", TEST_EMAIL).toString();

        mvc.perform(put(USERS + "/{id}", id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "Reject update with email {0}")
    @ValueSource(strings = {"null", "true", "\"\"", "\"gideon@outlook.com\""})
    void invalidEmailDoesNotChangeTheUser(String email) throws Exception {
        long id = createUser(TEST_EMAIL);
        String body = """
                {"name":"Changed name","email":%s}
                """.formatted(email);

        mvc.perform(put(USERS + "/{id}", id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        var user = users.findById(id).orElseThrow();
        assertEquals("Gideon", user.getName());
        assertEquals(TEST_EMAIL, user.getEmail());
    }

    @Test
    void listsAnEmptyArrayWhenThereAreNoUsers() throws Exception {
        mvc.perform(get(USERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void searchReturns404ForAValidEmailWithoutAnAccount() throws Exception {
        mvc.perform(get(USERS + "/search").param("email", TEST_EMAIL))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchFindsAnEmailWithAPlusTag() throws Exception {
        String email = "gideon+demo@gmail.com";
        long id = createUser(email);

        mvc.perform(get(USERS + "/search").param("email", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value(email));
    }
}
