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
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.factory.parser.BracketArguments;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.function.pattern.NoisePattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.math.noise.PerlinNoise;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Parses {@code #noise[scale][a,b,c][seed]}: patterns mixed in patches about {@code scale} blocks across.
 */
public class NoisePatternParser extends InputParser<Pattern> {

    private static final String NAME = "#noise";
    private static final String USAGE = "#noise[scale][pattern,pattern,...][seed]";
    private static final double MAX_SCALE = 1000;

    public NoisePatternParser(WorldEdit worldEdit) {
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
        if (arguments.size() < 2 || arguments.size() > 3) {
            throw BracketArguments.usageError(NAME, USAGE);
        }
        double scale = BracketArguments.number(arguments.get(0));
        if (scale <= 0 || scale > MAX_SCALE) {
            throw BracketArguments.usageError(NAME, USAGE);
        }

        List<Pattern> patterns = new ArrayList<>();
        for (String token : StringUtil.splitOutsideBrackets(arguments.get(1), CharMatcher.is(','))) {
            patterns.add(worldEdit.getPatternFactory().parseFromInput(token, context));
        }
        if (patterns.size() < 2) {
            throw BracketArguments.usageError(NAME, USAGE);
        }

        PerlinNoise noise = new PerlinNoise();
        noise.setFrequency(1);
        noise.setOctaveCount(2);
        noise.setSeed(arguments.size() == 3 ? (int) BracketArguments.number(arguments.get(2)) : 0);
        return new NoisePattern(patterns, noise, scale);
    }
}
