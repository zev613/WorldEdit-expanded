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
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BlockState;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Mixes the materials where they meet on a surface: each block may take over the material of a random block
 * near it, so a hard line becomes a scattered transition. The shape does not change.
 */
public final class SurfaceBlender {

    private static final int TRIES = 4;

    /**
     * Which way a block is open to the air. Blocks only swap with blocks open the same way, so the dirt in the
     * side of a step does not end up on top of the grass.
     */
    private enum Exposure {
        NONE, TOP, SIDE
    }

    private final EditSession editSession;
    private final Random random;
    private final Map<BlockVector3, BlockState> blocks = new HashMap<>();

    /**
     * Create an instance.
     *
     * @param editSession the edit session
     * @param random the source of randomness
     */
    public SurfaceBlender(EditSession editSession, Random random) {
        this.editSession = editSession;
        this.random = random;
    }

    /**
     * Whether a block is a plain material that can be mixed: a full block, but not a tree, container or bedrock.
     *
     * @param state the block
     * @return true if it can be mixed
     */
    public static boolean isMaterial(BlockState state) {
        return SurfaceMover.isMovableGround(state) && state.getBlockType().getMaterial().isFullCube();
    }

    /**
     * Blend the surface inside a sphere.
     *
     * @param center the centre
     * @param radius the radius
     * @param distance how far materials spread
     * @return the number of blocks changed
     * @throws MaxChangedBlocksException if too many blocks are changed
     */
    public int blend(BlockVector3 center, double radius, int distance) throws MaxChangedBlocksException {
        int reach = (int) Math.ceil(radius);
        Map<BlockVector3, BlockState> changes = new LinkedHashMap<>();
        for (int x = -reach; x <= reach; x++) {
            for (int y = -reach; y <= reach; y++) {
                for (int z = -reach; z <= reach; z++) {
                    if (x * x + y * y + z * z > (radius + 0.5) * (radius + 0.5)) {
                        continue;
                    }
                    BlockVector3 position = center.add(x, y, z);
                    BlockState state = get(position);
                    Exposure exposure = isMaterial(state) ? exposure(position) : Exposure.NONE;
                    if (exposure == Exposure.NONE) {
                        continue;
                    }
                    BlockState other = neighbour(position, exposure, distance);
                    if (other != null && other.getBlockType() != state.getBlockType()) {
                        changes.put(position, other);
                    }
                }
            }
        }
        int changed = 0;
        for (Map.Entry<BlockVector3, BlockState> change : changes.entrySet()) {
            changed += replace(editSession, change.getKey(), change.getValue());
        }
        return changed;
    }

    /**
     * Replace a surface block, and remove a plant on it that could not grow on the new block.
     *
     * @param editSession the edit session
     * @param position the block to replace
     * @param state the new block
     * @return the number of blocks changed
     * @throws MaxChangedBlocksException if too many blocks are changed
     */
    static int replace(EditSession editSession, BlockVector3 position, BlockState state)
            throws MaxChangedBlocksException {
        int changed = editSession.setBlock(position, state) ? 1 : 0;
        if (!isSoil(state)) {
            for (int i = 1; i <= 2; i++) {
                BlockVector3 above = position.add(0, i, 0);
                BlockState plant = editSession.getBlock(above);
                if (!SurfaceMover.isPlant(plant) || plant.getBlockType().id().equals("minecraft:snow")) {
                    break;
                }
                changed += editSession.setBlock(above, SurfaceMover.air()) ? 1 : 0;
            }
        }
        return changed;
    }

    private static boolean isSoil(BlockState state) {
        String id = state.getBlockType().id();
        return id.endsWith("dirt") || id.endsWith("grass_block") || id.endsWith("podzol") || id.endsWith("mycelium")
            || id.endsWith("moss_block") || id.endsWith("mud") || id.endsWith("nylium");
    }

    private BlockState neighbour(BlockVector3 position, Exposure exposure, int distance) {
        for (int i = 0; i < TRIES; i++) {
            int dx = random.nextInt(2 * distance + 1) - distance;
            int dy = random.nextInt(2 * distance + 1) - distance;
            int dz = random.nextInt(2 * distance + 1) - distance;
            if (exposure == Exposure.TOP) {
                // follow the ground instead of hoping to hit it
                dy = surfaceOffset(position.add(dx, 0, dz), distance);
            }
            if (dx * dx + dz * dz > distance * distance || Math.abs(dy) > distance) {
                continue;
            }
            BlockVector3 other = position.add(dx, dy, dz);
            BlockState state = get(other);
            if (isMaterial(state) && exposure(other) == exposure) {
                return state;
            }
        }
        return null;
    }

    private int surfaceOffset(BlockVector3 start, int reach) {
        for (int i = 0; i <= reach; i++) {
            for (int dy = i; dy >= -i; dy -= Math.max(1, 2 * i)) {
                BlockVector3 position = start.add(0, dy, 0);
                if (isSolid(position) && !isSolid(position.add(0, 1, 0))) {
                    return dy;
                }
            }
        }
        return reach + 1;
    }

    private Exposure exposure(BlockVector3 position) {
        if (!isSolid(position.add(0, 1, 0))) {
            return Exposure.TOP;
        }
        boolean open = !isSolid(position.add(1, 0, 0)) || !isSolid(position.add(-1, 0, 0))
            || !isSolid(position.add(0, 0, 1)) || !isSolid(position.add(0, 0, -1))
            || !isSolid(position.add(0, -1, 0));
        return open ? Exposure.SIDE : Exposure.NONE;
    }

    private boolean isSolid(BlockVector3 position) {
        return get(position).getBlockType().getMaterial().isSolid();
    }

    private BlockState get(BlockVector3 position) {
        return blocks.computeIfAbsent(position, editSession::getBlock);
    }
}
