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

package com.sk89q.worldedit.util;

import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.math.BlockVector3;

/**
 * Finds the height of the ground near a given height.
 */
public final class SurfaceFinder {

    private SurfaceFinder() {
    }

    /**
     * Find the top block of the ground in a column, starting the search at a given height.
     *
     * <p>
     * If the starting block is ground, the search goes up to the top of it. Otherwise it goes down
     * to the first ground block. Either way it stops after {@code range} blocks.
     * </p>
     *
     * @param ground a mask matching the blocks that count as ground
     * @param x the column's X coordinate
     * @param y the height to start at
     * @param z the column's Z coordinate
     * @param range how far up or down to search
     * @return the height of the top ground block, or the furthest height searched
     */
    public static int find(Mask ground, int x, int y, int z, int range) {
        if (ground.test(BlockVector3.at(x, y, z))) {
            int top = y;
            while (top - y < range && ground.test(BlockVector3.at(x, top + 1, z))) {
                top++;
            }
            return top;
        }
        int top = y;
        while (y - top < range) {
            top--;
            if (ground.test(BlockVector3.at(x, top, z))) {
                break;
            }
        }
        return top;
    }
}
