package de.dadecker.inubit.mcp.application;

/**
 * The kinds of files the server uploads to INUBIT, each with its key of {@code uploads.maxBytes}
 * (feature 022, data-model.md "UploadType"). The file with the directory server details is a user
 * administration import too and shares that limit (research D-11).
 */
public enum UploadType {
    LICENSE("license"),
    KEYSTORE("keystore"),
    USER_IMPORT("userImport"),
    LDAP_DETAILS("userImport"),
    EDI_RULES("ediRules"),
    METADATA_IMPORT("metadataImport"),
    IS_CONNECTOR_INPUT("isConnectorInput"),
    LIBRARY("library");

    private final String limitKey;

    UploadType(String limitKey) {
        this.limitKey = limitKey;
    }

    public String limitKey() {
        return limitKey;
    }
}
