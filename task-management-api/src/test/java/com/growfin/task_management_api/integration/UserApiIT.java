package com.growfin.task_management_api.integration;

import com.growfin.task_management_api.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserApiIT extends ApiTestSupport {
    private static final String USERS = "/api/users";
    private static final String USER_BY_ID = USERS + "/{id}";
    private static final String SEARCH = USERS + "/search";

    @Test
    void createsAUserWithNormalizedValues() throws Exception {
        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"  Gideon  ","email":"  GIDEON@GMAIL.COM  ","password":"Secret-password-1"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith(USERS + "/")))
                .andExpect(jsonPath("$.name").value("Gideon"))
                .andExpect(jsonPath("$.email").value("gideon@gmail.com"));

        assertTrue(users.findByEmailIgnoreCase("gideon@gmail.com").isPresent());
    }

    @Test
    void listsUsers() throws Exception {
        long id = createUser("gideon@gmail.com");

        mvc.perform(get(USERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void readsUserById() throws Exception {
        long id = createUser("gideon@gmail.com");

        mvc.perform(get(USER_BY_ID, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("gideon@gmail.com"));
    }

    @Test
    void findsAnOlderMixedCaseEmail() throws Exception {
        User olderUser = new User();
        olderUser.setName("Gideon");
        olderUser.setEmail("Gideon@Gmail.com");
        long id = users.saveAndFlush(olderUser).getId();

        mvc.perform(get(SEARCH).param("email", "gideon@gmail.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        createUser("gideon@gmail.com");

        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Other user","email":"GIDEON@gmail.com","password":"Secret-password-1"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A user with this email already exists"));

        assertEquals(1, users.count());
    }

    @Test
    void updatesNameAndEmail() throws Exception {
        long id = createUser("gideon@gmail.com");

        String newName = "Gideon Samuel";
        String body = json.createObjectNode().put("name", newName).put("email", "  NEW@GMAIL.COM  ").toString();

        mvc.perform(put(USER_BY_ID, id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(newName))
                .andExpect(jsonPath("$.email").value("new@gmail.com"));

        assertEquals("new@gmail.com", users.findById(id).orElseThrow().getEmail());
    }

    @Test
    void updatingAMissingUserReturns404() throws Exception {
        mvc.perform(put(USER_BY_ID, 999).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Gideon","email":"gideon@gmail.com"}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User not found with ID: 999"));

        assertEquals(0, users.count());
    }

    @Test
    void rejectedUpdateLeavesOriginalUserIntact() throws Exception {
        long id = createUser("gideon@gmail.com");
        createUser("other@gmail.com");

        mvc.perform(put(USER_BY_ID, id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Attempted rename","email":"OTHER@gmail.com"}
                        """))
                .andExpect(status().isConflict());

        assertEquals("Gideon", users.findById(id).orElseThrow().getName());
    }

    @Test
    void deletesTheSelectedUser() throws Exception {
        long id = createUser("gideon@gmail.com");
        long otherId = createUser("other@gmail.com");

        mvc.perform(delete(USER_BY_ID, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        assertFalse(users.existsById(id));
        assertTrue(users.existsById(otherId));
    }

    @Test
    void refusesToDeleteUserWithAnAssignedTask() throws Exception {
        long id = createUser("gideon@gmail.com");
        long taskId = createTask(id, "Prepare review");

        mvc.perform(delete(USER_BY_ID, id))
                .andExpect(status().isConflict());

        assertTrue(users.existsById(id));
        assertTrue(tasks.existsById(taskId));
    }

    @Test
    void removedDeleteAliasReturns404() throws Exception {
        long id = createUser("gideon@gmail.com");

        mvc.perform(delete(USER_BY_ID + "/permanent", id))
                .andExpect(status().isNotFound());

        assertTrue(users.existsById(id));
    }
}
