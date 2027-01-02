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

import com.sk89q.worldedit.math.BlockVector3;

import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Positions in macros that are relative to where the macro is played, written {@code ~x,~y,~z}.
 */
final class MacroPositions {

    private static final Pattern RELATIVE =
        Pattern.compile("(?<=^|\\s)~(-?\\d{0,7}),~(-?\\d{0,7}),~(-?\\d{0,7})(?=\\s|$)");

    private MacroPositions() {
    }

    /**
     * The name of a command line's command, without slashes.
     *
     * @param line the command line
     * @return the name
     */
    static String commandName(String line) {
        return line.trim().split("\\s+", 2)[0].replaceFirst("^/+", "").toLowerCase(Locale.ROOT);
    }

    /**
     * Whether a command only sets a position of the selection.
     *
     * @param name the command's name, without slashes
     * @return true if so
     */
    static boolean isPositionCommand(String name) {
        return switch (name) {
            case "pos", "pos1", "pos2", "hpos1", "hpos2" -> true;
            default -> false;
        };
    }

    /**
     * Whether a command is meant to move the player.
     *
     * @param name the command's name, without slashes
     * @return true if so
     */
    static boolean isMovementCommand(String name) {
        return switch (name) {
            case "unstuck", "!", "ascend", "asc", "descend", "desc", "ceil", "thru", "jumpto", "j", "up" -> true;
            default -> false;
        };
    }

    static String format(BlockVector3 offset) {
        return "~" + offset.x() + ",~" + offset.y() + ",~" + offset.z();
    }

    static boolean hasRelative(String line) {
        return RELATIVE.matcher(line).find();
    }

    /**
     * Turn relative positions into real ones.
     *
     * @param line the command line
     * @param base the position they are relative to
     * @return the line with coordinates
     */
    static String resolve(String line, BlockVector3 base) {
        return replace(line, offset -> {
            BlockVector3 position = base.add(offset);
            return position.x() + "," + position.y() + "," + position.z();
        });
    }

    /**
     * Shift relative positions.
     *
     * @param line the command line
     * @param shift how far to shift them
     * @return the shifted line
     */
    static String shift(String line, BlockVector3 shift) {
        return replace(line, offset -> format(offset.add(shift)));
    }

    private static String replace(String line, Function<BlockVector3, String> replacement) {
        Matcher matcher = RELATIVE.matcher(line);
        return matcher.replaceAll(match -> Matcher.quoteReplacement(replacement.apply(BlockVector3.at(
            number(match.group(1)), number(match.group(2)), number(match.group(3))))));
    }

    private static int number(String text) {
        return text.isEmpty() || text.equals("-") ? 0 : Integer.parseInt(text);
    }
}
