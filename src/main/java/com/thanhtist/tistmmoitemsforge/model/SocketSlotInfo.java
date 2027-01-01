package com.thanhtist.tistmmoitemsforge.model;

/**
 * Represents one socket on an MMOItems equipment item (either filled with a Gem Stone or empty).
 */
public record SocketSlotInfo(
        int index,
        boolean filled,
        String socketColor,
        String gemName,
        String gemId
) {
    public static SocketSlotInfo filled(int index, String socketColor, String gemName, String gemId) {
        return new SocketSlotInfo(index, true, socketColor, gemName, gemId);
    }

    public static SocketSlotInfo empty(int index, String socketColor) {
        return new SocketSlotInfo(index, false, socketColor, "", "");
    }
}
