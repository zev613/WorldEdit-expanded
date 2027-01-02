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

package com.sk89q.worldedit.command;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.command.util.CommandPermissions;
import com.sk89q.worldedit.command.util.CommandPermissionsConditionGenerator;
import com.sk89q.worldedit.command.util.CrosshairPlacement;
import com.sk89q.worldedit.command.util.Logging;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.function.generator.image.BlockPalette;
import com.sk89q.worldedit.function.generator.image.ColorMatcher;
import com.sk89q.worldedit.function.generator.mesh.Mesh;
import com.sk89q.worldedit.function.generator.mesh.MeshReader;
import com.sk89q.worldedit.function.generator.mesh.MeshVoxelizer;
import com.sk89q.worldedit.function.generator.parts.FacingPlane;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.event.ClickEvent;
import com.sk89q.worldedit.util.formatting.text.event.HoverEvent;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import com.sk89q.worldedit.world.block.BlockTypes;
import org.enginehub.piston.annotation.Command;
import org.enginehub.piston.annotation.CommandContainer;
import org.enginehub.piston.annotation.param.Arg;
import org.enginehub.piston.annotation.param.ArgFlag;
import org.enginehub.piston.annotation.param.Switch;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;

import static com.google.common.base.Preconditions.checkNotNull;
import static com.sk89q.worldedit.command.util.Logging.LogMode.PLACEMENT;
import static com.sk89q.worldedit.internal.command.CommandUtil.checkCommandArgument;

/**
 * Builds 3D models from files.
 */
@CommandContainer(superTypes = CommandPermissionsConditionGenerator.Registration.class)
public class MeshCommands {

    /**
     * The folder (relative to WorldEdit's working directory) that models live in.
     */
    public static final String MODEL_DIR = "models";

    private static final int DEFAULT_SIZE = 32;

    private final WorldEdit worldEdit;

    /**
     * Create a new instance.
     *
     * @param worldEdit reference to WorldEdit
     */
    public MeshCommands(WorldEdit worldEdit) {
        checkNotNull(worldEdit);
        this.worldEdit = worldEdit;
    }

    @Command(
        name = "/3dmodel",
        desc = "Builds a 3D model from an OBJ or STL file in the models folder, facing you",
        descFooter = "Put models in the 'models' folder in WorldEdit's folder; //3dmodel list shows them. "
            + "The size is the longest side in blocks. -m <palette> uses the model's own colours or texture (OBJ), "
            + "picking the closest-coloured blocks; the pattern is then for parts without a colour. "
            + "Palettes: all, wool, concrete, terracotta, planks, stone, other. "
            + "Example: //3dmodel statue.obj stone 40, //3dmodel dragon.obj stone 60 -m concrete,wool"
    )
    @CommandPermissions("worldedit.generation.3dmodel")
    @Logging(PLACEMENT)
    public int model(Actor actor, LocalSession session, EditSession editSession,
                     @Arg(desc = "The model's file name in the models folder, or 'list'")
                         String filename,
                     @Arg(desc = "The pattern of blocks to build with", def = "")
                         Pattern pattern,
                     @Arg(desc = "The longest side in blocks", def = "" + DEFAULT_SIZE)
                         int size,
                     @ArgFlag(name = 'm', desc = "Use the model's colours, with blocks from this palette")
                         String palette,
                     @ArgFlag(name = 'r', desc = "Degrees to turn it clockwise, seen from above", def = "0")
                         double rotation,
                     @Switch(name = 's', desc = "Make it solid instead of hollow")
                         boolean solid,
                     @Switch(name = 'z', desc = "Tip it over, if it comes out lying down")
                         boolean tip,
                     @Switch(name = 'c', desc = CrosshairPlacement.FLAG_DESCRIPTION)
                         boolean atCrosshair) throws WorldEditException {
        File dir = worldEdit.getWorkingDirectoryPath(MODEL_DIR).toFile();
        if (pattern == null) {
            if (filename.equalsIgnoreCase("list")) {
                listModels(actor, dir);
            } else {
                actor.printError(TextComponent.of("Give a block to build it with, e.g. //3dmodel " + filename + " stone"));
            }
            return 0;
        }
        checkCommandArgument(size >= 1 && size <= MeshVoxelizer.MAX_SIZE,
            "Size must be between 1 and " + MeshVoxelizer.MAX_SIZE);
        checkCommandArgument(Double.isFinite(rotation), "The rotation must be a number of degrees");
        worldEdit.checkMaxRadius(size / 2.0);
        File file = worldEdit.getSafeOpenFile(actor, dir, filename, "obj",
            MeshReader.EXTENSIONS.toArray(new String[0]));
        if (!file.isFile()) {
            actor.printError(TextComponent.of("There is no model '" + filename + "' in the " + MODEL_DIR
                + " folder. Use //3dmodel list to see the models."));
            return 0;
        }

        Mesh mesh;
        MeshVoxelizer blocks;
        ColorMatcher colours;
        try {
            colours = palette == null ? null
                : new ColorMatcher(BlockPalette.forName(palette, id -> BlockTypes.get(id) != null));
            mesh = MeshReader.read(file.toPath(), dir.toPath());
            blocks = MeshVoxelizer.voxelize(mesh, size, mesh.isUpZ() != tip, facing(actor) + rotation, solid);
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        } catch (IOException e) {
            actor.printError(TextComponent.of("Could not read the model: " + e.getMessage()));
            return 0;
        }

        BlockVector3 origin = CrosshairPlacement.placement(session, actor, atCrosshair);
        int[] changed = new int[1];
        MaxChangedBlocksException[] failure = new MaxChangedBlocksException[1];
        blocks.forEach((x, y, z, rgb) -> {
            if (failure[0] != null) {
                return;
            }
            Pattern block = colours == null || rgb < 0 ? pattern
                : BlockTypes.get(colours.nearest(rgb).id()).getDefaultState();
            try {
                if (editSession.setBlock(origin.add(x, y, z), block)) {
                    changed[0]++;
                }
            } catch (MaxChangedBlocksException e) {
                failure[0] = e;
            }
        });
        if (failure[0] != null) {
            throw failure[0];
        }
        if (actor instanceof Player player) {
            player.findFreePosition();
        }
        actor.printInfo(TextComponent.of("Built " + file.getName() + " as " + blocks.getSizeX() + "x"
            + blocks.getSizeY() + "x" + blocks.getSizeZ() + " blocks; " + changed[0] + " blocks changed."));
        if (colours != null && !mesh.hasColours()) {
            actor.printInfo(TextComponent.of("The model has no colours that could be read, so only the pattern was used."
                + " An OBJ's .mtl file and textures must be in the models folder too."));
        }
        return changed[0];
    }

    /**
     * The turn that makes the front of a model, which faces south, look at the actor.
     */
    private static double facing(Actor actor) {
        if (!(actor instanceof Player player)) {
            return 0;
        }
        return switch (FacingPlane.cardinalFromYaw(player.getLocation().getYaw())) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    private static void listModels(Actor actor, File dir) {
        File[] files = dir.listFiles((ignored, name) -> {
            int dot = name.lastIndexOf('.');
            return dot > 0 && MeshReader.EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
        });
        if (files == null || files.length == 0) {
            actor.printInfo(TextComponent.of("No models yet. Put OBJ or STL files in " + dir.getAbsolutePath()));
            return;
        }
        Arrays.sort(files);
        actor.printInfo(TextComponent.of("Models (click one to build it):"));
        for (File file : files) {
            String command = "//3dmodel " + file.getName() + " stone";
            actor.print(TextComponent.of("  " + file.getName(), TextColor.YELLOW)
                .clickEvent(ClickEvent.suggestCommand(command))
                .hoverEvent(HoverEvent.showText(TextComponent.of("Click to put " + command + " in your chat box"))));
        }
    }
}
