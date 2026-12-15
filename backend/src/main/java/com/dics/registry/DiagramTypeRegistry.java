package com.dics.registry;

import com.dics.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@Component
public class DiagramTypeRegistry {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final Map<String, DiagramTypeDefinition> types = new LinkedHashMap<>();

    public DiagramTypeRegistry() {
        register(new DiagramTypeDefinition(
                "USE_CASE_DIAGRAM", "Use Case Diagram",
                "System actors and use cases.",
                List.of("ACTOR", "ELLIPSE", "RECTANGLE", "ROUNDED_RECTANGLE", "TEXT"),
                List.of("ASSOCIATION", "LINE", "ARROW"),
                "ELLIPSE", "ASSOCIATION", false));
        register(new DiagramTypeDefinition(
                "CLASS_DIAGRAM", "Class Diagram",
                "Classes, attributes, methods and relationships.",
                List.of("RECTANGLE", "ROUNDED_RECTANGLE", "TEXT"),
                List.of("ASSOCIATION", "GENERALIZATION", "DEPENDENCY", "LINE", "ARROW"),
                "RECTANGLE", "ASSOCIATION", false));
        register(new DiagramTypeDefinition(
                "ACTIVITY_DIAGRAM", "Activity Diagram",
                "Workflows, decisions and activities.",
                List.of("ROUNDED_RECTANGLE", "RECTANGLE", "DIAMOND", "ELLIPSE", "TEXT"),
                List.of("FLOW", "ARROW", "LINE"),
                "ROUNDED_RECTANGLE", "FLOW", true));
        register(new DiagramTypeDefinition(
                "SEQUENCE_DIAGRAM", "Sequence Diagram",
                "Object lifelines and message interactions over time.",
                List.of("RECTANGLE", "ROUNDED_RECTANGLE", "TEXT"),
                List.of("SEQUENCE_MESSAGE", "ARROW", "LINE"),
                "RECTANGLE", "SEQUENCE_MESSAGE", true));
        register(new DiagramTypeDefinition(
                "ERD_DIAGRAM", "Entity Relationship Diagram",
                "Entities, attributes and relationships.",
                List.of("RECTANGLE", "ROUNDED_RECTANGLE", "ELLIPSE", "DIAMOND", "DATABASE", "TEXT"),
                List.of("ER_RELATIONSHIP", "ASSOCIATION", "LINE"),
                "RECTANGLE", "ER_RELATIONSHIP", false));
        register(new DiagramTypeDefinition(
                "FLOWCHART", "Flowchart",
                "Process steps, decisions and flow.",
                List.of("RECTANGLE", "ROUNDED_RECTANGLE", "DIAMOND", "ELLIPSE", "DOCUMENT", "DATABASE", "TEXT"),
                List.of("FLOW", "ARROW", "LINE"),
                "RECTANGLE", "FLOW", true));
        register(new DiagramTypeDefinition(
                "MIND_MAP", "Mind Map",
                "Central topic with branching ideas.",
                List.of("ELLIPSE", "ROUNDED_RECTANGLE", "RECTANGLE", "TEXT"),
                List.of("MINDMAP_BRANCH", "LINE", "ARROW"),
                "ELLIPSE", "MINDMAP_BRANCH", false));
        register(new DiagramTypeDefinition(
                "NETWORK_DIAGRAM", "Network Diagram",
                "Nodes and connections in a network topology.",
                List.of("RECTANGLE", "ROUNDED_RECTANGLE", "ELLIPSE", "DIAMOND", "DATABASE", "TEXT"),
                List.of("LINE", "ARROW", "ASSOCIATION"),
                "RECTANGLE", "LINE", true));
    }

    private void register(DiagramTypeDefinition def) {
        types.put(def.typeId(), def);
    }

    public List<DiagramTypeDefinition> listTypes() {
        return List.copyOf(types.values());
    }

    public DiagramTypeDefinition getType(String typeId) {
        if (typeId == null || !types.containsKey(typeId)) {
            throw ApiException.badRequest("Unknown diagram type: " + typeId);
        }
        return types.get(typeId);
    }

    public boolean isSupported(String typeId) {
        return typeId != null && types.containsKey(typeId);
    }

    public void requireValidContent(String typeId, String contentJson) {
        DiagramTypeDefinition def = getType(typeId);
        if (contentJson == null || contentJson.isBlank()) {
            throw ApiException.badRequest("Diagram content is required");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(contentJson);
        } catch (Exception ex) {
            throw ApiException.badRequest("Invalid diagram content JSON: " + ex.getMessage());
        }
        JsonNode objects = root.path("objects");
        if (!objects.isArray()) {
            throw ApiException.badRequest("Diagram content must contain an 'objects' array");
        }
        for (JsonNode obj : objects) {
            JsonNode shapeNode = obj.get("shapeType");
            if (shapeNode != null && !shapeNode.isNull()) {
                String shapeType = shapeNode.asText();
                if (!shapeType.isBlank() && !def.supportedShapes().contains(shapeType)) {
                    throw ApiException.badRequest("Unsupported shapeType '" + shapeType
                            + "' for diagram type " + typeId);
                }
            }
        }
    }
}
