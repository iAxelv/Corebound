package com.corebound.thecore.home;

import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.World;

/** Immutable snapshot of a player home position, safe to persist without a loaded world. */
public record HomeLocation(String worldName, double x, double y, double z, float yaw, float pitch) {
    public HomeLocation {
        if (worldName == null || worldName.isBlank()) {
            throw new IllegalArgumentException("worldName must not be blank");
        }
    }

    public static HomeLocation fromLocation(Location location) {
        Objects.requireNonNull(location, "location");
        World world = Objects.requireNonNull(location.getWorld(), "location.world");
        return new HomeLocation(
                world.getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch());
    }

    /** Builds a fresh location for the given (already loaded) world. */
    public Location toLocation(World world) {
        Objects.requireNonNull(world, "world");
        return new Location(world, x, y, z, yaw, pitch);
    }
}
