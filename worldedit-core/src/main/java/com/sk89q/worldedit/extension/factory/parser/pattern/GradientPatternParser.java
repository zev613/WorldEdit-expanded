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
import com.sk89q.util.StringUtil;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.factory.parser.BracketArguments;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.GradientPattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

/**
 * Parses {@code #gradient[a,b,c][axis]}: a blend between patterns across the selection.
 *
 * <p>
 * The axis is {@code x}, {@code y} (the default) or {@code z}. The first pattern is placed at the
 * low end of the selection on that axis and the last at the high end.
 * </p>
 */
public class GradientPatternParser extends InputParser<Pattern> {

    private static final String NAME = "#gradient";
    private static final String USAGE = "#gradient[pattern,pattern,...][x|y|z]";

    public GradientPatternParser(WorldEdit worldEdit) {
        super(worldEdit);
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        return NAME.startsWith(input.toLowerCase(Locale.ROOT)) ? Stream.of(NAME + "[") : Stream.empty();
    }

    @Override
    public Pattern parseFromInput(String input, ParserContext context) throws InputParseException {
        if (!NAME.equals(BracketArguments.name(input))) {
            return null;
        }
        List<String> arguments = BracketArguments.split(input);
        if (arguments.isEmpty() || arguments.size() > 2) {
            throw BracketArguments.usageError(NAME, USAGE);
        }

        List<Pattern> patterns = new ArrayList<>();
        for (String token : StringUtil.splitOutsideBrackets(arguments.get(0), CharMatcher.is(','))) {
            patterns.add(worldEdit.getPatternFactory().parseFromInput(token, context));
        }
        if (patterns.size() < 2) {
            throw BracketArguments.usageError(NAME, USAGE);
        }

        Region selection;
        try {
            selection = context.requireSession().getSelection(context.requireWorld());
        } catch (IncompleteRegionException _) {
            throw new InputParseException(TranslatableComponent.of("worldedit.error.parser.gradient.no-selection"));
        }
        BlockVector3 min = selection.getMinimumPoint();
        BlockVector3 max = selection.getMaximumPoint();

        String axis = arguments.size() == 2 ? arguments.get(1).trim().toLowerCase(Locale.ROOT) : "y";
        ToIntFunction<BlockVector3> coordinate = switch (axis) {
            case "x" -> BlockVector3::x;
            case "y" -> BlockVector3::y;
            case "z" -> BlockVector3::z;
            default -> throw BracketArguments.usageError(NAME, USAGE);
        };
        return new GradientPattern(patterns, coordinate, coordinate.applyAsInt(min), coordinate.applyAsInt(max));
    }
}
