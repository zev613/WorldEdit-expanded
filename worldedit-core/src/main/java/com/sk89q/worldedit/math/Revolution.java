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

package com.sk89q.worldedit.math;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Revolves a set of blocks around a vertical axis.
 */
public final class Revolution {

    private Revolution() {
    }

    /**
     * Revolve a profile around a vertical axis.
     *
     * <p>
     * Every block of the profile is swept around the axis at its own height and distance from the
     * axis. Angles are measured from the positive X axis towards the positive Z axis.
     * </p>
     *
     * @param profile the blocks to revolve, by position
     * @param axisX the X coordinate of the axis
     * @param axisZ the Z coordinate of the axis
     * @param startAngle the angle at which the sweep starts, in degrees
     * @param endAngle the angle at which the sweep ends, in degrees
     * @param <T> the type of block
     * @return the revolved blocks, by position
     */
    public static <T> Map<BlockVector3, T> revolve(Map<BlockVector3, T> profile, int axisX, int axisZ,
                                                   double startAngle, double endAngle) {
        Map<Integer, Map<Integer, T>> rings = new LinkedHashMap<>();
        for (Map.Entry<BlockVector3, T> entry : profile.entrySet()) {
            BlockVector3 position = entry.getKey();
            int radius = (int) Math.round(Math.hypot(position.x() - axisX, position.z() - axisZ));
            rings.computeIfAbsent(position.y(), _ -> new HashMap<>()).putIfAbsent(radius, entry.getValue());
        }

        double sweep = endAngle - startAngle;
        Map<BlockVector3, T> result = new LinkedHashMap<>();
        for (Map.Entry<Integer, Map<Integer, T>> layer : rings.entrySet()) {
            int y = layer.getKey();
            Map<Integer, T> radii = layer.getValue();
            int reach = radii.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    T block = radii.get((int) Math.round(Math.hypot(dx, dz)));
                    if (block != null && isSwept(dx, dz, startAngle, sweep)) {
                        result.put(BlockVector3.at(axisX + dx, y, axisZ + dz), block);
                    }
                }
            }
        }
        return result;
    }

    private static boolean isSwept(int dx, int dz, double startAngle, double sweep) {
        if (sweep >= 360 || (dx == 0 && dz == 0)) {
            return true;
        }
        double relative = (Math.toDegrees(Math.atan2(dz, dx)) - startAngle) % 360;
        if (relative < 0) {
            relative += 360;
        }
        return relative <= sweep;
    }
}
