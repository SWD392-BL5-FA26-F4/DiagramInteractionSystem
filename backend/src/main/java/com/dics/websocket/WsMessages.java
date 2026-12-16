package com.dics.websocket;

import com.fasterxml.jackson.databind.JsonNode;

public final class WsMessages {

    private WsMessages() {
    }

    /** JOIN handshake (master §9.2): reconnecting clients carry last applied serverSeq. */
    public record JoinRequest(String clientId, Long lastSeq) {
    }

    public record LeaveRequest(String clientId) {
    }

    /** Ephemeral cursor (never sequenced/persisted). userId filled server-side. */
    public record CursorMessage(String clientId, Double x, Double y, String userId) {
    }

    /** Ephemeral drag ghost streamed while dragging; drop commits one sequenced MOVE. */
    public record DragMessage(String clientId, String objectId, Double x, Double y, String userId) {
    }

    /** Client detected a seq gap and asks the server to replay from lastSeq. */
    public record RequestReplayRequest(Long lastSeq, String clientId) {
    }

    /**
     * Sequenced realtime op. {@code fields} carries a minimized field-patch for
     * PATCH/MOVE (MOVE = {x,y} only); {@code object} is used only by CREATE/UPSERT.
     * {@code serverSeq} is assigned server-side exactly once per accepted transaction.
     */
    public record OperationMessage(
            String opId,
            String clientId,
            String type,
            String objectId,
            JsonNode object,
            Double x,
            Double y,
            String senderUserId,
            JsonNode fields,
            Long serverSeq) {

        public OperationMessage(String opId, String clientId, String type, String objectId,
                                JsonNode object, Double x, Double y, String senderUserId, Long serverSeq) {
            this(opId, clientId, type, objectId, object, x, y, senderUserId, null, serverSeq);
        }
    }
}
