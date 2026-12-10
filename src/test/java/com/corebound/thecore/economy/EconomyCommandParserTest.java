package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class EconomyCommandParserTest {
    @Test
    void parsesPlainAndIsoFormattedAmounts() {
        assertEquals(new BigDecimal("12.50"), EconomyCommandParser.amount("12.5"));
        assertEquals(new BigDecimal("1234.56"), EconomyCommandParser.amount("1.234,56"));
    }

    @Test
    void rejectsNegativeZeroAndOverPrecision() {
        assertThrows(IllegalArgumentException.class, () -> EconomyCommandParser.amount("-1"));
        assertThrows(IllegalArgumentException.class, () -> EconomyCommandParser.amount("0"));
        assertThrows(IllegalArgumentException.class, () -> EconomyCommandParser.amount("1,234"));
    }

    @Test
    void permitsZeroWhenSettingAnAdminBalance() {
        assertEquals(new BigDecimal("0.00"), EconomyCommandParser.nonNegativeAmount("0"));
        assertThrows(IllegalArgumentException.class, () -> EconomyCommandParser.amount("0"));
    }

    @Test
    void parsesAdminActions() {
        assertEquals(EconomyRepository.Change.GIVE, EconomyCommandParser.change("give"));
        assertEquals(EconomyRepository.Change.REMOVE, EconomyCommandParser.change("REMOVE"));
        assertThrows(IllegalArgumentException.class, () -> EconomyCommandParser.change("deposit"));
    }
}
