package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class PickaxeMasteryMathTest {
    @Test
    void repairIsTheOnlyRegularPickaxeMasteryReducedToOneLevel() {
        assertEquals(1, PickaxeMasteryMath.maxLevel(PickaxeUpgrade.REPAIR));
        assertEquals(1, PickaxeMasteryMath.maxLevel(PickaxeUpgrade.TELEKINESIS));
        assertEquals(3, PickaxeMasteryMath.maxLevel(PickaxeUpgrade.EXTRA_DROP));
        assertEquals(10, PickaxeMasteryMath.maxLevel(PickaxeUpgrade.EFFICIENCY));
        assertEquals(10, PickaxeMasteryMath.maxLevel(PickaxeUpgrade.FORTUNE));
        assertEquals(10, PickaxeMasteryMath.maxLevel(PickaxeUpgrade.DURABILITY));
    }

    @Test
    void staleRepairConfigIsMigratedWithoutChangingOtherSettings() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("items.repair.max-level", 10);
        config.set("items.repair.base-mineral-cost", 200.0);
        config.set("items.repair.base-vegetal-cost", 150.0);
        config.set("items.repair.cost-multiplier", 1.75);
        config.set("items.efficiency.max-level", 10);
        config.set("items.fortune.max-level", 10);

        PickaxeMasteryMath.enforceSingleLevelRepair(config);

        assertEquals(1, config.getInt("items.repair.max-level"));
        assertEquals(200.0, config.getDouble("items.repair.base-mineral-cost"), 0.0);
        assertEquals(150.0, config.getDouble("items.repair.base-vegetal-cost"), 0.0);
        assertEquals(1.75, config.getDouble("items.repair.cost-multiplier"));
        assertEquals(10, config.getInt("items.efficiency.max-level"));
        assertEquals(10, config.getInt("items.fortune.max-level"));
    }

    @Test
    void legacyRepairProgressIsEffectiveAsOneWithoutGoingBelowZero() {
        assertEquals(1, PickaxeMasteryMath.effectiveLevel(10, 1));
        assertEquals(1, PickaxeMasteryMath.effectiveLevel(1, 1));
        assertEquals(0, PickaxeMasteryMath.effectiveLevel(0, 1));
        assertEquals(0, PickaxeMasteryMath.effectiveLevel(-2, 1));
    }

    @Test
    void bundledRepairConfigShowsSingleLevelAndExistingFirstPurchaseCost() throws IOException {
        YamlConfiguration config;
        try (InputStream input = getClass().getResourceAsStream("/mastery/pickaxes.yml")) {
            assertTrue(input != null, "bundled pickaxe config should exist");
            config = YamlConfiguration.loadConfiguration(
                    new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8));
        }

        assertEquals(1, config.getInt("items.repair.max-level"));
        assertEquals(200.0, config.getDouble("items.repair.base-mineral-cost"), 0.0);
        assertEquals(150.0, config.getDouble("items.repair.base-vegetal-cost"), 0.0);
        assertTrue(config.getString("items.repair.display-name").contains("%level%/%max%"));
        assertTrue(config.getString("menu.active-line").contains("%level%"));
        assertTrue(config.getString("menu.active-line").contains("%max%"));
    }
}
