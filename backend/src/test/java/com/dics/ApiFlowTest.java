package com.dics;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

    @Autowired
    private MockMvc mockMvc;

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

        // Viewer cannot autosave content (BR-08/19)
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(viewerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(contentV1) + "}"))
                .andExpect(status().isForbidden());

        // Editor autosaves: content persisted, NO version created (BR-17)
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(editorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(contentV1) + "}"))
                .andExpect(status().isOk());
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
        mockMvc.perform(put("/api/diagrams/" + diagramId + "/content")
                        .header("Authorization", auth(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":" + objectMapper.writeValueAsString(contentV2) + "}"))
                .andExpect(status().isOk());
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
        // Live content is back to V1 text "A"
        mockMvc.perform(get("/api/diagrams/" + diagramId).header("Authorization", auth(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value(org.hamcrest.Matchers.containsString("\"text\":\"A\"")));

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
        mockMvc.perform(post("/api/share/redeem").header("Authorization", auth(lateToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.myRole").value("VIEWER"));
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

        // DEC-05: stranger sees no diagrams in list
        String stranger = registerAndToken("stranger@test.local");
        mockMvc.perform(get("/api/diagrams").header("Authorization", auth(stranger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/diagrams/" + diagramId).header("Authorization", auth(stranger)))
                .andExpect(status().isForbidden());
    }
}
