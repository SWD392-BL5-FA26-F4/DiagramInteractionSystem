package com.dics.entity;

/**
 * Provenance of a {@link DiagramVersion} row (master v1.2 §5.4 / DEC-07).
 * MANUAL = explicit/policy snapshot, FINAL_FLUSH = last-change flush at grace
 * expiry (at most one per session), RESTORE = created by restoring an older
 * version (restore never rewrites history, it INSERTs a new row).
 */
public enum VersionSource {
    MANUAL,
    FINAL_FLUSH,
    RESTORE
}
