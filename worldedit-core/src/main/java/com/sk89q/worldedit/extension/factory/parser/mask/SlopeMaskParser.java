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
import com.sk89q.worldedit.extension.factory.parser.BracketArguments;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.mask.ExistingBlockMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.SlopeMask;
import com.sk89q.worldedit.internal.registry.InputParser;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Parses {@code #angle[min][max]}: blocks where the terrain slopes between two angles in degrees.
 */
public class SlopeMaskParser extends InputParser<Mask> {

    private static final String NAME = "#angle";
    private static final String USAGE = "#angle[minDegrees][maxDegrees]";

    public SlopeMaskParser(WorldEdit worldEdit) {
        super(worldEdit);
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        return NAME.startsWith(input.toLowerCase(Locale.ROOT)) ? Stream.of(NAME + "[") : Stream.empty();
    }

    @Override
    public Mask parseFromInput(String input, ParserContext context) throws InputParseException {
        if (!NAME.equals(BracketArguments.name(input))) {
            return null;
        }
        List<String> arguments = BracketArguments.split(input);
        if (arguments.size() != 2) {
            throw BracketArguments.usageError(NAME, USAGE);
        }
        double min = BracketArguments.number(arguments.get(0));
        double max = BracketArguments.number(arguments.get(1));
        if (min < 0 || max > 90 || min > max) {
            throw BracketArguments.usageError(NAME, USAGE);
        }
        return new SlopeMask(new ExistingBlockMask(context.requireExtent()), min, max);
    }
}
