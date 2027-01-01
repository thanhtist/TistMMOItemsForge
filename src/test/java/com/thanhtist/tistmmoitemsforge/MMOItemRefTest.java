package com.thanhtist.tistmmoitemsforge;

import com.thanhtist.tistmmoitemsforge.model.MMOItemRef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MMOItemRefTest {

    @Test
    void matchesStrictlyByTypeAndId() {
        MMOItemRef ref = new MMOItemRef("stone", "material", "upgrade_stone", 5, 0.0);
        assertEquals("MATERIAL:UPGRADE_STONE", ref.canonicalKey());
        assertTrue(ref.matches("MATERIAL", "UPGRADE_STONE"));
        assertTrue(ref.matches("material", "upgrade_stone"));
        assertFalse(ref.matches("SWORD", "UPGRADE_STONE"));
        assertFalse(ref.matches("MATERIAL", "FAKE_STONE"));
        assertFalse(ref.matches(null, "UPGRADE_STONE"));
    }
}
