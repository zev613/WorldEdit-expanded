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

import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockTypes;
import com.sk89q.worldedit.world.registry.BlockMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.google.common.base.Preconditions.checkNotNull;

/**
 * Moves the surface of the ground in or out, one column at a time. The top layers (grass, dirt) stay on top,
 * the gap is filled with what was under them, and plants standing on the ground move with it.
 */
public final class SurfaceMover {

    /**
     * How many of the top layers keep their order when the ground moves.
     */
    private static final int SKIN = 4;

    /**
     * How many blocks of plants move with the ground.
     */
    private static final int MAX_PLANT_HEIGHT = 3;

    private final Extent extent;
    private final Predicate<BlockState> ground;

    /**
     * Create an instance.
     *
     * @param extent the extent to change
     * @param ground which blocks can be moved
     */
    public SurfaceMover(Extent extent, Predicate<BlockState> ground) {
        this.extent = extent;
        this.ground = ground;
    }

    /**
     * Whether a block is ground that may be moved: solid, but not a tree, a container or bedrock.
     *
     * @param state the block
     * @return true if it can be moved
     */
    public static boolean isMovableGround(BlockState state) {
        return ExtentTerrainSampler.isGround(state) && isMovable(state);
    }

    /**
     * Whether a block is solid and may be moved, trees included.
     *
     * @param state the block
     * @return true if it can be moved
     */
    public static boolean isMovable(BlockState state) {
        BlockMaterial material = state.getBlockType().getMaterial();
        return material.isSolid() && !material.hasContainer() && !state.getBlockType().id().equals("minecraft:bedrock");
    }

    /**
     * Whether a block is a plant or another small thing that stands on the ground.
     *
     * @param state the block
     * @return true if so
     */
    static boolean isPlant(BlockState state) {
        BlockMaterial material = state.getBlockType().getMaterial();
        return !material.isAir() && !material.isSolid() && !material.isLiquid();
    }

    /**
     * Find the surface of a column, starting from a level near it.
     *
     * @param start the position to start at
     * @param outward the direction out of the ground
     * @param reach how far to look each way
     * @return the last ground block before open space, or {@code null} if there is none within reach
     */
    public BlockVector3 findSurface(BlockVector3 start, BlockVector3 outward, int reach) {
        if (ground.test(extent.getBlock(start))) {
            for (int i = 1; i <= reach; i++) {
                if (!ground.test(extent.getBlock(start.add(outward.multiply(i))))) {
                    return start.add(outward.multiply(i - 1));
                }
            }
            return null;
        }
        for (int i = 1; i <= reach; i++) {
            BlockVector3 position = start.subtract(outward.multiply(i));
            if (ground.test(extent.getBlock(position))) {
                return position;
            }
        }
        return null;
    }

    /**
     * Move the surface of one column.
     *
     * @param surface the outermost ground block
     * @param outward the direction out of the ground
     * @param amount how far to move it; negative pushes it in
     * @return the number of blocks changed
     * @throws MaxChangedBlocksException if too many blocks are changed
     */
    public int move(BlockVector3 surface, BlockVector3 outward, int amount) throws MaxChangedBlocksException {
        if (amount == 0 || !ground.test(extent.getBlock(surface))) {
            return 0;
        }
        // layer 0 is the surface, going into the ground
        List<BlockState> layers = new ArrayList<>();
        int deepest = Math.max(0, -amount) + SKIN;
        for (int i = 0; i < deepest; i++) {
            BlockState state = extent.getBlock(surface.subtract(outward.multiply(i)));
            if (!ground.test(state)) {
                break;
            }
            layers.add(state);
        }
        List<BlockState> plants = new ArrayList<>();
        if (outward.y() > 0) {
            for (int i = 1; i <= MAX_PLANT_HEIGHT; i++) {
                BlockState state = extent.getBlock(surface.add(0, i, 0));
                if (!isPlant(state)) {
                    break;
                }
                plants.add(state);
            }
        }
        return amount > 0 ? raise(surface, outward, amount, layers, plants)
            : lower(surface, outward, -amount, layers, plants);
    }

    private int raise(BlockVector3 surface, BlockVector3 outward, int amount, List<BlockState> layers,
                      List<BlockState> plants) throws MaxChangedBlocksException {
        int room = 0;
        while (room < amount && !isObstacle(surface.add(outward.multiply(room + 1)))) {
            room++;
        }
        int changed = 0;
        int skin = Math.min(SKIN, layers.size());
        for (int i = 0; i < room + skin && room > 0; i++) {
            changed += set(surface.add(outward.multiply(room - i)), layers.get(Math.min(i, skin - 1)));
        }
        for (int i = 0; i < plants.size() && room > 0; i++) {
            BlockVector3 position = surface.add(0, room + 1 + i, 0);
            if (isObstacle(position)) {
                break;
            }
            changed += set(position, plants.get(i));
        }
        return changed;
    }

    private int lower(BlockVector3 surface, BlockVector3 outward, int amount, List<BlockState> layers,
                      List<BlockState> plants) throws MaxChangedBlocksException {
        // never dig right through: keep at least one layer
        int depth = Math.min(amount, layers.size() - 1);
        if (depth <= 0) {
            return 0;
        }
        BlockState outside = extent.getBlock(surface.add(outward));
        BlockMaterial material = outside.getBlockType().getMaterial();
        // water flows in, and tree trunks grow down instead of floating
        boolean extend = material.isLiquid() || (material.isSolid() && !ground.test(outside)
            && !material.hasContainer());
        BlockState filler = extend ? outside : air();
        int changed = 0;
        for (int i = 0; i < depth; i++) {
            changed += set(surface.subtract(outward.multiply(i)), filler);
        }
        for (int i = 0; i < SKIN && depth + i < layers.size(); i++) {
            changed += set(surface.subtract(outward.multiply(depth + i)), layers.get(i));
        }
        for (int i = 0; i < plants.size(); i++) {
            changed += set(surface.add(0, 1 + i, 0), air());
        }
        for (int i = 0; i < plants.size(); i++) {
            changed += set(surface.add(0, 1 + i - depth, 0), plants.get(i));
        }
        return changed;
    }

    /**
     * Ground stops ground, and nothing is ever pushed over a container or bedrock. Trees are buried.
     */
    private boolean isObstacle(BlockVector3 position) {
        BlockState state = extent.getBlock(position);
        return state.getBlockType().getMaterial().isSolid() && (ground.test(state) || !isMovable(state));
    }

    private int set(BlockVector3 position, BlockState state) throws MaxChangedBlocksException {
        try {
            return extent.setBlock(position, state) ? 1 : 0;
        } catch (MaxChangedBlocksException e) {
            throw e;
        } catch (WorldEditException e) {
            throw new IllegalStateException(e);
        }
    }

    static BlockState air() {
        return checkNotNull(BlockTypes.get("air")).getDefaultState();
    }
}
