package com.bergerkiller.bukkit.coasters.fabric.test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.bergerkiller.bukkit.coasters.editor.PlayerEditState;
import com.bergerkiller.bukkit.coasters.tracks.TrackCoaster;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;

/** Runs (nearly) all commands, except those that upload data */
public class CommandTest {
    private static final double[][] TRACK = { {1.5, 3.5, 2.5}, {4.5, 4.5, 2.5}, {6.5, 3.5, 4.5} };
    private static final Pattern REFUSED = Pattern.compile("No more|No track|No nodes|locked!|Invalid|No signs|does not exist|have no|more than one|Not looking|Failed|empty|could not|cannot|Unknown", Pattern.CASE_INSENSITIVE);

    // Some of these change coasters of other tests, so they are not run together
    @GameTest(maxTicks = 800, environment = "tccoasters-gametest:commands")
    public void commands(GameTestHelper helper) throws Exception {
        Errors.track();
        TestPlayer player = new TestPlayer(helper, "commander", 4, 3, 5.5);
        player.handle.getAbilities().flying = true;
        var server = helper.getLevel().getServer();
        server.getPlayerList().op(player.handle.nameAndId());
        PlayerEditState state = Coasters.plugin().getEditState(player.bukkit());
       Coasters.create(helper, "commands", TRACK);
        File importFile = new File(Coasters.plugin().getDataFolder(), "import/imported.csv");
        Files.writeString(importFile.toPath(), "\"ROOT\",\"1\",\"2\",\"3\",\"0\",\"1\",\"0\"\r\n\"NODE\",\"4\",\"2\",\"3\",\"0\",\"1\",\"0\"\r\n");
        // Commands that upload data must not reach an actual server
        Coasters.plugin().getHastebin().setServer("http://localhost:1");
        // Those with a ! in front are expected to be refused, those with a ? reply too late to check
        String[] commands = """
                tcc; tcc version; tcc smoothness; tcc smoothness 5000; tcc smoothness 10000; tcc glow; tcc glow false; tcc glow true; tcc save; tcc info; tcc give; tcc give --stick
                tcc create; tcc undo; tcc redo; tcc undo 1; tcc redo all; !tcc redo 1; tcc undo since 1000; !tcc deselect; SELECT; tcc info
                tcc position x; tcc position x add 0.5; tcc position x subtract 0.5; tcc position y align 0.5; tcc undo; tcc position y average; tcc undo; tcc position y rotate 10; tcc undo; tcc pos z add 0.1; tcc undo
                tcc orientation; tcc ori set 0 1 0; tcc ori roll 20; tcc ori flip; tcc ori invert; tcc undo 3
                tcc rail; tcc rail set y 5; tcc rail move y 1; tcc rail move; tcc rail reset; tcc straight; tcc curved; tcc shape even; tcc shape finer; tcc shape courser
                RESET; tcc animation; tcc animation add first; tcc animation add second; tcc animation select first; tcc animation play second 0.2; tcc animation play first; tcc animation remove second; tcc animation clear
                tcc sign add [train] "launch 5" 0.2; !tcc sign; tcc sign copy; tcc sign paste; tcc sign scroll; tcc sign edit [train] station; tcc sign power add chan; tcc sign power rotate; tcc sign power rotate chan; tcc sign output add out
                tcc power chan; tcc power chan on; tcc power chan off; tcc power chan toggle; tcc power chan pulse 5t; tcc sign power remove chan; tcc sign output remove out; tcc sign power clear; tcc sign output clear; tcc sign cut; tcc sign paste; tcc sign remove; tcc sign paste; tcc sign clear
                REMEMBER; tcc copy; MOVE; tcc paste; tcc info; tcc undo; SELECT; tcc info; FORGET; tcc lock; !tcc delete; !tcc position x add 1; SELECT; tcc unlock; SELECT; tcc rename; tcc rename renamed commands; tcc rename other renamed
                tcc option dragcontrol false; tcc option dragcontrol true; tcc option particleviewrange; tcc option particleviewrange 32; tcc option particleviewrange reset
                tcc debug rebuild; tcc debug path; !tcc debug rail; tcc debug player_edit_state; tcc debug visibletoeveryone true; tcc debug visibletoeveryone false
                tcc import imported.csv; ?tcc import missing.csv; ?tcc import ../../secret.csv; SELECT; tcc cut; tcc paste; tcc delete; tcc reload; tcc load; tcc help; ?tcc debug metrics
                """.trim().split("\\s*[;\\n]\\s*");
        String[] selected = {""};
        List<String> refused = new ArrayList<>();
        int ticks = 5;
        for (String line : commands) {
            boolean expectRefused = line.startsWith("!");
            boolean repliesLater = line.startsWith("?");
            String command = expectRefused || repliesLater ? line.substring(1) : line;
            helper.runAfterDelay(ticks, () -> {
                player.packets();
                player.packets().clear();
                if (command.equals("SELECT")) {
                    select(helper, state, false);
                } else if (command.equals("MOVE")) {
                    // Pasting at the exact same position gives multiple nodes at the same position, which can't be told apart
                    player.handle.snapTo(player.handle.getX() + 1.0, player.handle.getY() + 1.0, player.handle.getZ());
                } else if (command.equals("REMEMBER") || command.equals("FORGET")) {
                    selected[0] = command.equals("REMEMBER") ? "Total nodes: 3\nTotal track distance: 6.3" : "";
                } else if (command.equals("RESET")) {
                    select(helper, state, true);
                } else {
                    System.out.println("COMMAND " + command);
                    server.getCommands().performPrefixedCommand(player.handle.createCommandSourceStack(), command);
                }
            });
            ticks += 3;
            // Some replies are sent later
            helper.runAfterDelay(ticks - 1, () -> {
                String reply = String.join("\n", player.packets(ClientboundSystemChatPacket.class).stream().map(p -> p.content().getString()).toList());
                System.out.println("   > " + reply.replace("\n", "\n   > "));
                boolean isRefused = REFUSED.matcher(reply).find();
                if (command.equals("tcc import imported.csv")) {
                    helper.assertTrue(reply.contains("2 nodes imported"), "The coaster must be imported: " + reply);
                }
                if (command.equals("tcc info") && !selected[0].isEmpty()) {
                    helper.assertTrue(reply.contains(selected[0]), "The track must still be the same as before: " + reply);
                }
                if (isRefused != expectRefused && !repliesLater && !line.equals(line.toUpperCase())) {
                    refused.add(command + ": " + reply);
                }
            });
        }
        helper.runAfterDelay(ticks + 20, () -> {
            server.getPlayerList().deop(player.handle.nameAndId());
            player.close();
            Coasters.clean(helper);
            helper.assertTrue(refused.isEmpty(), "Commands must work (or not): " + refused);
            Errors.assertNone(helper);
            helper.succeed();
        });
    }

    /** Selects all nodes, optionally of a new track */
    private static void select(GameTestHelper helper, PlayerEditState state, boolean reset) {
        state.clearEditedNodes();
        if (reset) {
            Coasters.clean(helper);
            Coasters.create(helper, "commands", TRACK);
        }
        for (TrackCoaster coaster : List.copyOf(Coasters.world(helper).getTracks().getCoasters())) {
            if (Coasters.isInside(helper, coaster)) {
                coaster.getNodes().forEach(state::selectNode);
            }
        }
    }
}
