package com.bergerkiller.bukkit.coasters.fabric.test;

import java.util.ArrayList;
import java.util.List;

import com.bergerkiller.bukkit.coasters.TCCoasters;
import com.bergerkiller.bukkit.coasters.tracks.TrackCoaster;
import com.bergerkiller.bukkit.coasters.tracks.TrackNode;
import com.bergerkiller.bukkit.coasters.tracks.TrackWorld;
import com.bergerkiller.bukkit.coasters.world.CoasterWorld;
import com.bergerkiller.bukkit.tc.TrainCarts;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import com.bergerkiller.bukkit.tc.controller.MinecartGroupStore;
import com.bergerkiller.bukkit.tc.controller.spawnable.SpawnableGroup;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** Creates coasters and trains that use them */
final class Coasters {
    private Coasters() {
    }

    static TCCoasters plugin() {
        return JavaPlugin.getPlugin(TCCoasters.class);
    }

    static CoasterWorld world(GameTestHelper helper) {
        return plugin().getCoasterWorld(CraftWorld.of(helper.getLevel()));
    }

    static Vector pos(GameTestHelper helper, double x, double y, double z) {
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        return new Vector(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
    }

    /** Creates a coaster with nodes that are connected in a line */
    static TrackCoaster create(GameTestHelper helper, String name, double[][] positions) {
        TrackWorld tracks = world(helper).getTracks();
        TrackCoaster coaster = tracks.createNewEmpty(name);
        TrackNode previous = null;
        for (double[] p : positions) {
            TrackNode node = coaster.createNewNode(pos(helper, p[0], p[1], p[2]), new Vector(0, 1, 0));
            if (previous != null) {
                tracks.connect(previous, node);
            }
            previous = node;
        }
        return coaster;
    }

    /** Spawns a train that moves from the first node to the second */
    static MinecartGroup spawn(GameTestHelper helper, TrackCoaster coaster, String types, double speed) {
        List<TrackNode> nodes = coaster.getNodes();
        Vector direction = nodes.get(1).getPosition().clone().subtract(nodes.get(0).getPosition()).normalize();
        SpawnableGroup spawnable = SpawnableGroup.parse(TrainCarts.plugin, types);
        var start = nodes.get(0).getPosition().clone().add(direction.clone().multiply(0.5)).toLocation(CraftWorld.of(helper.getLevel()));
        var locations = spawnable.findSpawnLocations(start, direction, SpawnableGroup.SpawnMode.DEFAULT);
        helper.assertTrue(locations != null, "There must be space for the train");
        MinecartGroup group = MinecartGroupStore.spawn(spawnable, locations, speed);
        helper.assertTrue(group != null, "The train must be spawned");
        return group;
    }

    /** Position of the train inside the test area */
    static Vector position(GameTestHelper helper, MinecartGroup group) {
        return group.head().getEntity().getLocation().toVector().subtract(pos(helper, 0, 0, 0));
    }

    /** Whether a position is in (or close to) the area of the test, but not in the area of another test */
    private static boolean isInside(GameTestHelper helper, Vector position) {
        Vector offset = position.clone().subtract(pos(helper, 0, 0, 0));
        return offset.getX() > -3.0 && offset.getX() < 11.0 && offset.getZ() > -3.0 && offset.getZ() < 11.0;
    }

    static boolean isInside(GameTestHelper helper, TrackCoaster coaster) {
        return coaster.getNodes().stream().anyMatch(n -> isInside(helper, n.getPosition()));
    }

    /** Removes everything a test made */
    static void clean(GameTestHelper helper) {
        for (MinecartGroup group : new ArrayList<>(MinecartGroupStore.getGroups())) {
            if (group.isEmpty() || isInside(helper, group.head().getEntity().getLocation().toVector())) {
                group.destroy();
            }
        }
        for (TrackCoaster coaster : new ArrayList<>(world(helper).getTracks().getCoasters())) {
            if (isInside(helper, coaster)) {
                coaster.remove();
            }
        }
    }
}
