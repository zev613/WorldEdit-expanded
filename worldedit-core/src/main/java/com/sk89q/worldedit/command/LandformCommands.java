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
import com.sk89q.worldedit.command.argument.HintedArguments;
import com.sk89q.worldedit.command.util.CommandPermissions;
import com.sk89q.worldedit.command.util.CommandPermissionsConditionGenerator;
import com.sk89q.worldedit.command.util.CrosshairPlacement;
import com.sk89q.worldedit.command.util.Logging;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.function.generator.nature.CaveGenerator;
import com.sk89q.worldedit.function.generator.nature.LandformGenerator;
import com.sk89q.worldedit.function.generator.nature.LandformModel;
import com.sk89q.worldedit.function.generator.nature.NatureModel;
import com.sk89q.worldedit.function.generator.shape.ShapeFlags;
import com.sk89q.worldedit.function.generator.shape.ShapeParameter;
import com.sk89q.worldedit.function.generator.shape.ShapeParameters;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.internal.annotation.Selection;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.util.Direction;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockTypes;
import com.sk89q.worldedit.world.registry.BlockMaterial;
import org.enginehub.piston.annotation.Command;
import org.enginehub.piston.annotation.CommandContainer;
import org.enginehub.piston.annotation.param.Arg;
import org.enginehub.piston.annotation.param.ArgFlag;
import org.enginehub.piston.annotation.param.Switch;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static com.google.common.base.Preconditions.checkNotNull;
import static com.sk89q.worldedit.command.util.Logging.LogMode.PLACEMENT;
import static com.sk89q.worldedit.command.util.Logging.LogMode.REGION;

/**
 * Whole pieces of terrain: mountains, mesas, floating islands, dunes and caves.
 */
@CommandContainer(superTypes = CommandPermissionsConditionGenerator.Registration.class)
public class LandformCommands {

    /**
     * The most blocks one landform may have.
     */
    private static final long MAX_BLOCKS = 8_000_000;

    /**
     * How far down {@code -g} looks for the ground.
     */
    private static final int MAX_GROUND_DEPTH = 64;

    private static final String TOP_DESCRIPTION = "The pattern for the top block of each column";
    private static final String GROUND_DESCRIPTION = "Fill down to the ground where it is lower than you";

    private final WorldEdit worldEdit;

    /**
     * Create a new instance.
     *
     * @param worldEdit reference to WorldEdit
     */
    public LandformCommands(WorldEdit worldEdit) {
        checkNotNull(worldEdit);
        this.worldEdit = worldEdit;
    }

    /**
     * Makes a landform from its width, settings and seed.
     */
    @FunctionalInterface
    private interface Generator {
        LandformModel generate(int width, ShapeParameters parameters, long seed);
    }

    /**
     * What was typed for one landform.
     *
     * @param pattern the main pattern
     * @param width the width
     * @param settings the settings, with any flags typed after them
     * @param top the pattern for the surface, or null
     * @param hollow whether to build only the outer layer
     * @param ground whether to fill down to the ground
     * @param atCrosshair whether to build where the player aims
     */
    private record Request(Pattern pattern, int width, List<HintedArguments.SettingWord> settings, String top,
                           boolean hollow, boolean ground, boolean atCrosshair) {
    }

    private static long seed(ShapeParameters parameters) {
        long seed = Math.round(parameters.get("seed"));
        return seed < 0 ? ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE) : seed;
    }

    private int build(Actor actor, World world, LocalSession session, EditSession editSession, Request request,
                      String what, String switches, List<ShapeParameter> settings, Generator generator)
            throws WorldEditException {
        ShapeParameters parameters;
        ShapeFlags flags;
        try {
            // flags typed after the settings end up in the settings list, so pick them out here
            flags = ShapeFlags.parse(HintedArguments.strings(request.settings(), HintedArguments.SettingWord::value),
                switches, "", "t");
            parameters = ShapeParameters.parse(settings, flags.remaining());
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        }
        worldEdit.checkMaxRadius(request.width() / 2.0);
        boolean hollow = request.hollow() || flags.has('h');
        boolean ground = request.ground() || flags.has('g');
        long seed = seed(parameters);
        LandformModel model;
        try {
            model = generator.generate(request.width(), parameters, seed);
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        }
        long blocks = model.count(hollow);
        if (blocks > MAX_BLOCKS) {
            actor.printError(TextComponent.of("That would be " + blocks + " blocks; at most " + MAX_BLOCKS
                + " can be built at once. Make it smaller" + (hollow || switches.indexOf('h') < 0 ? "."
                    : ", or hollow with -h.")));
            return 0;
        }
        String topText = flags.text('t', request.top() == null ? "" : request.top());
        Pattern top = request.pattern();
        if (!topText.isEmpty()) {
            ParserContext context = new ParserContext();
            context.setActor(actor);
            context.setWorld(world);
            context.setExtent(editSession);
            context.setSession(session);
            top = worldEdit.getPatternFactory().parseFromInput(topText, context);
        }

        BlockVector3 origin = CrosshairPlacement.placement(session, actor, request.atCrosshair() || flags.has('c'));
        int changed = place(editSession, model, origin, request.pattern(), top, hollow);
        if (ground) {
            changed += fillToGround(editSession, model, origin, request.pattern(), world.getMinY());
        }
        if (actor instanceof Player player) {
            player.findFreePosition();
        }
        int height = model.highestY() - model.lowestY() + 1;
        actor.printInfo(TextComponent.of("Generated " + (hollow ? "a hollow " : "a ") + what + " " + request.width()
            + " wide and " + height + " tall (seed " + seed + "): " + changed + " blocks changed."));
        if (origin.y() + model.highestY() > world.getMaxY() || origin.y() + model.lowestY() < world.getMinY()) {
            actor.printInfo(TextComponent.of("Part of it is outside the world's height limits and was cut off."));
        }
        return changed;
    }

    private static int place(EditSession editSession, LandformModel model, BlockVector3 origin, Pattern pattern,
                             Pattern top, boolean hollow) throws MaxChangedBlocksException {
        int[] changed = new int[1];
        MaxChangedBlocksException[] failure = new MaxChangedBlocksException[1];
        model.forEach(hollow, (x, y, z, surface) -> {
            if (failure[0] != null) {
                return;
            }
            try {
                if (editSession.setBlock(origin.add(x, y, z), surface ? top : pattern)) {
                    changed[0]++;
                }
            } catch (MaxChangedBlocksException e) {
                failure[0] = e;
            }
        });
        if (failure[0] != null) {
            throw failure[0];
        }
        return changed[0];
    }

    /**
     * Extend each column down to the first solid block, if there is one within reach.
     */
    private static int fillToGround(EditSession editSession, LandformModel model, BlockVector3 origin,
                                    Pattern pattern, int minY) throws MaxChangedBlocksException {
        int changed = 0;
        for (int x = model.getMin(); x <= model.getMax(); x++) {
            for (int z = model.getMin(); z <= model.getMax(); z++) {
                if (!model.hasColumn(x, z)) {
                    continue;
                }
                int depth = 1;
                while (depth <= MAX_GROUND_DEPTH && origin.y() - depth >= minY
                    && !editSession.getBlock(origin.add(x, -depth, z)).getBlockType().getMaterial().isSolid()) {
                    depth++;
                }
                if (depth > MAX_GROUND_DEPTH || origin.y() - depth < minY) {
                    continue;
                }
                for (int i = 1; i < depth; i++) {
                    if (editSession.setBlock(origin.add(x, -i, z), pattern)) {
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    @Command(
        name = "/mountain",
        desc = "Generates a mountain standing on your position",
        descFooter = "The width is the blocks across; without a height it is half as tall as wide. "
            + "-t <pattern> covers it, e.g. //mountain stone,andesite 80 50 -t snow_block. "
            + "The same seed gives the same mountain. //hmountain makes it hollow."
    )
    @CommandPermissions("worldedit.generation.mountain")
    @Logging(PLACEMENT)
    public int mountain(Actor actor, World world, LocalSession session, EditSession editSession,
                        @Arg(desc = "The pattern of blocks to build with")
                            Pattern pattern,
                        @Arg(desc = "The width in blocks")
                            int width,
                        @Arg(desc = "Height, then settings: roughness (0-1), seed; numbers in order or name=value",
                            def = "", variable = true)
                            List<HintedArguments.SettingWord> settings,
                        @ArgFlag(name = 't', desc = TOP_DESCRIPTION)
                            String top,
                        @Switch(name = 'h', desc = "Make it hollow")
                            boolean hollow,
                        @Switch(name = 'g', desc = GROUND_DESCRIPTION)
                            boolean ground,
                        @Switch(name = 'c', desc = CrosshairPlacement.FLAG_DESCRIPTION)
                            boolean atCrosshair) throws WorldEditException {
        return build(actor, world, session, editSession,
            new Request(pattern, width, settings, top, hollow, ground, atCrosshair),
            "mountain", "hgc", LandformGenerator.MOUNTAIN, LandformGenerator::mountain);
    }

    @Command(
        name = "/hmountain",
        desc = "Generates a hollow mountain standing on your position",
        descFooter = "Like //mountain, but only the outer layer. Example: //hmountain stone 80 50"
    )
    @CommandPermissions("worldedit.generation.mountain")
    @Logging(PLACEMENT)
    public int hollowMountain(Actor actor, World world, LocalSession session, EditSession editSession,
                              @Arg(desc = "The pattern of blocks to build with")
                                  Pattern pattern,
                              @Arg(desc = "The width in blocks")
                                  int width,
                              @Arg(desc = "Height, then settings: roughness (0-1), seed; numbers in order or name=value",
                                  def = "", variable = true)
                                  List<HintedArguments.SettingWord> settings,
                              @ArgFlag(name = 't', desc = TOP_DESCRIPTION)
                                  String top,
                              @Switch(name = 'g', desc = GROUND_DESCRIPTION)
                                  boolean ground,
                              @Switch(name = 'c', desc = CrosshairPlacement.FLAG_DESCRIPTION)
                                  boolean atCrosshair) throws WorldEditException {
        return build(actor, world, session, editSession,
            new Request(pattern, width, settings, top, true, ground, atCrosshair),
            "mountain", "hgc", LandformGenerator.MOUNTAIN, LandformGenerator::mountain);
    }

    @Command(
        name = "/mesa",
        desc = "Generates a flat-topped mesa with stepped cliffs, standing on your position",
        descFooter = "The width is the blocks across; without a height it is a third as tall as wide. "
            + "Example: //mesa #gradient[terracotta,orange_terracotta,red_sandstone] 60 25 terraces=4"
    )
    @CommandPermissions("worldedit.generation.mesa")
    @Logging(PLACEMENT)
    public int mesa(Actor actor, World world, LocalSession session, EditSession editSession,
                    @Arg(desc = "The pattern of blocks to build with")
                        Pattern pattern,
                    @Arg(desc = "The width in blocks")
                        int width,
                    @Arg(desc = "Height, then settings: terraces, roughness (0-1), seed; numbers in order or name=value",
                        def = "", variable = true)
                        List<HintedArguments.SettingWord> settings,
                    @ArgFlag(name = 't', desc = TOP_DESCRIPTION)
                        String top,
                    @Switch(name = 'h', desc = "Make it hollow")
                        boolean hollow,
                    @Switch(name = 'g', desc = GROUND_DESCRIPTION)
                        boolean ground,
                    @Switch(name = 'c', desc = CrosshairPlacement.FLAG_DESCRIPTION)
                        boolean atCrosshair) throws WorldEditException {
        return build(actor, world, session, editSession,
            new Request(pattern, width, settings, top, hollow, ground, atCrosshair),
            "mesa", "hgc", LandformGenerator.MESA, LandformGenerator::mesa);
    }

    @Command(
        name = "/island",
        aliases = { "/floatingisland" },
        desc = "Generates a floating island under your feet",
        descFooter = "The width is the blocks across; without a height it is half as tall as wide, most of it "
            + "below you. Example: //island stone 50 30 hills=0.8 -t grass_block"
    )
    @CommandPermissions("worldedit.generation.island")
    @Logging(PLACEMENT)
    public int island(Actor actor, World world, LocalSession session, EditSession editSession,
                      @Arg(desc = "The pattern of blocks to build with")
                          Pattern pattern,
                      @Arg(desc = "The width in blocks")
                          int width,
                      @Arg(desc = "Height, then settings: hills (0-1), roughness (0-1), seed; numbers in order or name=value",
                          def = "", variable = true)
                          List<HintedArguments.SettingWord> settings,
                      @ArgFlag(name = 't', desc = TOP_DESCRIPTION)
                          String top,
                      @Switch(name = 'h', desc = "Make it hollow")
                          boolean hollow,
                      @Switch(name = 'c', desc = CrosshairPlacement.FLAG_DESCRIPTION)
                          boolean atCrosshair) throws WorldEditException {
        return build(actor, world, session, editSession,
            new Request(pattern, width, settings, top, hollow, false, atCrosshair),
            "floating island", "hc", LandformGenerator.ISLAND, LandformGenerator::island);
    }

    @Command(
        name = "/dunes",
        aliases = { "/dune" },
        desc = "Generates a field of sand dunes around your position",
        descFooter = "The width is the blocks across; without a height the dunes are a sixteenth as tall. "
            + "Direction is where the wind blows to, in degrees clockwise from north. "
            + "Example: //dunes sand 100 8 spacing=40 direction=45"
    )
    @CommandPermissions("worldedit.generation.dunes")
    @Logging(PLACEMENT)
    public int dunes(Actor actor, World world, LocalSession session, EditSession editSession,
                     @Arg(desc = "The pattern of blocks to build with")
                         Pattern pattern,
                     @Arg(desc = "The width in blocks")
                         int width,
                     @Arg(desc = "Height, then settings: spacing, direction, seed; numbers in order or name=value",
                         def = "", variable = true)
                         List<HintedArguments.SettingWord> settings,
                     @ArgFlag(name = 't', desc = TOP_DESCRIPTION)
                         String top,
                     @Switch(name = 'g', desc = GROUND_DESCRIPTION)
                         boolean ground,
                     @Switch(name = 'c', desc = CrosshairPlacement.FLAG_DESCRIPTION)
                         boolean atCrosshair) throws WorldEditException {
        return build(actor, world, session, editSession,
            new Request(pattern, width, settings, top, false, ground, atCrosshair),
            "dune field", "gc", LandformGenerator.DUNES, LandformGenerator::dunes);
    }

    @Command(
        name = "/cave",
        aliases = { "/caves" },
        desc = "Carves connected caves through the selection",
        descFooter = "Leaves bedrock, liquids and the rock touching liquids alone, so caves don't flood. "
            + "Example: //cave 4 tunnels=10 caverns=0.5 spikes=0.2. The same seed gives the same caves."
    )
    @CommandPermissions("worldedit.region.cave")
    @Logging(REGION)
    public int cave(Actor actor, EditSession editSession,
                    @Selection Region region,
                    @Arg(desc = "Settings: radius, tunnels, caverns (0-1), spikes (0-1), seed; numbers in order or name=value",
                        def = "", variable = true)
                        List<HintedArguments.SettingWord> settings) throws WorldEditException {
        BlockVector3 min = region.getMinimumPoint();
        long seed;
        NatureModel model;
        try {
            ShapeParameters parameters = ShapeParameters.parse(CaveGenerator.PARAMETERS,
                HintedArguments.strings(settings, HintedArguments.SettingWord::value));
            seed = seed(parameters);
            model = CaveGenerator.generate(region.getWidth(), region.getHeight(), region.getLength(), parameters, seed,
                (x, y, z) -> editSession.getBlock(min.add(x, y, z)).getBlockType().getMaterial().isSolid());
        } catch (IllegalArgumentException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        }
        BlockState air = BlockTypes.AIR.getDefaultState();
        int[] changed = new int[1];
        MaxChangedBlocksException[] failure = new MaxChangedBlocksException[1];
        model.forEach((x, y, z, ignored) -> {
            BlockVector3 position = min.add(x, y, z);
            if (failure[0] != null || !region.contains(position) || !canCarve(editSession, position)) {
                return;
            }
            try {
                if (editSession.setBlock(position, air)) {
                    changed[0]++;
                }
            } catch (MaxChangedBlocksException e) {
                failure[0] = e;
            }
        });
        if (failure[0] != null) {
            throw failure[0];
        }
        actor.printInfo(TextComponent.of("Carved caves (seed " + seed + "): " + changed[0] + " blocks changed."));
        return changed[0];
    }

    private static boolean canCarve(EditSession editSession, BlockVector3 position) {
        BlockState block = editSession.getBlock(position);
        BlockMaterial material = block.getBlockType().getMaterial();
        if (material.isAir() || material.isLiquid() || block.getBlockType() == BlockTypes.BEDROCK) {
            return false;
        }
        for (Direction direction : Direction.valuesOf(Direction.Flag.CARDINAL | Direction.Flag.UPRIGHT)) {
            BlockState neighbour = editSession.getBlock(position.add(direction.toBlockVector()));
            if (neighbour.getBlockType().getMaterial().isLiquid()) {
                return false;
            }
        }
        return true;
    }
}
