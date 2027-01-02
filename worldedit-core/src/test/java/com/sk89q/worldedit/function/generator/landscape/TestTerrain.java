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
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.registry.Registry;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockStateHolder;
import com.sk89q.worldedit.world.block.BlockType;
import com.sk89q.worldedit.world.registry.BlockMaterial;
import com.sk89q.worldedit.world.registry.PassthroughBlockMaterial;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.google.common.base.Preconditions.checkNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

/**
 * A small world of blocks with their real materials, for testing things that change terrain.
 */
public final class TestTerrain {

    private static final List<String> BLOCKS = List.of("air", "bedrock", "stone", "dirt", "grass_block", "sand",
        "short_grass", "water", "oak_log", "oak_leaves", "chest", "gravel", "oak_wood");

    private final Map<BlockVector3, BlockState> blocks = new HashMap<>();
    private final EditSession editSession = mock(EditSession.class, withSettings().stubOnly());

    /**
     * The properties of a block that matter to terrain.
     */
    private static final class Material extends PassthroughBlockMaterial {
        private final String name;

        private Material(String name) {
            super(null);
            this.name = name;
        }

        @Override
        public boolean isAir() {
            return name.equals("air");
        }

        @Override
        public boolean isLiquid() {
            return name.equals("water");
        }

        @Override
        public boolean isSolid() {
            return !isAir() && !isLiquid() && !name.equals("short_grass");
        }

        @Override
        public boolean isFullCube() {
            return isSolid() && !name.equals("chest");
        }

        @Override
        public boolean hasContainer() {
            return name.equals("chest");
        }
    }

    @SuppressWarnings("unchecked")
    public TestTerrain() throws MaxChangedBlocksException {
        lenient().when(editSession.getBlock(any())).thenAnswer(call -> get(call.getArgument(0)));
        lenient().when(editSession.setBlock(any(BlockVector3.class), any(BlockStateHolder.class)))
            .thenAnswer(call -> put(call.getArgument(0), call.<BlockStateHolder<?>>getArgument(1)));
        lenient().when(editSession.setBlock(any(BlockVector3.class), any(Pattern.class)))
            .thenAnswer(call -> put(call.getArgument(0),
                call.<Pattern>getArgument(1).applyBlock(call.getArgument(0))));
    }

    /**
     * Register the blocks. Call it before each test class, and {@link #clearBlocks()} after it.
     */
    public static void registerBlocks() throws ReflectiveOperationException {
        // other tests leave blocks without materials behind
        clearBlocks();
        for (String name : BLOCKS) {
            String id = "minecraft:" + name;
            BlockMaterial material = new Material(name);
            BlockType.REGISTRY.register(id, new BlockType(id) {
                @Override
                public BlockMaterial getMaterial() {
                    return material;
                }
            });
        }
    }

    public static void clearBlocks() throws ReflectiveOperationException {
        Field map = Registry.class.getDeclaredField("map");
        map.setAccessible(true);
        ((Map<?, ?>) map.get(BlockType.REGISTRY)).clear();
    }

    private static BlockState state(String id) {
        return checkNotNull(BlockType.REGISTRY.get(id), id).getDefaultState();
    }

    public EditSession editSession() {
        return editSession;
    }

    private BlockState get(BlockVector3 position) {
        BlockState state = blocks.get(position);
        return state == null ? state("minecraft:air") : state;
    }

    private boolean put(BlockVector3 position, BlockStateHolder<?> block) {
        BlockState state = state(block.getBlockType().id());
        return !state.equals(blocks.put(position, state));
    }

    /**
     * The name of the block at a position, without {@code minecraft:}.
     */
    public String at(int x, int y, int z) {
        return get(BlockVector3.at(x, y, z)).getBlockType().id().substring("minecraft:".length());
    }

    public void set(int x, int y, int z, String name) {
        blocks.put(BlockVector3.at(x, y, z), state("minecraft:" + name));
    }

    /**
     * Grass on two dirt on stone, down to y = -12.
     *
     * @param topY the height of the grass
     */
    public void ground(int minX, int maxX, int minZ, int maxZ, int topY) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = -12; y <= topY; y++) {
                    set(x, y, z, y == topY ? "grass_block" : y >= topY - 2 ? "dirt" : "stone");
                }
            }
        }
    }

    /**
     * The height of the highest block that is not air.
     */
    public int top(int x, int z) {
        for (int y = 80; y >= -12; y--) {
            if (!at(x, y, z).equals("air")) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }
}
