package com.dics.controller;

import com.dics.common.ApiResponse;
import com.dics.registry.DiagramTypeDefinition;
import com.dics.registry.DiagramTypeRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/diagram-types")
public class DiagramTypeController {

    private final DiagramTypeRegistry diagramTypeRegistry;

    public DiagramTypeController(DiagramTypeRegistry diagramTypeRegistry) {
        this.diagramTypeRegistry = diagramTypeRegistry;
    }

    @GetMapping
    public ApiResponse<List<DiagramTypeDefinition>> listTypes() {
        return ApiResponse.ok(diagramTypeRegistry.listTypes());
    }

    @GetMapping("/{typeId}")
    public ApiResponse<DiagramTypeDefinition> getType(@PathVariable String typeId) {
        return ApiResponse.ok(diagramTypeRegistry.getType(typeId));
    }
}
