package com.dics.registry;

import java.util.List;

public record DiagramTypeDefinition(
        String typeId,
        String name,
        String description,
        List<String> supportedShapes,
        List<String> supportedConnectors,
        String defaultShapeType,
        String defaultConnectorKind,
        boolean allowSelfLoop
) {
}
