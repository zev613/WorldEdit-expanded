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

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.event.platform.CommandEvent;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extension.platform.CommandOutcome;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.util.formatting.text.TextComponent;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import javax.annotation.Nullable;

/**
 * Plays macros: runs the commands one after the other from the spot where the player stands.
 */
public final class MacroPlayer {

    /**
     * The most commands one play can run, repeats included.
     */
    public static final int MAX_COMMANDS = 1000;

    /**
     * How long to wait for a command that works in the background, such as loading a schematic.
     */
    private static final int WAIT_SECONDS = 20;

    private final Function<CommandEvent, CommandOutcome> runner;
    private final Actor actor;
    private final LocalSession session;

    /**
     * Create an instance.
     *
     * @param actor who plays the macro
     * @param session the session
     */
    public MacroPlayer(Actor actor, LocalSession session) {
        this(event -> WorldEdit.getInstance().getPlatformManager().getPlatformCommandManager().runCommand(event),
            actor, session);
    }

    MacroPlayer(Function<CommandEvent, CommandOutcome> runner, Actor actor, LocalSession session) {
        this.runner = runner;
        this.actor = actor;
        this.session = session;
    }

    /**
     * Play a macro. Stops at the first command that fails.
     *
     * @param name the macro's name
     * @param commands the commands
     * @param times how often to play it
     * @return true if all commands worked
     */
    public boolean play(String name, List<String> commands, int times) {
        if (session.isPlayingMacro()) {
            actor.printError(TextComponent.of("A macro can't play another macro."));
            return false;
        }
        MacroRecording recording = session.getMacroRecording();
        session.setPlayingMacro(true);
        if (recording != null) {
            recording.setPaused(true);
        }
        int edits = 0;
        String problem = null;
        try {
            Player player = actor instanceof Player p ? p : null;
            Location home = player == null ? null : player.getLocation();
            loop:
            for (int i = 0; i < times; i++) {
                for (int j = 0; j < commands.size(); j++) {
                    String command = commands.get(j);
                    if (home != null) {
                        returnTo(player, home);
                    }
                    BlockVector3 base = home == null ? null : home.toVector().toBlockPoint();
                    Result result = run(command, base);
                    if (result.edit() != null) {
                        edits++;
                    }
                    if (recording != null && result.problem() == null) {
                        recording.add(recorded(command, base, recording.getOrigin()), result.edit());
                    }
                    if (result.problem() != null) {
                        problem = "'" + name + "' stopped at command " + (j + 1) + " of " + commands.size() + ", "
                            + command + ": " + result.problem();
                        break loop;
                    }
                    if (player != null && MacroPositions.isMovementCommand(MacroPositions.commandName(command))) {
                        home = player.getLocation();
                    }
                }
            }
            if (player != null) {
                player.findFreePosition();
            }
        } finally {
            session.setPlayingMacro(false);
            if (recording != null) {
                recording.setPaused(false);
                recording.updateUndone(session);
            }
        }
        String undo = edits == 0 ? "" : " Use //undo" + (edits == 1 ? "" : " " + edits) + " to take it back.";
        if (problem != null) {
            actor.printError(TextComponent.of(problem + undo));
            return false;
        }
        actor.printInfo(TextComponent.of("Played '" + name + "'" + (times == 1 ? "" : " " + times + " times") + " ("
            + commands.size() + (commands.size() == 1 ? " command)." : " commands).") + undo));
        return true;
    }

    /**
     * What happened to one command.
     *
     * @param edit the edit it added to the history, if any
     * @param problem what went wrong, or {@code null}
     */
    private record Result(@Nullable EditSession edit, @Nullable String problem) {
    }

    private Result run(String command, @Nullable BlockVector3 base) {
        String name = MacroPositions.commandName(command);
        if (name.equals("macro") || name.equals("macros")) {
            return new Result(null, "a macro can't play another macro.");
        }
        String line = command;
        if (MacroPositions.hasRelative(command)) {
            if (base == null) {
                return new Result(null, "only a player can play a macro with ~ positions.");
            }
            line = MacroPositions.resolve(command, base);
        }
        CommandOutcome outcome = runner.apply(new CommandEvent(actor, line));
        if (outcome == null) {
            return new Result(null, "that isn't a WorldEdit command.");
        }
        // setting a position that is already set counts as an error
        if (outcome.failed() && !MacroPositions.isPositionCommand(name)) {
            return new Result(outcome.edit(), "see the message above.");
        }
        return new Result(outcome.edit(), await(outcome.tasks()));
    }

    private static @Nullable String await(List<Future<Boolean>> tasks) {
        for (Future<Boolean> task : tasks) {
            try {
                if (!task.get(WAIT_SECONDS, TimeUnit.SECONDS)) {
                    return "see the message above.";
                }
            } catch (TimeoutException ignored) {
                return "it took longer than " + WAIT_SECONDS + " seconds.";
            } catch (ExecutionException ignored) {
                return "it failed.";
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return "it was interrupted.";
            }
        }
        return null;
    }

    /**
     * Builds lift the player on top of them; go back so the next command starts from the same spot.
     */
    private static void returnTo(Player player, Location home) {
        if (!player.getLocation().toVector().toBlockPoint().equals(home.toVector().toBlockPoint())) {
            player.trySetPosition(home.toVector(), home.getPitch(), home.getYaw());
        }
    }

    private static String recorded(String command, @Nullable BlockVector3 base, @Nullable BlockVector3 origin) {
        return base == null || origin == null ? command : MacroPositions.shift(command, base.subtract(origin));
    }
}
