package com.dics.entity;

/**
 * Permission granted to a non-owner via DiagramAccess / share link.
 * Intentionally excludes OWNER: ownership is Diagram.ownerId (DEC-09).
 * OWNER is represented only by EffectiveRole.
 */
public enum AccessPermission {
    VIEWER,
    EDITOR
}
