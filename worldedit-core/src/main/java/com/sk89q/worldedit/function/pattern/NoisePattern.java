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

package com.sk89q.worldedit.function.pattern;

import com.google.common.collect.ImmutableList;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.math.noise.NoiseGenerator;
import com.sk89q.worldedit.world.block.BaseBlock;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static com.google.common.base.Preconditions.checkArgument;
import static com.google.common.base.Preconditions.checkNotNull;

/**
 * Chooses between patterns using smooth noise, so each pattern appears in patches.
 */
public class NoisePattern extends AbstractPattern {

    private static final int CALIBRATION_SAMPLES = 4096;
    // Keeps samples off the whole-number grid, where gradient noise is always the same value.
    private static final Vector3 OFFSET = Vector3.at(0.4142, 0.7321, 0.2361);

    private final List<Pattern> patterns;
    private final NoiseGenerator noise;
    private final double scale;
    private final float[] thresholds;

    /**
     * Create a new noise pattern.
     *
     * @param patterns the patterns to choose between
     * @param noise a deterministic noise generator
     * @param scale the rough size of a patch, in blocks
     */
    public NoisePattern(List<Pattern> patterns, NoiseGenerator noise, double scale) {
        checkNotNull(noise);
        checkArgument(!patterns.isEmpty(), "At least one pattern is required");
        checkArgument(scale > 0, "scale must be > 0");
        this.patterns = ImmutableList.copyOf(patterns);
        this.noise = noise;
        this.scale = scale;
        this.thresholds = calibrate(patterns.size());
    }

    /**
     * Noise values bunch up around the middle, so measure where to cut the range for every
     * pattern to cover about the same number of blocks.
     */
    private float[] calibrate(int count) {
        Random random = new Random(0);
        float[] samples = new float[CALIBRATION_SAMPLES];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = noise.noise(Vector3.at(
                random.nextDouble() * 1000, random.nextDouble() * 1000, random.nextDouble() * 1000));
        }
        Arrays.sort(samples);
        float[] result = new float[count - 1];
        for (int i = 0; i < result.length; i++) {
            result[i] = samples[samples.length * (i + 1) / count];
        }
        return result;
    }

    @Override
    public BaseBlock applyBlock(BlockVector3 position) {
        return patterns.get(indexAt(position)).applyBlock(position);
    }

    /**
     * Get the index of the pattern used at a position.
     *
     * @param position the position
     * @return an index into the list of patterns
     */
    public int indexAt(BlockVector3 position) {
        float value = noise.noise(position.toVector3().divide(scale).add(OFFSET));
        int index = 0;
        while (index < thresholds.length && value >= thresholds[index]) {
            index++;
        }
        return index;
    }
}
