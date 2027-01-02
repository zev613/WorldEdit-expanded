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

package com.sk89q.worldedit.extension.factory.parser.pattern;

import com.google.common.base.CharMatcher;
import com.google.common.base.Splitter;
import com.sk89q.util.StringUtil;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.generator.image.ColourRamp;
import com.sk89q.worldedit.function.pattern.GradientPattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.world.block.BlockTypes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import javax.annotation.Nullable;

/**
 * Parser for {@code #gradient[axis][palette]} or {@code #gradient[palette]}, which blend between the listed blocks,
 * and {@code #gradient[axis][from][to]} or {@code #gradient[from][to]}, which also pick blocks for the colours between.
 */
public class GradientPatternParser extends InputParser<Pattern> {

    public GradientPatternParser(WorldEdit worldEdit) {
        super(worldEdit);
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        if (input.isEmpty() || "#".startsWith(input)) {
            return Stream.of("#gradient");
        }
        String lower = input.toLowerCase(Locale.ROOT);
        if ("#gradient".startsWith(lower) || "#grad".startsWith(lower)) {
            return Stream.of("#gradient[y][stone,cobblestone]", "#gradient[stone,cobblestone]",
                "#gradient[y][white_wool][blue_wool]", "#gradient[y][#ff8000][#400080][concrete,terracotta]");
        }
        return Stream.empty();
    }

    @Override
    public Pattern parseFromInput(String input, ParserContext context) throws InputParseException {
        String lower = input.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("#gradient[") && !lower.startsWith("#grad[")) {
            return null;
        }

        // Match #gradient[axis(,min,max)][palette], #gradient[palette] or
        // #gradient[axis(,min,max)][from][to][blocks], where the axis and blocks are optional
        List<String> groups = bracketGroups(input, input.indexOf('['));
        if (groups == null || groups.isEmpty() || groups.size() > 4) {
            throw new InputParseException(TextComponent.of(
                "Invalid gradient pattern, expected #gradient[axis,min,max][palette], #gradient[palette] or "
                    + "#gradient[axis,min,max][from][to]: " + input));
        }

        char axis = 'y';
        double minCoord = 0;
        double maxCoord = 64;
        boolean hasExplicitBounds = false;
        boolean hasSettings = groups.size() > 1 && isSettings(groups.get(0));
        List<String> colours = hasSettings ? groups.subList(1, groups.size()) : groups;

        if (hasSettings) {
            List<String> configParts = Splitter.on(',').trimResults().splitToList(groups.get(0));
            String firstPart = configParts.get(0);
            if (firstPart.equalsIgnoreCase("x") || firstPart.equalsIgnoreCase("y") || firstPart.equalsIgnoreCase("z")) {
                axis = Character.toLowerCase(firstPart.charAt(0));
            }
            if (configParts.size() == 3) {
                try {
                    minCoord = Double.parseDouble(configParts.get(1));
                    maxCoord = Double.parseDouble(configParts.get(2));
                    hasExplicitBounds = true;
                } catch (NumberFormatException e) {
                    throw new InputParseException(TextComponent.of("Invalid gradient bounds: " + groups.get(0)), e);
                }
            } else if (configParts.size() != 1) {
                throw new InputParseException(TextComponent.of(
                    "Gradient settings must be [axis] or [axis,min,max]: " + groups.get(0)));
            }
        }

        if (!hasExplicitBounds) {
            // Attempt to derive from selection if available
            LocalSession session = context.getSession();
            if (session != null) {
                try {
                    Region region = session.getSelection();
                    switch (Character.toLowerCase(axis)) {
                        case 'x' -> {
                            minCoord = region.getMinimumPoint().x();
                            maxCoord = region.getMaximumPoint().x();
                        }
                        case 'z' -> {
                            minCoord = region.getMinimumPoint().z();
                            maxCoord = region.getMaximumPoint().z();
                        }
                        default -> {
                            minCoord = region.getMinimumPoint().y();
                            maxCoord = region.getMaximumPoint().y();
                        }
                    }
                } catch (IncompleteRegionException ignored) {
                    // Region incomplete or not selected, fall back to default bounds
                }
            }
        }

        List<String> tokens;
        if (colours.size() == 1) {
            tokens = StringUtil.splitOutsideBrackets(colours.get(0), CharMatcher.is(','));
        } else {
            try {
                tokens = ColourRamp.blocks(colours.get(0), colours.get(1), colours.size() > 2 ? colours.get(2) : null,
                    id -> BlockTypes.get(id) != null);
            } catch (IllegalArgumentException e) {
                throw new InputParseException(TextComponent.of(e.getMessage()), e);
            }
        }

        List<Pattern> patterns = new ArrayList<>();
        Map<String, Pattern> parsed = new HashMap<>();
        for (String token : tokens) {
            token = token.trim();
            if (!token.isEmpty()) {
                Pattern pattern = parsed.get(token);
                if (pattern == null) {
                    pattern = worldEdit.getPatternFactory().parseFromInput(token, context);
                    parsed.put(token, pattern);
                }
                patterns.add(pattern);
            }
        }

        if (patterns.isEmpty()) {
            throw new InputParseException(TextComponent.of("Empty palette for gradient pattern: " + input));
        }

        return new GradientPattern(axis, minCoord, maxCoord, patterns);
    }

    /**
     * Whether the first group is the axis and bounds, not a block or colour.
     */
    private static boolean isSettings(String group) {
        String first = Splitter.on(',').trimResults().split(group).iterator().next().toLowerCase(Locale.ROOT);
        return first.isEmpty() || first.equals("x") || first.equals("y") || first.equals("z");
    }

    /**
     * Splits input of the form {@code [a][b]...} starting at {@code from} into the contents of each
     * top-level bracket group, respecting nested brackets (e.g. block states).
     *
     * @return the group contents, or {@code null} if the input is malformed
     */
    @Nullable
    static List<String> bracketGroups(String input, int from) {
        List<String> groups = new ArrayList<>();
        int i = from;
        while (i < input.length()) {
            if (input.charAt(i) != '[') {
                return null;
            }
            int close = StringUtil.findMatchingCloseBracket(input, i);
            if (close < 0) {
                return null;
            }
            groups.add(input.substring(i + 1, close));
            i = close + 1;
        }
        return groups;
    }
}
