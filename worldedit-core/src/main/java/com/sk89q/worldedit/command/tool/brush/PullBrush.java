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

package com.sk89q.worldedit.command.tool.brush;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.function.generator.landscape.ExtentTerrainSampler;
import com.sk89q.worldedit.function.generator.landscape.SurfaceMover;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.Direction;

/**
 * Pulls the surface out of the clicked face as a smooth bump, or pushes it in as a dent.
 */
public class PullBrush implements FaceBrush {

    private final int strength;
    private final boolean inwards;

    /**
     * Create a new instance.
     *
     * @param strength how far the middle moves, in blocks
     * @param inwards whether to push in instead of pulling out
     */
    public PullBrush(int strength, boolean inwards) {
        this.strength = strength;
        this.inwards = inwards;
    }

    /**
     * How far the surface moves at some distance from the middle.
     *
     * @param distance the distance from the middle
     * @param radius the brush radius
     * @param strength how far the middle moves
     * @return the blocks to move
     */
    static int amount(double distance, double radius, int strength) {
        double t = distance / (radius + 0.5);
        if (t >= 1) {
            return 0;
        }
        double fade = 1 - t * t;
        return (int) Math.round(strength * fade * fade);
    }

    @Override
    public void build(EditSession editSession, BlockVector3 position, Direction face, Pattern pattern, double size)
            throws MaxChangedBlocksException {
        // trees are left standing on the ground unless one is clicked
        boolean onGround = ExtentTerrainSampler.isGround(editSession.getBlock(position));
        SurfaceMover mover = new SurfaceMover(editSession,
            onGround ? SurfaceMover::isMovableGround : SurfaceMover::isMovable);
        BlockVector3 outward = face.toBlockVector();
        BlockVector3 across = outward.x() != 0 ? BlockVector3.UNIT_Z : BlockVector3.UNIT_X;
        BlockVector3 along = outward.y() != 0 ? BlockVector3.UNIT_Z : BlockVector3.UNIT_Y;
        int reach = (int) Math.ceil(size);
        for (int a = -reach; a <= reach; a++) {
            for (int b = -reach; b <= reach; b++) {
                int amount = amount(Math.sqrt(a * a + b * b), size, strength);
                if (amount == 0) {
                    continue;
                }
                BlockVector3 start = position.add(across.multiply(a)).add(along.multiply(b));
                BlockVector3 surface = mover.findSurface(start, outward, Math.max(4, reach));
                if (surface != null) {
                    mover.move(surface, outward, inwards ? -amount : amount);
                }
            }
        }
    }
}
