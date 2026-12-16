package com.dics.service;

import com.dics.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Shared helper for the Diagram Content Schema v1 (contract for sync/compare/import/export):
 * {@code {"schemaVersion":1,"diagramType":"...","objects":[...],"viewport":{...}}}.
 * Object ids are the identity; UPSERT replaces by id, DELETE/MOVE act on one id.
 * Used by DiagramStorageService (save/import), SynchronizationService (realtime ops,
 * ADR-01 server-ordered, last-writer-wins per object id) and VersionService (compare).
 */
public final class DiagramContentHelper {

    public static final ObjectMapper MAPPER = new ObjectMapper();

    private DiagramContentHelper() {
    }

    public static String createEmptyContent(String diagramTypeId) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("schemaVersion", 1);
        root.put("diagramType", diagramTypeId);
        root.set("objects", MAPPER.createArrayNode());
        ObjectNode viewport = MAPPER.createObjectNode();
        viewport.put("x", 0);
        viewport.put("y", 0);
        viewport.put("zoom", 1);
        root.set("viewport", viewport);
        return write(root);
    }

    public static JsonNode parseContent(String json) {
        if (json == null || json.isBlank()) {
            throw ApiException.badRequest("Diagram content is required");
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            if (root == null || !root.isObject()) {
                throw ApiException.badRequest("Diagram content must be a JSON object");
            }
            return root;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw ApiException.badRequest("Invalid diagram content JSON: " + ex.getMessage());
        }
    }

    public static ArrayNode requireObjectsArray(JsonNode root) {
        JsonNode objects = root.path("objects");
        if (!objects.isArray()) {
            throw ApiException.badRequest("Diagram content must contain an 'objects' array");
        }
        return (ArrayNode) objects;
    }

    public static String applyUpsert(String contentJson, JsonNode objectNode) {
        if (objectNode == null || !objectNode.isObject() || !objectNode.hasNonNull("id")) {
            throw ApiException.badRequest("Object requires an 'id'");
        }
        ObjectNode root = mutableRoot(contentJson);
        ArrayNode objects = requireObjectsArray(root);
        String id = objectNode.get("id").asText();
        for (int i = 0; i < objects.size(); i++) {
            JsonNode existing = objects.get(i);
            if (existing.isObject() && id.equals(existing.path("id").asText(null))) {
                objects.set(i, objectNode);
                return write(root);
            }
        }
        objects.add(objectNode);
        return write(root);
    }

    public static String applyDelete(String contentJson, String objectId) {
        if (objectId == null || objectId.isBlank()) {
            throw ApiException.badRequest("DELETE_OBJECT requires objectId");
        }
        ObjectNode root = mutableRoot(contentJson);
        ArrayNode objects = requireObjectsArray(root);
        for (int i = 0; i < objects.size(); i++) {
            if (objectId.equals(objects.get(i).path("id").asText(null))) {
                objects.remove(i);
                break;
            }
        }
        return write(root);
    }

    public static String applyMove(String contentJson, String objectId, double x, double y) {
        if (objectId == null || objectId.isBlank()) {
            throw ApiException.badRequest("MOVE_OBJECT requires objectId");
        }
        ObjectNode root = mutableRoot(contentJson);
        ArrayNode objects = requireObjectsArray(root);
        for (JsonNode node : objects) {
            if (node.isObject() && objectId.equals(node.path("id").asText(null))) {
                ((ObjectNode) node).put("x", x);
                ((ObjectNode) node).put("y", y);
                break;
            }
        }
        return write(root);
    }

    public static List<String> listObjectIds(String contentJson) {
        JsonNode root = parseContent(contentJson);
        ArrayNode objects = requireObjectsArray(root);
        List<String> ids = new ArrayList<>();
        for (JsonNode node : objects) {
            String id = node.path("id").asText(null);
            if (id != null && !id.isBlank()) {
                ids.add(id);
            }
        }
        return ids;
    }

    public static JsonNode getObject(String contentJson, String objectId) {
        if (contentJson == null || objectId == null) {
            return null;
        }
        JsonNode root;
        try {
            root = parseContent(contentJson);
        } catch (ApiException ex) {
            return null;
        }
        if (!root.path("objects").isArray()) {
            return null;
        }
        for (JsonNode node : root.path("objects")) {
            if (objectId.equals(node.path("id").asText(null))) {
                return node;
            }
        }
        return null;
    }

    /** Ids present in the content, keyed lookup helper for compare. */
    public static Iterator<JsonNode> objects(String contentJson) {
        return requireObjectsArray(parseContent(contentJson)).elements();
    }

    /**
     * Field-level patch application for v1.2 minimized ops (BR-26/27):
     * sets only the named top-level fields on the target object. Receivers (and
     * this server mirror) merge per field; MOVE sends only {x,y}.
     */
    public static String applyPatch(String contentJson, String objectId, JsonNode fields) {
        if (objectId == null || objectId.isBlank()) {
            throw ApiException.badRequest("PATCH_OBJECT requires objectId");
        }
        if (fields == null || !fields.isObject()) {
            throw ApiException.badRequest("PATCH_OBJECT requires a fields object");
        }
        ObjectNode root = mutableRoot(contentJson);
        ArrayNode objects = requireObjectsArray(root);
        for (JsonNode node : objects) {
            if (node.isObject() && objectId.equals(node.path("id").asText(null))) {
                ObjectNode target = (ObjectNode) node;
                Iterator<Map.Entry<String, JsonNode>> it = fields.fields();
                while (it.hasNext()) {
                    Map.Entry<String, JsonNode> e = it.next();
                    // id is identity, never patched; deletions use DELETE_OBJECT.
                    if ("id".equals(e.getKey()) || e.getValue() == null || e.getValue().isNull()) {
                        continue;
                    }
                    target.set(e.getKey(), e.getValue());
                }
                break;
            }
        }
        return write(root);
    }

    /** Stable SHA-256 hex of the canonical content string (null-safe). */
    public static String hashContent(String contentJson) {
        String value = contentJson != null ? contentJson : "";
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private static ObjectNode mutableRoot(String contentJson) {
        JsonNode root = parseContent(contentJson);
        if (!root.isObject()) {
            throw ApiException.badRequest("Diagram content must be a JSON object");
        }
        return (ObjectNode) root;
    }

    private static String write(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (Exception ex) {
            throw ApiException.badRequest("Failed to serialize diagram content: " + ex.getMessage());
        }
    }
}
