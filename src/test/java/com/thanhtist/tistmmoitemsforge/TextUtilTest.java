package com.thanhtist.tistmmoitemsforge;

import com.thanhtist.tistmmoitemsforge.util.TextUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextUtilTest {

    @Test
    void formatsMoneyWithThousandsSeparator() {
        assertEquals("10,000 Xu", TextUtil.formatMoney(10000.0, "#,###", " Xu"));
        assertEquals("1,500,000 Xu", TextUtil.formatMoney(1500000.0, "#,###", " Xu"));
        assertEquals("0 Xu", TextUtil.formatMoney(-100.0, "#,###", " Xu"));
    }

    @Test
    void formatsChancesCleanly() {
        assertEquals("50", TextUtil.formatChance(50.0));
        assertEquals("33.5", TextUtil.formatChance(33.5));
        assertEquals("0", TextUtil.formatChance(-5.0));
    }
}
