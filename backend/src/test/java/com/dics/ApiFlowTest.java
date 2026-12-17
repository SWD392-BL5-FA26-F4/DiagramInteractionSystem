package com.dics;

import com.fasterxml.jackson.databind.JsonNode;
import com.dics.auth.AuthService;
import com.dics.entity.AuthProvider;
import com.dics.entity.User;
import com.dics.repository.DiagramInvitationRepository;
import com.dics.repository.UserRepository;
import com.dics.service.EmailNotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/**
 * End-to-end flow over the frozen contract: register/login (JWT), create diagram
 * (creator = Owner, BR-01), Viewer cannot edit/save/snapshot (BR-08/09/19, DEC-02),
 * AutoSave persists content without creating a version (BR-17), snapshot + restore
 * creates a NEW version and preserves history (BR-11/18), share-link redeem after
 * login only (DEC-04), DEC-09 forced-leave path exercised via revoke.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiFlowTest {

    @MockBean
    private EmailNotificationService emailNotificationService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DiagramInvitationRepository diagramInvitationRepository;

    @Autowired
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    private String registerAndToken(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test User\",\"email\":\"" + email
                                + "\",\"password\":\"secret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        JsonNode body = objectMapper.readTree(res.getResponse().getContentAsString());
        return body.path("data").path("accessToken").asText();
    }

    private String auth(String token) {
        return "Bearer " + token;
    }

    private JsonNode fetchData(String token, String diagramId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/diagrams/" + diagramId)
                        .header("Authorization", auth(token)))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private void putContentChecked(String token, String diagramId, String content,
                                   long expectedVersion, long expectedServerSeq) throws Exception {
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(content)
                                + ",\"expectedVersion\":" + expectedVersion
                                + ",\"expectedServerSeq\":" + expectedServerSeq + "}"))
                .andExpect(status().isOk());
    }

    private long versionOf(JsonNode data) {
        JsonNode v = data.path("objectVersion");
        return v.isMissingNode() || v.isNull() ? 0L : v.asLong();
    }

    private void awaitContentContains(String token, String diagramId, String needle) throws Exception {
        for (int i = 0; i < 50; i++) {
            String content = fetchData(token, diagramId).path("content").asText("");
            if (content.contains(needle)) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Content did not contain expected text within timeout");
    }

    @Test
    void fullFlowViewerBlockedAutosaveVsSnapshotAndRestoreCreatesNewVersion() throws Exception {
        String ownerToken = registerAndToken("owner@test.local");
        String viewerToken = registerAndToken("viewer@test.local");
        String editorToken = registerAndToken("editor@test.local");

        // Wrong password -> 401 envelope
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@test.local\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/diagrams")).andExpect(status().isUnauthorized());

        // Create diagram as owner
        MvcResult created = mockMvc.perform(post("/api/diagrams")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Flow\",\"description\":\"d\",\"diagramType\":\"FLOWCHART\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.myRole").value("OWNER"))
                .andExpect(jsonPath("$.data.isOwner").value(true))
                .andReturn();
        String diagramId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("diagramId").asText();

        // Unknown diagram type rejected by registry
        mockMvc.perform(post("/api/diagrams").header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"description\":\"\",\"diagramType\":\"NOPE\"}"))
                .andExpect(status().isBadRequest());

        // Grant viewer + editor by email (owner only)
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/access")
                        .header("Authorization", auth(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"viewer@test.local\",\"permission\":\"VIEWER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/access")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"viewer@test.local\",\"permission\":\"VIEWER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permission").value("VIEWER"));
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/access")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"editor@test.local\",\"permission\":\"EDITOR\"}"))
                .andExpect(status().isOk());

        String contentV1 = "{\"schemaVersion\":1,\"diagramType\":\"FLOWCHART\",\"objects\":["
                + "{\"id\":\"o1\",\"kind\":\"SHAPE\",\"shapeType\":\"RECTANGLE\",\"connectorKind\":null,"
                + "\"x\":10,\"y\":10,\"width\":160,\"height\":80,\"rotation\":0,\"text\":\"A\","
                + "\"style\":{\"fill\":\"#fff\",\"stroke\":\"#000\",\"fontSize\":14},\"properties\":{},"
                + "\"sourceId\":null,\"targetId\":null}],\"viewport\":{\"x\":0,\"y\":0,\"zoom\":1}}";

        verify(emailNotificationService, atLeastOnce()).sendDiagramShared(
                eq("viewer@test.local"), anyString(), eq("VIEWER"), contains("/diagrams/"), anyString());

        // Viewer cannot autosave content (BR-08/19)
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(contentV1) + "}"))
                .andExpect(status().isForbidden());

        // Whole-doc save WITHOUT expectedVersion/expectedServerSeq -> 409 (master BR-24)
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(editorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(contentV1) + "}"))
                .andExpect(status().isConflict());

        // Checked whole-doc checkpoint (cold path): persists content, NO version created (BR-17)
        JsonNode beforeSave = fetchData(editorToken, diagramId);
        putContentChecked(editorToken, diagramId, contentV1,
                versionOf(beforeSave), beforeSave.path("serverSeq").asLong(0));

        // Replaying the same stale expectedVersion/expectedServerSeq -> 409 (stale whole-doc writer rejected)
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(editorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(contentV1)
                                + ",\"expectedVersion\":" + versionOf(beforeSave)
                                + ",\"expectedServerSeq\":" + beforeSave.path("serverSeq").asLong(0) + "}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(editorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // Viewer cannot even view version history (DEC-02)
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(viewerToken)))
                .andExpect(status().isForbidden());

        // Editor snapshot (DEC-03 default allowed) -> V1
        MvcResult snap1 = mockMvc.perform(post("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(editorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"first\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber").value(1))
                .andReturn();
        String v1Id = objectMapper.readTree(snap1.getResponse().getContentAsString())
                .path("data").path("versionId").asText();

        // Change content + second snapshot -> V2
        String contentV2 = contentV1.replace("\"text\":\"A\"", "\"text\":\"B\"");
        JsonNode beforeV2 = fetchData(ownerToken, diagramId);
        putContentChecked(ownerToken, diagramId, contentV2,
                versionOf(beforeV2), beforeV2.path("serverSeq").asLong(0));
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"second\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber").value(2));

        // Compare V1 -> V2 sees the text change
        MvcResult cmp = mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions/compare")
                        .header("Authorization", auth(ownerToken))
                        .param("from", v1Id)
                        .param("to", v1Id))
                .andExpect(status().isOk())
                .andReturn();
        String v2Id = objectMapper.readTree(mockMvc.perform(
                        get("/api/diagrams/" + diagramId + "/versions").header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").get(0).path("versionId").asText();
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions/compare")
                        .header("Authorization", auth(ownerToken)).param("from", v1Id).param("to", v2Id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changed.length()").value(1))
                .andExpect(jsonPath("$.data.changed[0].objectId").value("o1"));

        // Editor restore blocked by default (DEC-03 owner-only)
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/versions/" + v1Id + "/restore")
                        .header("Authorization", auth(editorToken)))
                .andExpect(status().isForbidden());

        // Owner restore V1 -> creates V3, history preserved (BR-11/18)
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/versions/" + v1Id + "/restore")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.versionNumber").value(3))
                .andExpect(jsonPath("$.data.description").value(org.hamcrest.Matchers.containsString("Restored from version 1")));
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        // Live content returns to V1 text "A" once the debounced flush lands
        // (restore goes through lock/seq/flush, not a direct DB write)
        awaitContentContains(ownerToken, diagramId, "\"text\":\"A\"");

        // Share link: create by owner, redeem requires login (DEC-04)
        MvcResult link = mockMvc.perform(post("/api/diagrams/" + diagramId + "/share-link")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permission\":\"VIEWER\"}"))
                .andExpect(status().isOk()).andReturn();
        String token = objectMapper.readTree(link.getResponse().getContentAsString())
                .path("data").path("token").asText();
        mockMvc.perform(post("/api/share/redeem").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isUnauthorized());
        String lateToken = registerAndToken("late@test.local");
        mockMvc.perform(get("/api/diagrams").header("Authorization", auth(lateToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(post("/api/share/redeem").header("Authorization", auth(lateToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.myRole").value("VIEWER"));
        mockMvc.perform(get("/api/diagrams").header("Authorization", auth(lateToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].myRole").value("VIEWER"));
        // Revoked link no longer redeems
        mockMvc.perform(delete("/api/diagrams/" + diagramId + "/share-link")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk());
        String late2 = registerAndToken("late2@test.local");
        mockMvc.perform(post("/api/share/redeem").header("Authorization", auth(late2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isNotFound());

        // Session join: viewer may join (presence), end by owner
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/sessions/join")
                        .header("Authorization", auth(viewerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/sessions/join")
                        .header("Authorization", auth(editorToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/sessions/active")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.participants.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // Owner end: final flush seals at most one FINAL_FLUSH version, then ENDED (grace finalize)
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/sessions/end")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/sessions/active")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].source").value("FINAL_FLUSH"));
        // Second end is a no-op: still exactly one FINAL_FLUSH (UNIQUE final_flush_session_id)
        mockMvc.perform(post("/api/diagrams/" + diagramId + "/sessions/end")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/diagrams/" + diagramId + "/versions")
                        .header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));

        // DEC-05: stranger sees no diagrams in list
        String stranger = registerAndToken("stranger@test.local");
        mockMvc.perform(get("/api/diagrams").header("Authorization", auth(stranger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/diagrams/" + diagramId).header("Authorization", auth(stranger)))
                .andExpect(status().isForbidden());
    }

    @Test
    void passwordResetUsesSixCharacterCodeAndUpdatesPassword() throws Exception {
        registerAndToken("reset@test.local");
        clearInvocations(emailNotificationService);

        mockMvc.perform(post("/api/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "missing@test.local"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "reset@test.local"))))
                .andExpect(status().isOk());

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailNotificationService).sendPasswordResetCode(eq("reset@test.local"), codeCaptor.capture());
        String code = codeCaptor.getValue();
        assertTrue(code.matches("[A-Z2-9]{6}"));

        mockMvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "reset@test.local",
                                "code", code,
                                "newPassword", "new-secret-123"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "reset@test.local", "password", "secret123"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "reset@test.local", "password", "new-secret-123"))))
                .andExpect(status().isOk());
    }

    @Test
    void firstGoogleLoginCreatesPasswordlessAccountAndStoresTokens() {
        AuthService.AuthResult first = authService.googleLogin(
                "google-subject-1", "google-user@test.local", "Google User",
                "google-access-1", "google-refresh-1", Instant.now().plusSeconds(3600));
        assertTrue(first.accessToken() != null && !first.accessToken().isBlank());

        User created = userRepository.findByEmail("google-user@test.local").orElseThrow();
        assertNull(created.getPasswordHash());
        assertEquals(AuthProvider.GOOGLE, created.getAuthProvider());
        assertEquals("google-subject-1", created.getGoogleSubject());
        assertEquals("google-access-1", created.getGoogleAccessToken());
        assertEquals("google-refresh-1", created.getGoogleRefreshToken());

        authService.googleLogin(
                "google-subject-1", "google-user@test.local", "Google User",
                "google-access-2", null, Instant.now().plusSeconds(7200));
        User updated = userRepository.findByEmail("google-user@test.local").orElseThrow();
        assertEquals(created.getId(), updated.getId());
        assertEquals("google-access-2", updated.getGoogleAccessToken());
        assertEquals("google-refresh-1", updated.getGoogleRefreshToken());
    }

    @Test
    void emailInvitationForUnregisteredUserBecomesAccessAfterAcceptance() throws Exception {
        String ownerToken = registerAndToken("invite-owner@test.local");
        MvcResult created = mockMvc.perform(post("/api/diagrams")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Invite diagram", "description", "", "diagramType", "USE_CASE_DIAGRAM"))))
                .andExpect(status().isOk())
                .andReturn();
        String diagramId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("diagramId").asText();

        mockMvc.perform(post("/api/diagrams/" + diagramId + "/access")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "future-editor@test.local", "permission", "EDITOR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        String invitationToken = diagramInvitationRepository
                .findByDiagramIdAndEmail(diagramId, "future-editor@test.local").orElseThrow().getToken();
        String inviteeToken = registerAndToken("future-editor@test.local");
        mockMvc.perform(post("/api/share/invitation")
                        .header("Authorization", auth(inviteeToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", invitationToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.myRole").value("EDITOR"));
        mockMvc.perform(get("/api/diagrams").header("Authorization", auth(inviteeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].myRole").value("EDITOR"));
    }

    @Test
    void googleLoginStartRedirectsToGoogleWhenConfigured() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/google/start"))
                .andExpect(status().isFound())
                .andReturn();
        String location = result.getResponse().getRedirectedUrl();
        assertTrue(location != null && location.startsWith("https://accounts.google.com/o/oauth2/v2/auth"));
    }
}
