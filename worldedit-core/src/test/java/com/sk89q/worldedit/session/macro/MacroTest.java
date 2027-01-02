/*
 * WorldEdit, a Minecraft world manipulation toolkit
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldEdit team and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.sk89q.worldedit.session.macro;

import com.sk89q.worldedit.BaseWorldEditTest;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.event.platform.CommandEvent;
import com.sk89q.worldedit.extension.platform.CommandOutcome;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.util.Location;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MacroTest extends BaseWorldEditTest {

    private Vector3 position = Vector3.at(100.5, 64, 200.5);

    private Player player() {
        Player player = mock(Player.class);
        when(player.getLocation()).thenAnswer(ignored -> new Location(mock(Extent.class), position));
        when(player.trySetPosition(any(Vector3.class), anyFloat(), anyFloat())).thenAnswer(call -> {
            position = call.getArgument(0);
            return true;
        });
        return player;
    }

    private static EditSession edit(LocalSession session) {
        EditSession edit = mock(EditSession.class);
        when(edit.size()).thenReturn(1);
        session.remember(edit);
        return edit;
    }

    @Test
    void storeKeepsMacrosPerPlayer(@TempDir Path folder) throws Exception {
        MacroStore store = new MacroStore(folder);
        UUID one = new UUID(0, 1);
        UUID two = new UUID(0, 2);
        List<String> commands = List.of("//pos1 ~0,~0,~0", "//set 50%stone,dirt", "//text stone \"a b\"");
        store.save(one, "House_1", commands);
        assertEquals(commands, store.load(one, "house_1"));
        assertNull(store.load(two, "house_1"));
        assertEquals(List.of("house_1"), store.list(one));
        assertEquals(List.of(), store.list(two));
        Files.writeString(folder.resolve(one.toString()).resolve("hand.txt"), "# note\n\n  /set stone \n//walls dirt");
        assertEquals(List.of("/set stone", "//walls dirt"), store.load(one, "hand"));
        assertTrue(store.delete(one, "house_1"));
        assertFalse(store.delete(one, "house_1"));
        for (String bad : List.of("", "../x", "a b", "a/b", "con", "x".repeat(33))) {
            assertThrows(IllegalArgumentException.class, () -> store.save(one, bad, commands), bad);
        }
    }

    @Test
    void positionsAreRelative() {
        BlockVector3 base = BlockVector3.at(10, 64, -5);
        assertEquals("//pos1 11,64,-10", MacroPositions.resolve("//pos1 ~1,~0,~-5", base));
        assertEquals("//pos 10,64,-5 12,65,-5", MacroPositions.resolve("//pos ~,~,~ ~2,~1,~", base));
        assertEquals("//set a~1,~2,~3", MacroPositions.resolve("//set a~1,~2,~3", base));
        assertEquals("//pos2 ~4,~1,~-4", MacroPositions.shift("//pos2 ~1,~0,~-5", BlockVector3.at(3, 1, 1)));
    }

    @Test
    void recordsWhatWorkedAndStayed() {
        LocalSession session = new LocalSession();
        Player player = player();
        when(player.getBlockTrace(anyInt())).thenReturn(new Location(mock(Extent.class), 110, 70, 190));
        MacroRecording recording = new MacroRecording("test", BlockVector3.at(100, 64, 200));
        recording.onCommand(player, session, "//macro record test", false, null);
        position = Vector3.at(103.2, 65, 199.9);
        recording.onCommand(player, session, "//pos1", false, null);
        recording.onCommand(player, session, "//hpos2", true, null);
        recording.onCommand(player, session, "//pos2 1,2,3", false, null);
        position = Vector3.at(100.5, 90, 200.5);
        recording.onCommand(player, session, "//set nonsense", true, null);
        recording.onCommand(player, session, "//set stone", false, edit(session));
        recording.onCommand(player, session, "//walls dirt", false, edit(session));
        assertFalse(recording.hasMoved());

        session.undo(null, player);
        recording.onCommand(player, session, "//undo", false, null);
        List<String> expected = new ArrayList<>(List.of("//pos1 ~3,~1,~-1", "//pos2 ~10,~6,~-10", "//pos2 1,2,3",
            "//set stone"));
        assertEquals(expected, recording.getCommands());

        session.redo(null, player);
        recording.onCommand(player, session, "//redo", false, null);
        assertEquals("//walls dirt", recording.getCommands().getLast());

        // an undone edit stays out, even after a new edit has pushed it out of the history
        session.undo(null, player);
        recording.onCommand(player, session, "//undo", false, null);
        position = Vector3.at(130, 64, 200);
        recording.onCommand(player, session, "//faces sand", false, edit(session));
        expected.add("//faces sand");
        assertEquals(expected, recording.getCommands());
        assertTrue(recording.hasMoved());
    }

    private static MacroPlayer macroPlayer(Player player, LocalSession session, List<String> lines,
                                           Function<String, CommandOutcome> result) {
        return new MacroPlayer((CommandEvent event) -> {
            lines.add(event.getArguments());
            return result.apply(event.getArguments());
        }, player, session);
    }

    private static CommandOutcome worked() {
        return new CommandOutcome(false, null, List.of());
    }

    @Test
    void playsFromOneSpot() {
        LocalSession session = new LocalSession();
        List<String> lines = new ArrayList<>();
        List<Vector3> from = new ArrayList<>();
        MacroPlayer macroPlayer = macroPlayer(player(), session, lines, line -> {
            from.add(position);
            // building lifts the player, and //pos1 complains if the position is already set
            position = position.add(0, 20, 0);
            return new CommandOutcome(line.startsWith("//pos1"), null, List.of());
        });
        assertTrue(macroPlayer.play("test", List.of("//pos1 ~1,~0,~0", "//up 20", "//pos2 ~0,~0,~0"), 2));
        assertEquals(List.of("//pos1 101,64,200", "//up 20", "//pos2 100,84,200", "//pos1 101,84,200", "//up 20",
            "//pos2 100,104,200"), lines);
        assertEquals(64, from.get(1).y());
        assertFalse(session.isPlayingMacro());
    }

    @Test
    void stopsWhenSomethingGoesWrong() {
        LocalSession session = new LocalSession();
        List<String> commands = List.of("//one", "//two", "//three");
        List<CommandOutcome> problems = new ArrayList<>();
        problems.add(null);
        problems.add(new CommandOutcome(true, null, List.of()));
        problems.add(new CommandOutcome(false, null, List.of(CompletableFuture.completedFuture(false))));
        problems.add(new CommandOutcome(false, null,
            List.of(CompletableFuture.failedFuture(new IllegalStateException()))));
        for (CommandOutcome problem : problems) {
            List<String> lines = new ArrayList<>();
            assertFalse(macroPlayer(player(), session, lines, line -> line.equals("//two") ? problem : worked())
                .play("test", commands, 3));
            assertEquals(List.of("//one", "//two"), lines);
        }
        List<String> lines = new ArrayList<>();
        assertFalse(macroPlayer(player(), session, lines, ignored -> worked())
            .play("test", List.of("//one", "//macro play test"), 1));
        assertEquals(List.of("//one"), lines);
        session.setPlayingMacro(true);
        assertFalse(macroPlayer(player(), session, lines, ignored -> worked()).play("test", commands, 1));
    }

    @Test
    void waitsForBackgroundWork() {
        CompletableFuture<Boolean> load = new CompletableFuture<>();
        LocalSession session = new LocalSession();
        List<String> lines = new ArrayList<>();
        boolean[] loadedFirst = new boolean[1];
        MacroPlayer macroPlayer = macroPlayer(player(), session, lines, line -> {
            if (line.equals("//schem load x")) {
                Thread.ofVirtual().start(() -> load.complete(true));
                return new CommandOutcome(false, null, List.of(load));
            }
            loadedFirst[0] = load.isDone();
            return worked();
        });
        assertTrue(macroPlayer.play("test", List.of("//schem load x", "//paste"), 1));
        assertTrue(loadedFirst[0]);
    }

    @Test
    void playingWhileRecordingCopiesTheCommands() {
        LocalSession session = new LocalSession();
        MacroRecording recording = new MacroRecording("outer", BlockVector3.at(90, 64, 200));
        session.setMacroRecording(recording);
        Player player = player();
        assertTrue(macroPlayer(player, session, new ArrayList<>(), line -> {
            recording.onCommand(player, session, line, false, null);
            return worked();
        }).play("inner", List.of("//pos1 ~1,~0,~0", "//set stone"), 1));
        assertEquals(List.of("//pos1 ~11,~0,~0", "//set stone"), recording.getCommands());
    }
}
