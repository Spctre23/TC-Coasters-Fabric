package com.bergerkiller.bukkit.coasters.fabric.test;

import java.io.File;
import java.util.List;

import com.bergerkiller.bukkit.coasters.csv.TrackCSV;
import com.bergerkiller.bukkit.coasters.objects.TrackObject;
import com.bergerkiller.bukkit.coasters.objects.TrackObjectType;
import com.bergerkiller.bukkit.coasters.tracks.TrackCoaster;
import com.bergerkiller.bukkit.coasters.tracks.TrackConnection;
import com.bergerkiller.bukkit.coasters.tracks.TrackNode;
import com.bergerkiller.bukkit.coasters.tracks.TrackNodeSign;
import com.bergerkiller.bukkit.tc.controller.MinecartGroup;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;

/** Tracks, trains that use them, and what is stored on tracks */
public class CoasterTest {
    /** A track in the air with a curve and a slope */
    private static final double[][] CURVE = { {0.5, 6.5, 0.5}, {4.0, 5.5, 1.0}, {7.0, 4.5, 4.0}, {7.0, 3.5, 7.5} };
    private static final double[][] LINE = { {0.5, 3.5, 2.5}, {4.5, 3.5, 2.5}, {7.5, 3.5, 2.5} };

    @GameTest
    public void isEnabled(GameTestHelper helper) {
        helper.assertTrue(Bukkit.getPluginManager().isPluginEnabled("TCCoasters"), "TC-Coasters must be enabled");
        helper.succeed();
    }

    @GameTest(maxTicks = 100)
    public void trainFollowsTrack(GameTestHelper helper) {
        Errors.track();
        TrackCoaster coaster = Coasters.create(helper, "follow", CURVE);
        MinecartGroup[] train = {null};
        double[] progress = {0};
        helper.runAfterDelay(3, () -> train[0] = Coasters.spawn(helper, coaster, "m", 0.2));
        for (int i = 4; i <= 60; i++) {
            helper.runAfterDelay(i, () -> {
                // At the end of the track the train falls off
                if (train[0].isValid() && progress[0] < 6.0) {
                    Vector pos = Coasters.position(helper, train[0]);
                    progress[0] = pos.getZ();
                    double distance = distanceToTrack(coaster, train[0]);
                    helper.assertTrue(distance < 0.6, "The train must stay on the track, distance " + distance + " at " + pos);
                }
            });
        }
        helper.runAfterDelay(61, () -> {
            helper.assertTrue(progress[0] >= 6.0, "The train must go through the curve, z " + progress[0]);
            Coasters.clean(helper);
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    private static double distanceToTrack(TrackCoaster coaster, MinecartGroup group) {
        Vector pos = group.head().getEntity().getLocation().toVector();
        double best = Double.MAX_VALUE;
        for (TrackNode node : coaster.getNodes()) {
            for (TrackConnection connection : node.getConnections()) {
                for (double d = 0.0; d < connection.getFullDistance(); d += 0.05) {
                    best = Math.min(best, connection.findPointAtDistance(d).position.distance(pos));
                }
            }
        }
        return best;
    }

    @GameTest(maxTicks = 60)
    public void trainWithMultipleCartsStaysTogether(GameTestHelper helper) {
        Errors.track();
        TrackCoaster coaster = Coasters.create(helper, "multiple", LINE);
        MinecartGroup[] train = {null};
        double[] startX = {0};
        helper.runAfterDelay(3, () -> {
            train[0] = Coasters.spawn(helper, coaster, "mm", 0.1);
            startX[0] = Coasters.position(helper, train[0]).getX();
        });
        helper.runAfterDelay(23, () -> {
            MinecartGroup group = train[0];
            double start = startX[0];
            helper.assertTrue(group.isValid() && group.size() == 2, "The train must still have two carts");
            Vector pos = Coasters.position(helper, group);
            helper.assertTrue(Math.abs(pos.getX() - start) > 1.0, "The train must move, from " + start + " to " + pos);
            helper.assertTrue(Math.abs(pos.getY() - 3.5) < 0.6, "The train must stay at the same height, is at " + pos);
            Coasters.clean(helper);
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 80)
    public void signOnTrackIsActivated(GameTestHelper helper) {
        Errors.track();
        TrackCoaster coaster = Coasters.create(helper, "signs", LINE);
        coaster.getNodes().get(1).addSign(new TrackNodeSign(new String[] { "[+train]", "property", "addtag", "coastertag" }));
        MinecartGroup[] train = {null};
        helper.runAfterDelay(3, () -> train[0] = Coasters.spawn(helper, coaster, "m", 0.2));
        helper.runAfterDelay(28, () -> {
            var properties = train[0].getProperties();
            helper.assertTrue(properties.matchTag("coastertag"), "The sign must add the tag, has " + properties.getTags());
            Coasters.clean(helper);
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 80)
    public void unpoweredSignIsNotActivated(GameTestHelper helper) {
        Errors.track();
        TrackCoaster coaster = Coasters.create(helper, "power", LINE);
        TrackNodeSign sign = new TrackNodeSign(new String[] { "[train]", "property", "addtag", "powertag" });
        sign.addInputPowerChannel("testchannel", false, BlockFace.SELF);
        coaster.getNodes().get(1).addSign(sign);
        MinecartGroup[] train = {null};
        helper.runAfterDelay(3, () -> {
            train[0] = Coasters.spawn(helper, coaster, "m", 0.0);
            // On top of the node with the sign
            train[0].head().getActions().addActionLaunch(BlockFace.EAST, 3.5, 0.0);
        });
        helper.runAfterDelay(33, () -> {
            MinecartGroup group = train[0];
            helper.assertTrue(!group.getProperties().matchTag("powertag"), "The sign must not be active without power");
            Coasters.world(helper).getNamedPowerChannels().findIfExists("testchannel").setPowered(true);
        });
        helper.runAfterDelay(39, () -> {
            MinecartGroup group = train[0];
            helper.assertTrue(group.getProperties().matchTag("powertag"), "The sign must be active when powered, train at "
                    + Coasters.position(helper, group));
            Coasters.clean(helper);
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 40)
    public void coasterIsSavedAndLoaded(GameTestHelper helper) {
        Errors.track();
        TrackCoaster coaster = Coasters.create(helper, "Saved: 100%/a", CURVE);
        TrackNode node = coaster.getNodes().get(1);
        node.addSign(new TrackNodeSign(new String[] { "[+train]", "launch", "a \"quoted\", text", "ä" }));
        node.saveAnimationState("open");
        node.getConnections().get(0).addObject(new TrackObject(TrackCSV.getDefaultTrackObjectTypes().get(0), 1.0, false));
        helper.runAfterDelay(2, () -> {
            coaster.markChanged();
            coaster.save(false);
            File file = new File(Coasters.world(helper).getConfigFolder(false), "Saved%3A 100%25%2Fa.csv");
            helper.assertTrue(file.length() > 0, "The file must be saved: " + file + ", there are "
                    + List.of(Coasters.world(helper).getConfigFolder(false).list()));

            coaster.clear();
            helper.assertTrue(coaster.getNodes().isEmpty(), "The nodes must be removed");
            coaster.load();
            Coasters.world(helper).getTracks().updateAll();
            helper.assertTrue(coaster.getNodes().size() == CURVE.length, "The nodes must be loaded, got " + coaster.getNodes().size());
            for (double[] p : CURVE) {
                helper.assertTrue(coaster.findNodeExact(Coasters.pos(helper, p[0], p[1], p[2]), null) != null, "There must be a node at " + List.of(p[0], p[1], p[2]));
            }
            TrackNode loaded = coaster.findNodeExact(Coasters.pos(helper, CURVE[1][0], CURVE[1][1], CURVE[1][2]), null);
            helper.assertTrue(loaded.getConnections().size() == 2, "The node must be connected on both sides");
            helper.assertTrue(loaded.hasAnimationState("open"), "The animation must be loaded");
            helper.assertTrue(loaded.getSigns().length == 1 && loaded.getSigns()[0].getLines()[2].equals("a \"quoted\", text")
                    && loaded.getSigns()[0].getLines()[3].equals("ä"), "The sign must be loaded");
            helper.assertTrue(loaded.getConnections().stream().mapToInt(c -> c.getObjects().size()).sum() == 1, "The object must be loaded");
            coaster.remove();
            helper.assertTrue(!file.exists() || file.delete(), "The file must be removable");
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 80)
    public void objectsAreShown(GameTestHelper helper) {
        Errors.track();
        List<TrackObjectType<?>> types = TrackCSV.getDefaultTrackObjectTypes();
        helper.assertTrue(types.size() == 6, "There must be 6 types of objects, got " + types);
        TestPlayer player = new TestPlayer(helper, "objects", 4, 3, 6);
        TrackCoaster coaster = Coasters.create(helper, "objects", LINE);
        TrackConnection connection = coaster.getNodes().get(0).getConnections().get(0);
        double distance = 0.4;
        for (TrackObjectType<?> type : types) {
            connection.addObject(new TrackObject(type, distance, false));
            distance += 0.5;
        }
        helper.runAfterDelay(30, () -> {
            List<EntityType<?>> shown = player.packets(ClientboundAddEntityPacket.class).stream().<EntityType<?>>map(ClientboundAddEntityPacket::getType).toList();
            for (EntityType<?> type : List.<EntityType<?>>of(EntityTypes.ARMOR_STAND, EntityTypes.FALLING_BLOCK, EntityTypes.ITEM_DISPLAY, EntityTypes.BLOCK_DISPLAY)) {
                helper.assertTrue(shown.contains(type), "The player must see a " + type + ", got " + shown);
            }
            helper.assertTrue(player.packets(ClientboundBlockUpdatePacket.class).stream()
                    .anyMatch(p -> p.getBlockState().is(net.minecraft.world.level.block.Blocks.LIGHT)), "The player must see the light");
            helper.assertTrue(player.packets(net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket.class).size() > 0, "The player must see the leash");
            player.close();
            Coasters.clean(helper);
        });
        helper.runAfterDelay(34, () -> {
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    @GameTest(maxTicks = 80)
    public void animationMovesTrack(GameTestHelper helper) {
        Errors.track();
        TrackCoaster coaster = Coasters.create(helper, "animation", LINE);
        TrackNode node = coaster.getNodes().get(1);
        Vector from = node.getPosition().clone();
        Vector to = from.clone().add(new Vector(0, 2, 0));
        node.saveAnimationState("down");
        node.setPosition(to);
        node.saveAnimationState("up");
        helper.runAfterDelay(3, () -> node.playAnimation("down", 0.5));
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(node.getPosition().distance(from) < 0.01, "The node must have moved to " + from + ", is at " + node.getPosition());
            Coasters.clean(helper);
            Errors.assertNone(helper);
            helper.succeed();
        });
    }
}
