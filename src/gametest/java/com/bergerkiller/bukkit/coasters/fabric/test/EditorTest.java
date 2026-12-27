package com.bergerkiller.bukkit.coasters.fabric.test;

import java.util.List;

import com.bergerkiller.bukkit.coasters.editor.PlayerEditMode;
import com.bergerkiller.bukkit.coasters.editor.PlayerEditState;
import com.bergerkiller.bukkit.coasters.editor.PlayerEditTool;
import com.bergerkiller.bukkit.coasters.editor.TCCoastersDisplay;
import com.bergerkiller.bukkit.coasters.tracks.TrackCoaster;
import com.bergerkiller.bukkit.coasters.tracks.TrackNode;
import com.bergerkiller.bukkit.common.map.MapDisplay;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.bukkit.util.Vector;

/** Editing of tracks by a player, using the packets that the client sends */
public class EditorTest {
    private static final double[][] LINE = { {2.5, 4.5, 2.5}, {5.5, 4.5, 2.5} };

    private static TestPlayer join(GameTestHelper helper, String name) {
        Errors.track();
        TestPlayer player = new TestPlayer(helper, name, 4, 3, 5.5);
        player.handle.getAbilities().flying = true;
        helper.getLevel().getServer().getPlayerList().op(player.handle.nameAndId());
        return player;
    }

    private static void command(TestPlayer player, String command) {
        player.handle.level().getServer().getCommands().performPrefixedCommand(player.handle.createCommandSourceStack(), command);
    }

    private static void finish(GameTestHelper helper, TestPlayer player) {
        helper.getLevel().getServer().getPlayerList().deop(player.handle.nameAndId());
        player.close();
        Coasters.clean(helper);
        Errors.assertNone(helper);
        helper.succeed();
    }

    private static Vec3 vec(Vector v) {
        return new Vec3(v.getX(), v.getY(), v.getZ());
    }

    private static void sneak(TestPlayer player, boolean sneaking) {
        player.send(new ServerboundPlayerInputPacket(new Input(false, false, false, false, false, sneaking, false)));
    }

    @GameTest(maxTicks = 100)
    public void nodesAreSelectedByClicking(GameTestHelper helper) {
        TestPlayer player = join(helper, "selector");
        TrackCoaster coaster = Coasters.create(helper, "select", LINE);
        PlayerEditState state = Coasters.plugin().getEditState(player.bukkit());
        TrackNode a = coaster.getNodes().get(0);
        TrackNode b = coaster.getNodes().get(1);
        command(player, "tcc give");
        state.setMode(PlayerEditMode.POSITION);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(Coasters.plugin().getHeldTool(player.bukkit()) == PlayerEditTool.MAP, "The player must hold the editor, has " + player.handle.getMainHandItem());
            // The client clicks on one of the entities that show the track
            var ids = player.packets(ClientboundAddEntityPacket.class).stream().map(ClientboundAddEntityPacket::getId)
                    .filter(id -> Coasters.world(helper).getParticles().isParticle(player.bukkit(), id)).toList();
            helper.assertTrue(!ids.isEmpty(), "The player must see the track");
            player.lookAt(vec(a.getPosition()));
            player.send(new ServerboundAttackPacket(ids.getFirst()));
        });
        helper.runAfterDelay(21, () -> helper.assertTrue(state.getEditedNodes().equals(java.util.Set.of(a)), "The first node must be selected, is " + state.getEditedNodes()));
        helper.runAfterDelay(28, () -> sneak(player, true));
        helper.runAfterDelay(30, () -> {
            // Adds to the selection when sneaking. Not clicking on an entity this time.
            helper.assertTrue(state.isSneaking(), "The player must be sneaking");
            player.lookAt(vec(b.getPosition()));
            TestPlayer.waitBetweenClicks();
            player.send(ServerboundPunchPacket.INSTANCE);
            sneak(player, false);
        });
        helper.runAfterDelay(40, () -> {
            // Above the area of the test, which is surrounded by blocks
            player.handle.snapTo(player.handle.getX(), player.handle.getY() + 20.0, player.handle.getZ());
            player.lookAt(player.handle.getEyePosition().add(0, 10, 0));
            TestPlayer.waitBetweenClicks();
            player.send(ServerboundPunchPacket.INSTANCE);
        });
        helper.runAfterDelay(42, () -> {
            helper.assertTrue(!state.hasEditedNodes(), "Nothing must be selected");
            finish(helper, player);
        });
    }

    @GameTest(maxTicks = 100)
    public void trackIsBuiltByClicking(GameTestHelper helper) {
        TestPlayer player = join(helper, "builder");
        PlayerEditState state = Coasters.plugin().getEditState(player.bukkit());
        command(player, "tcc give");
        state.setMode(PlayerEditMode.BUILDER);
        helper.runAfterDelay(10, () -> {
            player.handle.setXRot(-20.0f);
            player.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1, 0.0f, -20.0f));
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(state.getEditedNodes().size() == 1, "A node must be built, selected are " + state.getEditedNodes());
            player.handle.snapTo(player.handle.getX() - 3.0, player.handle.getY(), player.handle.getZ());
            player.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 2, 0.0f, -20.0f));
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(state.getEditedNodes().size() == 1, "The new node must be selected, selected are " + state.getEditedNodes());
            TrackNode node = state.getEditedNodes().iterator().next();
            helper.assertTrue(node.getConnections().size() == 1 && node.getCoaster().getNodes().size() == 2, "The nodes must be connected");
            TrackCoaster coaster = node.getCoaster();
            command(player, "tcc undo");
            helper.assertTrue(coaster.getNodes().size() == 1, "The last node must be removed by undo");
            finish(helper, player);
        });
    }

    @GameTest(maxTicks = 100)
    public void nodeIsDragged(GameTestHelper helper) {
        TestPlayer player = join(helper, "dragger");
        TrackCoaster coaster = Coasters.create(helper, "drag", LINE);
        PlayerEditState state = Coasters.plugin().getEditState(player.bukkit());
        TrackNode node = coaster.getNodes().get(0);
        Vector start = node.getPosition().clone();
        command(player, "tcc give --stick");
        state.setMode(PlayerEditMode.POSITION);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(Coasters.plugin().getHeldTool(player.bukkit()) == PlayerEditTool.STICK, "The player must hold the stick");
            state.selectNode(node);
            player.lookAt(vec(start));
        });
        for (int i = 0; i < 24; i++) {
            int step = i;
            helper.runAfterDelay(10 + i, () -> {
                if (step == 12) {
                    player.lookAt(vec(start).add(0, 1.5, 0));
                }
                if (step % 4 == 0) {
                    player.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, step, player.handle.getYRot(), player.handle.getXRot()));
                }
            });
        }
        helper.runAfterDelay(50, () -> {
            Vector moved = state.getEditedNodes().iterator().next().getPosition().clone().subtract(start);
            helper.assertTrue(moved.getY() > 0.7, "The node must be moved up, moved " + moved);
            finish(helper, player);
        });
    }

    @GameTest(maxTicks = 100)
    public void signIsPlacedOnTrack(GameTestHelper helper) {
        TestPlayer player = join(helper, "signer");
        TrackCoaster coaster = Coasters.create(helper, "placesign", LINE);
        TrackNode node = coaster.getNodes().get(0);
        player.handle.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_SIGN));
        Coasters.plugin().getEditState(player.bukkit()).setMode(PlayerEditMode.POSITION);
        helper.runAfterDelay(10, () -> {
            player.lookAt(vec(node.getPosition()));
            player.packets().clear();
            player.send(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1, player.handle.getYRot(), player.handle.getXRot()));
        });
        helper.runAfterDelay(12, () -> {
            var opened = player.packets(ClientboundOpenSignEditorPacket.class);
            helper.assertTrue(opened.size() == 1, "The player must be able to type text");
            player.send(new ServerboundSignUpdatePacket(opened.getFirst().pos(), List.of("[train]", "station", "", "launch"), net.minecraft.world.level.block.entity.SignTextSlot.FRONT));
        });
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(node.getSigns().length == 1 && node.getSigns()[0].getLines()[1].equals("station"), "A sign must be added");
            finish(helper, player);
        });
    }

    @GameTest(maxTicks = 200)
    public void editorMapShowsAllMenus(GameTestHelper helper) {
        TestPlayer player = join(helper, "menus");
        Coasters.create(helper, "menus", LINE);
        command(player, "tcc give");
        PlayerEditState state = Coasters.plugin().getEditState(player.bukkit());
        int ticks = 10;
        for (PlayerEditMode mode : PlayerEditMode.values()) {
            helper.runAfterDelay(ticks, () -> {
                state.setMode(mode);
                var displays = List.copyOf(MapDisplay.getAllDisplays(TCCoastersDisplay.class));
                helper.assertTrue(!displays.isEmpty(), "The map must be shown");
                displays.forEach(MapDisplay::restartDisplay);
                player.packets().clear();
            });
            ticks += 10;
            helper.runAfterDelay(ticks - 1, () -> helper.assertTrue(!player.packets(ClientboundMapItemDataPacket.class).isEmpty(),
                    "The menu of " + mode + " must be sent"));
        }
        helper.runAfterDelay(ticks + 5, () -> finish(helper, player));
    }
}
