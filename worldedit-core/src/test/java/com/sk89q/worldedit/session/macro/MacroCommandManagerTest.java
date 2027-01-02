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

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.MoreExecutors;
import com.sk89q.worldedit.BaseWorldEditTest;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.command.util.AsyncCommandBuilder;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.event.platform.CommandEvent;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extension.platform.PlatformCommandManager;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.session.SessionKey;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.world.World;
import org.enginehub.piston.CommandManager;
import org.enginehub.piston.exception.CommandException;
import org.enginehub.piston.inject.Key;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Records and plays macros with commands that run through the real command manager.
 */
class MacroCommandManagerTest extends BaseWorldEditTest {

    private final PlatformCommandManager manager =
        WorldEdit.getInstance().getPlatformManager().getPlatformCommandManager();
    private final List<String> ran = new ArrayList<>();

    private void command(String name, BiConsumer<Actor, LocalSession> action) {
        CommandManager commands = manager.getCommandManager();
        commands.register(name, builder -> {
            builder.description(TextComponent.of(name));
            builder.action(parameters -> {
                ran.add(name);
                action.accept(parameters.injectedValue(Key.of(Actor.class)).orElseThrow(),
                    parameters.injectedValue(Key.of(LocalSession.class)).orElseThrow());
                return 1;
            });
        });
    }

    private static EditSession edit() {
        EditSession edit = mock(EditSession.class);
        when(edit.size()).thenReturn(1);
        return edit;
    }

    private static Player player() {
        Player player = mock(Player.class);
        World world = mock(World.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getName()).thenReturn("tester");
        when(player.getWorld()).thenReturn(world);
        when(player.getExtent()).thenReturn(world);
        when(player.getLocation()).thenReturn(new Location(world, 0.5, 64, 0.5));
        when(player.getBlockTrace(anyInt())).thenReturn(new Location(world, 5, 64, 5));
        SessionKey key = mock(SessionKey.class);
        when(key.getUniqueId()).thenReturn(id);
        when(key.isActive()).thenReturn(true);
        when(player.getSessionKey()).thenReturn(key);
        when(MOCKED_PLATFORM.matchPlayer(player)).thenReturn(player);
        return player;
    }

    @Test
    void outcomesRecordingAndPlayback() {
        var executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
        try {
            command("/mtbuild", (actor, session) -> session.remember(edit()));
            command("/mtundo", (actor, session) -> session.undo(null, (Player) actor));
            command("/mterror", (actor, session) -> actor.printError(TextComponent.of("no")));
            command("/mtbroken", (actor, session) -> {
                throw new IllegalStateException("broken on purpose");
            });
            command("/mtsave", (actor, session) -> AsyncCommandBuilder.wrap(() -> null, actor)
                .buildAndExecNoReturnValue(executor));
            command("/mtload", (actor, session) -> AsyncCommandBuilder.wrap(() -> {
                throw new CommandException(TextComponent.of("no such file"), ImmutableList.of());
            }, actor).buildAndExecNoReturnValue(executor));

            Player player = player();
            LocalSession session = WorldEdit.getInstance().getSessionManager().get(player);
            assertNull(manager.runCommand(new CommandEvent(player, "//nosuchcommand")));
            assertTrue(manager.runCommand(new CommandEvent(player, "//mterror")).failed());
            assertTrue(manager.runCommand(new CommandEvent(player, "//mtbroken")).failed());

            MacroRecording recording = new MacroRecording("test", BlockVector3.at(0, 64, 0));
            session.setMacroRecording(recording);
            for (String line : List.of("//mtbuild", "//mterror", "//mtbroken", "//mtsave", "//mtbuild", "//mtundo",
                "//mtbuild")) {
                manager.handleCommand(new CommandEvent(player, line));
            }
            session.setMacroRecording(null);
            // the second build was undone; this stand-in for //undo has another name, so it is kept
            List<String> commands = recording.getCommands();
            assertEquals(List.of("//mtbuild", "//mtsave", "//mtundo", "//mtbuild"), commands);

            ran.clear();
            MacroPlayer macroPlayer = new MacroPlayer(player, session);
            assertTrue(macroPlayer.play("test", List.of("//mtbuild", "//mtsave", "//mtbuild"), 2));
            assertEquals(List.of("/mtbuild", "/mtsave", "/mtbuild", "/mtbuild", "/mtsave", "/mtbuild"), ran);

            ran.clear();
            assertFalse(macroPlayer.play("test", List.of("//mtload", "//mtbuild"), 1));
            assertEquals(List.of("/mtload"), ran);
        } finally {
            executor.shutdownNow();
        }
    }
}
