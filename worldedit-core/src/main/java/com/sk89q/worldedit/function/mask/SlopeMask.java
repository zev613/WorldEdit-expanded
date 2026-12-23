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

package com.sk89q.worldedit.function.mask;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.SurfaceFinder;

import static com.google.common.base.Preconditions.checkArgument;
import static com.google.common.base.Preconditions.checkNotNull;

/**
 * Matches ground blocks where the terrain around them has a slope within a range of angles.
 *
 * <p>
 * The slope is measured from the heights of the four neighbouring columns: 0 degrees is flat
 * ground and angles near 90 degrees are cliffs.
 * </p>
 */
public class SlopeMask extends AbstractMask {

    private static final int SEARCH_RANGE = 8;

    private final Mask ground;
    private final double minAngle;
    private final double maxAngle;

    /**
     * Create a new slope mask.
     *
     * @param ground a mask matching the blocks that count as ground
     * @param minAngle the lowest matching slope in degrees
     * @param maxAngle the highest matching slope in degrees
     */
    public SlopeMask(Mask ground, double minAngle, double maxAngle) {
        checkNotNull(ground);
        checkArgument(minAngle <= maxAngle, "minAngle must be <= maxAngle");
        this.ground = ground;
        this.minAngle = minAngle;
        this.maxAngle = maxAngle;
    }

    @Override
    public boolean test(BlockVector3 vector) {
        if (!ground.test(vector)) {
            return false;
        }
        double angle = getAngle(vector);
        return angle >= minAngle && angle <= maxAngle;
    }

    /**
     * Get the slope of the terrain around a position.
     *
     * @param vector the position
     * @return the slope in degrees, from 0 (flat) to just under 90
     */
    public double getAngle(BlockVector3 vector) {
        int x = vector.x();
        int y = vector.y();
        int z = vector.z();
        double slopeX = (SurfaceFinder.find(ground, x + 1, y, z, SEARCH_RANGE)
            - SurfaceFinder.find(ground, x - 1, y, z, SEARCH_RANGE)) / 2.0;
        double slopeZ = (SurfaceFinder.find(ground, x, y, z + 1, SEARCH_RANGE)
            - SurfaceFinder.find(ground, x, y, z - 1, SEARCH_RANGE)) / 2.0;
        return Math.toDegrees(Math.atan(Math.hypot(slopeX, slopeZ)));
    }

    @Override
    public Mask2D toMask2D() {
        return null;
    }
}
