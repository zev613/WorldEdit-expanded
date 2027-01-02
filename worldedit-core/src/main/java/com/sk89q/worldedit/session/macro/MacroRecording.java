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
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.Location;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/**
 * A macro that is being recorded. Commands that fail are left out, and so are edits that are undone again.
 */
public final class MacroRecording {

    private static final int TARGET_RANGE = 300;

    private final String name;
    private final @Nullable BlockVector3 origin;
    private final List<Step> steps = new ArrayList<>();
    private boolean moved;
    private boolean paused;
    private boolean full;

    private static final class Step {
        private final String command;
        private final @Nullable EditSession edit;
        private boolean undone;

        private Step(String command, @Nullable EditSession edit) {
            this.command = command;
            this.edit = edit;
        }
    }

    /**
     * Start recording.
     *
     * @param name the macro's name
     * @param origin where the player stands, if it is a player
     */
    public MacroRecording(String name, @Nullable BlockVector3 origin) {
        this.name = name;
        this.origin = origin;
    }

    public String getName() {
        return name;
    }

    public @Nullable BlockVector3 getOrigin() {
        return origin;
    }

    /**
     * Whether a command was run away from the spot where the recording started. Macros are played from one spot,
     * so it will not do the same there.
     *
     * @return true if so
     */
    public boolean hasMoved() {
        return moved;
    }

    /**
     * Whether commands were left out because the macro was too long.
     *
     * @return true if so
     */
    public boolean isFull() {
        return full;
    }

    /**
     * Stop or go on taking in the commands that are run, while a macro is being played.
     *
     * @param paused whether to ignore commands
     */
    void setPaused(boolean paused) {
        this.paused = paused;
    }

    /**
     * Take in a command that was run.
     *
     * @param actor who ran it
     * @param session the session
     * @param line the command line
     * @param failed whether it failed
     * @param edit the edit it added to the history, if any
     */
    public void onCommand(Actor actor, LocalSession session, String line, boolean failed, @Nullable EditSession edit) {
        if (paused) {
            return;
        }
        String command = MacroPositions.commandName(line);
        boolean position = MacroPositions.isPositionCommand(command);
        // setting a position that is already set counts as an error, but the macro still needs it
        if (!isIgnored(command, edit) && (position || !failed)) {
            if (position) {
                line = relative(actor, command, line);
            } else if (origin != null && !MacroPositions.isMovementCommand(command)
                && actor instanceof Player player && !isNear(player.getLocation().toVector().toBlockPoint())) {
                moved = true;
            }
            add(line, edit);
        }
        updateUndone(session);
    }

    /**
     * Add a command as it is.
     *
     * @param line the command line
     * @param edit the edit it made, if any
     */
    void add(String line, @Nullable EditSession edit) {
        if (steps.size() >= MacroStore.MAX_COMMANDS) {
            full = true;
            return;
        }
        steps.add(new Step(line, edit));
    }

    private boolean isNear(BlockVector3 position) {
        // builds lift the player up, so only look at sideways movement
        return Math.abs(position.x() - origin.x()) <= 1 && Math.abs(position.z() - origin.z()) <= 1;
    }

    /**
     * Undoing is handled by leaving the undone edits out. An undo with a mask makes its own changes.
     */
    private static boolean isIgnored(String command, @Nullable EditSession edit) {
        return switch (command) {
            case "macro", "macros", "jobs", "help", "clearhistory", "history", "edits" -> true;
            case "undo", "redo" -> edit == null;
            default -> false;
        };
    }

    private String relative(Actor actor, String command, String line) {
        if (origin == null || !(actor instanceof Player player)) {
            return line;
        }
        boolean aimed = command.startsWith("h");
        if (!aimed && line.trim().contains(" ")) {
            // typed coordinates stay as they are
            return line;
        }
        Location target = aimed ? player.getBlockTrace(TARGET_RANGE) : player.getLocation();
        if (target == null) {
            return line;
        }
        String offset = MacroPositions.format(target.toVector().toBlockPoint().subtract(origin));
        return "//" + (aimed ? command.substring(1) : command) + " " + offset
            + (command.equals("pos") ? " " + offset : "");
    }

    /**
     * Keep track of which edits are undone. The history forgets edits, so this has to be done after each command.
     *
     * @param session the session
     */
    void updateUndone(LocalSession session) {
        List<EditSession> history = session.getHistoryEntries();
        for (Step step : steps) {
            int index = step.edit == null ? -1 : history.indexOf(step.edit);
            if (index >= 0) {
                step.undone = index >= session.getHistoryPosition();
            }
        }
    }

    /**
     * The commands recorded so far, without those that were undone.
     *
     * @return the commands
     */
    public List<String> getCommands() {
        return steps.stream().filter(step -> !step.undone).map(step -> step.command).toList();
    }
}
