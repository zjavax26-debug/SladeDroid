package com.sladedroid.core;

import java.io.IOException;

/**
 * Open / save failure with a stable code the UI translates ("err_" + code): missing, empty, not_archive, bad_wad,
 * readonly, space, changed, verify, replace, too_big.
 */
public class ArchiveError extends IOException {
    public final String code, detail;

    public ArchiveError(String code, String detail) {
        super(code + (detail == null || detail.isEmpty() ? "" : ": " + detail));
        this.code = code;
        this.detail = detail == null ? "" : detail;
    }
}
