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

package com.sk89q.worldedit.function.generator.landscape;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.math.BlockVector2;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.FlatRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.block.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Blends the land around a selection into the selection's edge. The ground next to the edge is moved to the edge's
 * height and returns to its own height over some distance, and the edge's materials scatter outwards.
 * The selection itself is not changed.
 */
public final class EdgeBlender {

    /**
     * The furthest the blending can reach.
     */
    public static final int MAX_DISTANCE = 64;

    /**
     * How far above and below the selection the ground is looked for.
     */
    private static final int GROUND_REACH = 96;

    private static final int NONE = Integer.MIN_VALUE;
    private static final BlockVector3 UP = BlockVector3.UNIT_Y;

    /**
     * What was done.
     *
     * @param edge the number of edge columns found
     * @param changed the number of blocks changed
     */
    public record Result(int edge, int changed) {
    }

    private final EditSession editSession;
    private final Region region;
    private final int distance;
    private final Random random;
    private final int minX;
    private final int minZ;
    private final int width;
    private final int length;
    private final boolean[][] inside;
    private final int[][] heights;
    private final int startY;

    /**
     * Create an instance.
     *
     * @param editSession the edit session
     * @param region the selection
     * @param distance how far out to blend
     * @param random the source of randomness
     */
    public EdgeBlender(EditSession editSession, Region region, int distance, Random random) {
        this.editSession = editSession;
        this.region = region;
        this.distance = distance;
        this.random = random;
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        // one more than the distance, so every changed column has neighbours
        this.minX = min.x() - distance - 1;
        this.minZ = min.z() - distance - 1;
        this.width = max.x() + distance + 2 - minX;
        this.length = max.z() + distance + 2 - minZ;
        this.inside = new boolean[width][length];
        this.heights = new int[width][length];
        this.startY = max.y();
    }

    private record Edge(int x, int z, double offset) {
    }

    /**
     * Blend the edges.
     *
     * @param shape whether to move the ground
     * @param materials whether to scatter the edge's materials
     * @return what was done
     * @throws MaxChangedBlocksException if too many blocks are changed
     */
    public Result blend(boolean shape, boolean materials) throws MaxChangedBlocksException {
        findFootprint();
        SurfaceMover mover = new SurfaceMover(editSession, SurfaceMover::isMovableGround);
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < length; z++) {
                BlockVector3 surface = mover.findSurface(at(x, startY, z), UP, GROUND_REACH);
                heights[x][z] = surface == null ? NONE : surface.y();
            }
        }
        List<Edge> edges = findEdges();
        if (edges.isEmpty()) {
            return new Result(0, 0);
        }

        double[][] nearest = new double[width][length];
        Edge[][] nearestEdge = new Edge[width][length];
        for (double[] row : nearest) {
            Arrays.fill(row, Double.MAX_VALUE);
        }
        for (Edge edge : edges) {
            for (int dx = -distance; dx <= distance; dx++) {
                for (int dz = -distance; dz <= distance; dz++) {
                    int x = edge.x() + dx;
                    int z = edge.z() + dz;
                    double squared = (double) dx * dx + dz * dz;
                    if (!inside[x][z] && squared <= distance * distance && squared < nearest[x][z]) {
                        nearest[x][z] = squared;
                        nearestEdge[x][z] = edge;
                    }
                }
            }
        }

        double[][] offsets = new double[width][length];
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < length; z++) {
                if (nearestEdge[x][z] != null) {
                    offsets[x][z] = nearestEdge[x][z].offset();
                }
            }
        }
        for (int i = 0; i < Math.max(2, distance / 3); i++) {
            offsets = smooth(offsets, nearestEdge);
        }

        int changed = 0;
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < length; z++) {
                Edge edge = nearestEdge[x][z];
                if (edge == null || heights[x][z] == NONE) {
                    continue;
                }
                double out = (Math.sqrt(nearest[x][z]) - 0.5) / distance;
                int y = heights[x][z];
                if (shape) {
                    int amount = (int) Math.round(offsets[x][z] * (1 - out * out * (3 - 2 * out)));
                    BlockVector3 surface = at(x, y, z);
                    changed += mover.move(surface, UP, amount);
                    BlockVector3 moved = mover.findSurface(surface.add(0, amount, 0), UP, GROUND_REACH);
                    y = moved == null ? y : moved.y();
                }
                if (materials && random.nextDouble() < 0.85 * Math.pow(1 - out, 1.5)) {
                    changed += scatter(edge, at(x, y, z));
                }
            }
        }
        return new Result(edges.size(), changed);
    }

    private BlockVector3 at(int x, int y, int z) {
        return BlockVector3.at(x + minX, y, z + minZ);
    }

    private void findFootprint() {
        if (region instanceof FlatRegion flat) {
            for (BlockVector2 column : flat.asFlatRegion()) {
                inside[column.x() - minX][column.z() - minZ] = true;
            }
            return;
        }
        // a selection of exact blocks, such as from //selconnected
        for (BlockVector3 block : region) {
            int x = block.x() - minX;
            int z = block.z() - minZ;
            if (!inside[x][z] && editSession.getBlock(block).getBlockType().getMaterial().isSolid()) {
                inside[x][z] = true;
            }
        }
    }

    private List<Edge> findEdges() {
        List<Edge> edges = new ArrayList<>();
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int x = 1; x < width - 1; x++) {
            for (int z = 1; z < length - 1; z++) {
                if (!inside[x][z] || heights[x][z] == NONE) {
                    continue;
                }
                double total = 0;
                int count = 0;
                for (int[] side : sides) {
                    int height = heights[x + side[0]][z + side[1]];
                    if (!inside[x + side[0]][z + side[1]] && height != NONE) {
                        total += heights[x][z] - height;
                        count++;
                    }
                }
                if (count > 0) {
                    edges.add(new Edge(x, z, total / count));
                }
            }
        }
        return edges;
    }

    private double[][] smooth(double[][] values, Edge[][] used) {
        double[][] result = new double[width][length];
        for (int x = 1; x < width - 1; x++) {
            for (int z = 1; z < length - 1; z++) {
                if (used[x][z] == null) {
                    continue;
                }
                double total = 0;
                int count = 0;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (used[x + dx][z + dz] != null) {
                            total += values[x + dx][z + dz];
                            count++;
                        }
                    }
                }
                result[x][z] = total / count;
            }
        }
        return result;
    }

    private int scatter(Edge edge, BlockVector3 position) throws MaxChangedBlocksException {
        int x = edge.x() + random.nextInt(5) - 2;
        int z = edge.z() + random.nextInt(5) - 2;
        if (x < 0 || z < 0 || x >= width || z >= length || !inside[x][z] || heights[x][z] == NONE) {
            x = edge.x();
            z = edge.z();
        }
        BlockState material = editSession.getBlock(at(x, heights[x][z], z));
        BlockState current = editSession.getBlock(position);
        if (!SurfaceBlender.isMaterial(material) || !SurfaceBlender.isMaterial(current)
            || material.getBlockType() == current.getBlockType()) {
            return 0;
        }
        return SurfaceBlender.replace(editSession, position, material);
    }
}
