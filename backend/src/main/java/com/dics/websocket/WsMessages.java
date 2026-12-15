package com.dics.websocket;

import com.fasterxml.jackson.databind.JsonNode;

public final class WsMessages {

    private WsMessages() {
    }

    public record JoinRequest(String clientId) {
    }

    public record LeaveRequest(String clientId) {
    }

    /** userId is filled server-side; client sends without it. */
    public record CursorMessage(String clientId, Double x, Double y, String userId) {
    }

    public record OperationMessage(
            String opId,
            String clientId,
            String type,
            String objectId,
            JsonNode object,
            Double x,
            Double y,
            String senderUserId,
            Long serverSeq) {
    }
}
