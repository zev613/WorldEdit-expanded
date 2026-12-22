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

package com.sk89q.worldedit.extension.factory.parser.mask;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.mask.BoundedHeightMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.OffsetsMask;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Parses masks that match blocks by their distance to other blocks or by their height.
 *
 * <ul>
 *     <li>{@code #above[mask][distance]}: blocks up to {@code distance} above a block matching the mask</li>
 *     <li>{@code #below[mask][distance]}: blocks up to {@code distance} below a block matching the mask</li>
 *     <li>{@code #prox[mask][distance]}: blocks up to {@code distance} above or below a block matching the mask</li>
 *     <li>{@code #prox3d[mask][distance]}: blocks within {@code distance} of a block matching the mask</li>
 *     <li>{@code #y[min][max]}: blocks between two heights, inclusive</li>
 * </ul>
 */
public class ProximityMaskParser extends InputParser<Mask> {

    private static final List<String> NAMES = List.of("#above", "#below", "#prox", "#prox3d", "#y");
    private static final int MAX_VERTICAL_DISTANCE = 256;
    private static final int MAX_3D_DISTANCE = 16;

    public ProximityMaskParser(WorldEdit worldEdit) {
        super(worldEdit);
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        String lower = input.toLowerCase(Locale.ROOT);
        return NAMES.stream().filter(name -> name.startsWith(lower)).map(name -> name + "[");
    }

    @Override
    public Mask parseFromInput(String input, ParserContext context) throws InputParseException {
        int bracket = input.indexOf('[');
        if (bracket < 0) {
            return null;
        }
        String name = input.substring(0, bracket).toLowerCase(Locale.ROOT);
        if (!NAMES.contains(name)) {
            return null;
        }
        List<String> arguments = splitArguments(input, bracket);
        if (arguments.size() != 2) {
            throw new InputParseException(TranslatableComponent.of(
                "worldedit.error.parser.proximity.arguments", TextComponent.of(name), TextComponent.of(usage(name))));
        }

        if (name.equals("#y")) {
            int min = parseInt(arguments.get(0));
            int max = parseInt(arguments.get(1));
            return new BoundedHeightMask(Math.min(min, max), Math.max(min, max));
        }

        Mask mask = worldEdit.getMaskFactory().parseFromInput(arguments.get(0), context);
        int distance = parseInt(arguments.get(1));
        int limit = name.equals("#prox3d") ? MAX_3D_DISTANCE : MAX_VERTICAL_DISTANCE;
        if (distance < 1 || distance > limit) {
            throw new InputParseException(TranslatableComponent.of(
                "worldedit.error.parser.proximity.distance", TextComponent.of(1), TextComponent.of(limit)));
        }
        return OffsetsMask.builder(mask).offsets(offsets(name, distance)).build();
    }

    /**
     * Get the offsets, relative to a tested block, at which a block matching the mask makes the test pass.
     */
    private static List<BlockVector3> offsets(String name, int distance) {
        List<BlockVector3> offsets = new ArrayList<>();
        if (name.equals("#prox3d")) {
            for (int x = -distance; x <= distance; x++) {
                for (int y = -distance; y <= distance; y++) {
                    for (int z = -distance; z <= distance; z++) {
                        if (x * x + y * y + z * z <= distance * distance) {
                            offsets.add(BlockVector3.at(x, y, z));
                        }
                    }
                }
            }
            return offsets;
        }
        if (name.equals("#prox")) {
            offsets.add(BlockVector3.ZERO);
        }
        for (int y = 1; y <= distance; y++) {
            if (!name.equals("#below")) {
                // A block is above a match when the match is beneath it.
                offsets.add(BlockVector3.at(0, -y, 0));
            }
            if (!name.equals("#above")) {
                offsets.add(BlockVector3.at(0, y, 0));
            }
        }
        return offsets;
    }

    private static String usage(String name) {
        return name.equals("#y") ? "#y[min][max]" : name + "[mask][distance]";
    }

    private static int parseInt(String text) throws InputParseException {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException _) {
            throw new InputParseException(TranslatableComponent.of(
                "worldedit.error.parser.proximity.invalid-number", TextComponent.of(text)));
        }
    }

    /**
     * Split {@code name[a][b]} into its bracketed arguments, keeping nested brackets intact.
     */
    private static List<String> splitArguments(String input, int start) throws InputParseException {
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int argumentStart = -1;
        for (int i = start; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '[') {
                if (depth++ == 0) {
                    argumentStart = i + 1;
                }
            } else if (c == ']') {
                if (--depth == 0) {
                    arguments.add(input.substring(argumentStart, i));
                } else if (depth < 0) {
                    break;
                }
            } else if (depth == 0) {
                depth = -1;
                break;
            }
        }
        if (depth != 0) {
            throw new InputParseException(TranslatableComponent.of(
                "worldedit.error.parser.hanging-lbracket", TextComponent.of(input)));
        }
        return arguments;
    }
}
