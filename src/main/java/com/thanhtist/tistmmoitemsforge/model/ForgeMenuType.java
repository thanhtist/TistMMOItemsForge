package com.thanhtist.tistmmoitemsforge.model;

/**
 * Identifies each Forge GUI menu type.
 */
public enum ForgeMenuType {
    UPGRADE("upgrade"),
    SOCKET("socket"),
    GEMSTONE("gemstone");

    private final String id;

    ForgeMenuType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
