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

import com.google.common.collect.ImmutableList;
import com.google.common.collect.Lists;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.MaxChangedBlocksException;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.command.util.CommandPermissions;
import com.sk89q.worldedit.command.util.CommandPermissionsConditionGenerator;
import com.sk89q.worldedit.command.util.Logging;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.extent.InputExtent;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.function.GroundFunction;
import com.sk89q.worldedit.function.RegionFunction;
import com.sk89q.worldedit.function.RegionMaskingFilter;
import com.sk89q.worldedit.function.block.ApplySideEffect;
import com.sk89q.worldedit.function.block.BlockReplace;
import com.sk89q.worldedit.function.generator.FloraGenerator;
import com.sk89q.worldedit.function.mask.ExistingBlockMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.MaskIntersection;
import com.sk89q.worldedit.function.mask.NoiseFilter2D;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.function.util.ChangeLimitingFilter;
import com.sk89q.worldedit.function.visitor.LayerVisitor;
import com.sk89q.worldedit.function.visitor.RegionVisitor;
import com.sk89q.worldedit.internal.annotation.Offset;
import com.sk89q.worldedit.internal.annotation.Selection;
import com.sk89q.worldedit.internal.expression.ExpressionException;
import com.sk89q.worldedit.internal.util.TransformUtil;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.PathShapes;
import com.sk89q.worldedit.math.Revolution;
import com.sk89q.worldedit.math.RoadShape;
import com.sk89q.worldedit.math.SurfaceScatter;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.math.convolution.GaussianKernel;
import com.sk89q.worldedit.math.convolution.HeightMap;
import com.sk89q.worldedit.math.convolution.HeightMapFilter;
import com.sk89q.worldedit.math.convolution.SnowHeightMap;
import com.sk89q.worldedit.math.noise.RandomNoise;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.math.transform.Transform;
import com.sk89q.worldedit.regions.ConvexPolyhedralRegion;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.RegionOperationException;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.util.SideEffectSet;
import com.sk89q.worldedit.util.SurfaceFinder;
import com.sk89q.worldedit.util.formatting.component.TextUtils;
import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.TranslatableComponent;
import com.sk89q.worldedit.world.RegenOptions;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldedit.world.block.BaseBlock;
import com.sk89q.worldedit.world.block.BlockTypes;
import com.sk89q.worldedit.world.generation.TreeType;
import org.enginehub.piston.annotation.Command;
import org.enginehub.piston.annotation.CommandContainer;
import org.enginehub.piston.annotation.param.Arg;
import org.enginehub.piston.annotation.param.ArgFlag;
import org.enginehub.piston.annotation.param.Switch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static com.sk89q.worldedit.command.util.Logging.LogMode.ALL;
import static com.sk89q.worldedit.command.util.Logging.LogMode.ORIENTATION_REGION;
import static com.sk89q.worldedit.command.util.Logging.LogMode.REGION;
import static com.sk89q.worldedit.internal.command.CommandUtil.checkCommandArgument;
import static com.sk89q.worldedit.regions.Regions.asFlatRegion;
import static com.sk89q.worldedit.regions.Regions.maximumBlockY;
import static com.sk89q.worldedit.regions.Regions.minimumBlockY;

/**
 * Commands that operate on regions.
 */
@CommandContainer(superTypes = CommandPermissionsConditionGenerator.Registration.class)
public class RegionCommands {

    /** How far above or below a road's path to look for the ground. */
    private static final int ROAD_GROUND_SEARCH = 24;
    /** How deep to fill under a road that runs above the ground. */
    private static final int ROAD_MAX_FILL = 16;

    /**
     * Create a new instance.
     */
    public RegionCommands() {
    }

    @Command(
        name = "/set",
        desc = "Sets all the blocks in the region"
    )
    @CommandPermissions("worldedit.region.set")
    @Logging(REGION)
    public int set(Actor actor, EditSession editSession,
                   @Selection Region region,
                   @Arg(desc = "The pattern of blocks to set")
                       Pattern pattern) {
        RegionFunction set = new BlockReplace(editSession, pattern);
        RegionVisitor visitor = new RegionVisitor(region, set);

        Operations.completeBlindly(visitor);
        List<Component> messages = Lists.newArrayList(visitor.getStatusMessages());
        if (messages.isEmpty()) {
            actor.printInfo(TranslatableComponent.of("worldedit.set.done"));
        } else {
            actor.printInfo(TranslatableComponent.of("worldedit.set.done.verbose", TextUtils.join(messages, TextComponent.of(", "))));
        }

        return visitor.getAffected();
    }

    @Command(
        name = "/line",
        desc = "Draws line segments between cuboid selection corners or convex polyhedral selection vertices",
        descFooter = "Can only be used with a cuboid selection or a convex polyhedral selection"
    )
    @CommandPermissions("worldedit.region.line")
    @Logging(REGION)
    public int line(Actor actor, EditSession editSession,
                    @Selection Region region,
                    @Arg(desc = "The pattern of blocks to place")
                        Pattern pattern,
                    @Arg(desc = "The thickness of the line", def = "0")
                        double thickness,
                    @Switch(name = 'h', desc = "Generate only a shell")
                        boolean shell) throws WorldEditException {
        if (!((region instanceof CuboidRegion) || (region instanceof ConvexPolyhedralRegion))) {
            actor.printError(TranslatableComponent.of("worldedit.line.invalid-type"));
            return 0;
        }
        checkCommandArgument(thickness >= 0, "Thickness must be >= 0");
        WorldEdit.getInstance().checkMaxRadius(thickness);

        List<BlockVector3> vectors;

        if (region instanceof CuboidRegion cuboidRegion) {
            vectors = ImmutableList.of(cuboidRegion.getPos1(), cuboidRegion.getPos2());
        } else {
            ConvexPolyhedralRegion convexRegion = (ConvexPolyhedralRegion) region;
            vectors = ImmutableList.copyOf(convexRegion.getVertices());
        }

        int blocksChanged = editSession.drawLine(pattern, vectors, thickness, !shell);

        actor.printInfo(TranslatableComponent.of("worldedit.line.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/curve",
        desc = "Draws a spline through selected points",
        descFooter = "Can only be used with a convex polyhedral selection"
    )
    @CommandPermissions("worldedit.region.curve")
    @Logging(REGION)
    public int curve(Actor actor, EditSession editSession,
                     @Selection Region region,
                     @Arg(desc = "The pattern of blocks to place")
                         Pattern pattern,
                     @Arg(desc = "The thickness of the curve", def = "0")
                         double thickness,
                     @Switch(name = 'h', desc = "Generate only a shell")
                         boolean shell) throws WorldEditException {
        if (!(region instanceof ConvexPolyhedralRegion cpregion)) {
            actor.printError(TranslatableComponent.of("worldedit.curve.invalid-type"));
            return 0;
        }
        checkCommandArgument(thickness >= 0, "Thickness must be >= 0");
        WorldEdit.getInstance().checkMaxRadius(thickness);

        List<BlockVector3> vectors = new ArrayList<>(cpregion.getVertices());

        int blocksChanged = editSession.drawSpline(pattern, vectors, 0, 0, 0, 10, thickness, !shell);

        actor.printInfo(TranslatableComponent.of("worldedit.curve.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/rope",
        desc = "Hangs a sagging rope between the two corners of a cuboid selection",
        descFooter = "Can only be used with a cuboid selection"
    )
    @CommandPermissions("worldedit.region.rope")
    @Logging(REGION)
    public int rope(Actor actor, EditSession editSession,
                    @Selection Region region,
                    @Arg(desc = "The pattern of blocks to place")
                        Pattern pattern,
                    @Arg(desc = "How much longer than the straight distance the rope is, in percent", def = "10")
                        double extraLength,
                    @Arg(desc = "The width of the rope; more than 1 makes a hanging bridge", def = "1")
                        int width) throws WorldEditException {
        if (!(region instanceof CuboidRegion cuboidRegion)) {
            actor.printError(TranslatableComponent.of("worldedit.rope.invalid-type"));
            return 0;
        }
        checkCommandArgument(extraLength >= 0 && extraLength <= 300, "Extra length must be between 0 and 300");
        checkCommandArgument(width >= 1, "Width must be >= 1");
        WorldEdit.getInstance().checkMaxRadius(width);

        int blocksChanged = setPositions(editSession, pattern,
            PathShapes.rope(cuboidRegion.getPos1(), cuboidRegion.getPos2(), extraLength / 100, width));

        actor.printInfo(TranslatableComponent.of("worldedit.rope.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/spike",
        desc = "Draws a tapering spike between cuboid selection corners or through convex polyhedral selection vertices",
        descFooter = "Can only be used with a cuboid selection or a convex polyhedral selection"
    )
    @CommandPermissions("worldedit.region.spike")
    @Logging(REGION)
    public int spike(Actor actor, EditSession editSession,
                     @Selection Region region,
                     @Arg(desc = "The pattern of blocks to place")
                         Pattern pattern,
                     @Arg(desc = "The radius at the first point")
                         double startRadius,
                     @Arg(desc = "The radius at the last point, or in the middle if a third radius is given")
                         double endRadius,
                     @Arg(desc = "The radius at the last point, making the second radius the middle one", def = "")
                         Double lastRadius,
                     @Switch(name = 'p', desc = "Join the points with straight lines instead of a curve")
                         boolean straight) throws WorldEditException {
        List<BlockVector3> vectors = getPathPoints(region);
        if (vectors == null) {
            actor.printError(TranslatableComponent.of("worldedit.spike.invalid-type"));
            return 0;
        }
        double[] radii = lastRadius == null
            ? new double[] { startRadius, endRadius }
            : new double[] { startRadius, endRadius, lastRadius };
        for (double radius : radii) {
            checkCommandArgument(radius >= 0, "Radii must be >= 0");
            WorldEdit.getInstance().checkMaxRadius(radius);
        }
        checkCommandArgument(vectors.size() >= 2, "At least two points must be selected");

        int blocksChanged = setPositions(editSession, pattern, PathShapes.spike(vectors, radii, straight));

        actor.printInfo(TranslatableComponent.of("worldedit.spike.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/dashes",
        desc = "Draws a dashed line between cuboid selection corners or convex polyhedral selection vertices",
        descFooter = "Can only be used with a cuboid selection or a convex polyhedral selection"
    )
    @CommandPermissions("worldedit.region.dashes")
    @Logging(REGION)
    public int dashes(Actor actor, EditSession editSession,
                      @Selection Region region,
                      @Arg(desc = "The pattern of blocks to place")
                          Pattern pattern,
                      @Arg(desc = "The length of each dash")
                          int dashLength,
                      @Arg(desc = "The length of the gap between dashes")
                          int gapLength,
                      @Switch(name = 'd', desc = "Put a dot in the middle of each gap (gaps of 3 or more)")
                          boolean dots) throws WorldEditException {
        List<BlockVector3> vectors = getPathPoints(region);
        if (vectors == null) {
            actor.printError(TranslatableComponent.of("worldedit.dashes.invalid-type"));
            return 0;
        }
        checkCommandArgument(dashLength >= 1, "Dash length must be >= 1");
        checkCommandArgument(gapLength >= 1, "Gap length must be >= 1");
        checkCommandArgument(vectors.size() >= 2, "At least two points must be selected");

        int blocksChanged = setPositions(editSession, pattern, PathShapes.dashes(vectors, dashLength, gapLength, dots));

        actor.printInfo(TranslatableComponent.of("worldedit.dashes.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/road",
        desc = "Lays a road between cuboid selection corners or through convex polyhedral selection vertices",
        descFooter = "The road follows the ground, cutting into slopes and filling dips.\n"
            + "Can only be used with a cuboid selection or a convex polyhedral selection"
    )
    @CommandPermissions("worldedit.region.road")
    @Logging(REGION)
    public int road(Actor actor, EditSession editSession,
                    @Selection Region region,
                    @Arg(desc = "The pattern of blocks for the road surface")
                        Pattern pattern,
                    @Arg(desc = "The width of the road")
                        int width,
                    @Arg(desc = "How many blocks to clear above the road", def = "3")
                        int clearance,
                    @ArgFlag(name = 'e', desc = "A different pattern for the edges of the road")
                        Pattern edgePattern,
                    @Switch(name = 'f', desc = "Follow the heights of the selected points instead of the ground")
                        boolean flat,
                    @Switch(name = 'p', desc = "Join the points with straight lines instead of a curve")
                        boolean straight) throws WorldEditException {
        List<BlockVector3> vectors = getPathPoints(region);
        if (vectors == null) {
            actor.printError(TranslatableComponent.of("worldedit.road.invalid-type"));
            return 0;
        }
        checkCommandArgument(width >= 1, "Width must be >= 1");
        checkCommandArgument(clearance >= 0 && clearance <= 32, "Clearance must be between 0 and 32");
        checkCommandArgument(vectors.size() >= 2, "At least two points must be selected");
        WorldEdit.getInstance().checkMaxRadius(width);

        Mask ground = new ExistingBlockMask(editSession);
        RoadShape.Ground groundLookup = flat ? null
            : (x, z, guideY) -> SurfaceFinder.find(ground, x, guideY, z, ROAD_GROUND_SEARCH);
        BaseBlock air = BlockTypes.AIR.getDefaultState().toBaseBlock();

        int blocksChanged = 0;
        for (RoadShape.Column column : RoadShape.compute(vectors, width, straight, groundLookup)) {
            Pattern surface = column.edge() && edgePattern != null ? edgePattern : pattern;
            BlockVector3 top = BlockVector3.at(column.x(), column.y(), column.z());
            if (editSession.setBlock(top, surface)) {
                blocksChanged++;
            }
            for (int up = 1; up <= clearance; up++) {
                if (editSession.setBlock(top.add(0, up, 0), air)) {
                    blocksChanged++;
                }
            }
            // Support the road where it runs above the ground.
            for (int down = 1; down <= ROAD_MAX_FILL; down++) {
                BlockVector3 below = top.subtract(0, down, 0);
                if (ground.test(below)) {
                    break;
                }
                if (editSession.setBlock(below, surface)) {
                    blocksChanged++;
                }
            }
        }

        actor.printInfo(TranslatableComponent.of("worldedit.road.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/scatter",
        desc = "Scatters blocks at random on top of the ground in the selection"
    )
    @CommandPermissions("worldedit.region.scatter")
    @Logging(REGION)
    public int scatter(Actor actor, EditSession editSession,
                       @Selection Region region,
                       @Arg(desc = "The pattern of blocks to place")
                           Pattern pattern,
                       @Arg(desc = "The percentage of ground blocks to place a block on", def = "5")
                           double density,
                       @Arg(desc = "The least distance between two placed blocks", def = "0")
                           double spacing) throws WorldEditException {
        List<BlockVector3> positions = pickScatterPositions(editSession, region, density, spacing);

        int blocksChanged = 0;
        for (BlockVector3 position : positions) {
            if (editSession.setBlock(position, pattern)) {
                blocksChanged++;
            }
        }

        actor.printInfo(TranslatableComponent.of("worldedit.scatter.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    @Command(
        name = "/scatterclipboard",
        aliases = { "/scatterclip" },
        desc = "Pastes the clipboard at random places on top of the ground in the selection",
        descFooter = "Each copy is placed as //paste would place it if you stood on that spot."
    )
    @CommandPermissions("worldedit.region.scatter")
    @Logging(REGION)
    public int scatterClipboard(Actor actor, LocalSession session, EditSession editSession,
                                @Selection Region region,
                                @Arg(desc = "The percentage of ground blocks to paste on", def = "1")
                                    double density,
                                @Arg(desc = "The least distance between two copies", def = "5")
                                    double spacing,
                                @Switch(name = 'a', desc = "Skip air blocks")
                                    boolean ignoreAirBlocks,
                                @Switch(name = 'r', desc = "Turn each copy by a random quarter turn")
                                    boolean randomRotation) throws WorldEditException {
        ClipboardHolder holder = session.getClipboard();
        List<BlockVector3> positions = pickScatterPositions(editSession, region, density, spacing);

        Random random = new Random();
        for (BlockVector3 position : positions) {
            ClipboardHolder copy = new ClipboardHolder(holder.getClipboard());
            Transform transform = holder.getTransform();
            if (randomRotation) {
                transform = transform.combine(new AffineTransform().rotateY(90 * random.nextInt(4)));
            }
            copy.setTransform(transform);
            Operations.completeLegacy(copy.createPaste(editSession)
                .to(position)
                .ignoreAirBlocks(ignoreAirBlocks)
                .build());
        }

        actor.printInfo(TranslatableComponent.of("worldedit.scatterclipboard.pasted", TextComponent.of(positions.size())));
        return positions.size();
    }

    @Command(
        name = "/lathe",
        desc = "Sweeps the blocks in the selection into solid rings around a vertical axis through your position",
        descFooter = "Select half a cross-section of a tower, dome or vase and stand at its centre. Unlike //revolve, it leaves no gaps.\n"
            + "Angles are in degrees, starting at east (+X) and turning towards south (+Z)."
    )
    @CommandPermissions("worldedit.region.lathe")
    @Logging(ORIENTATION_REGION)
    public int lathe(Actor actor, LocalSession session, EditSession editSession,
                       @Selection Region region,
                       @Arg(desc = "The angle at which to start", def = "0")
                           double startAngle,
                       @Arg(desc = "The angle at which to stop", def = "360")
                           double endAngle) throws WorldEditException {
        checkCommandArgument(endAngle > startAngle, "The end angle must be greater than the start angle");
        BlockVector3 axis = session.getPlacementPosition(actor);

        Map<BlockVector3, BaseBlock> profile = new LinkedHashMap<>();
        int reach = 0;
        for (BlockVector3 position : region) {
            BaseBlock block = editSession.getFullBlock(position);
            if (!block.getBlockType().getMaterial().isAir()) {
                profile.put(position, block);
                reach = Math.max(reach, (int) Math.ceil(Math.hypot(position.x() - axis.x(), position.z() - axis.z())));
            }
        }
        WorldEdit.getInstance().checkMaxRadius(reach);

        int blocksChanged = 0;
        Map<BlockVector3, BaseBlock> revolved = Revolution.revolve(profile, axis.x(), axis.z(), startAngle, endAngle);
        for (Map.Entry<BlockVector3, BaseBlock> entry : revolved.entrySet()) {
            if (editSession.setBlock(entry.getKey(), entry.getValue())) {
                blocksChanged++;
            }
        }

        actor.printInfo(TranslatableComponent.of("worldedit.lathe.changed", TextComponent.of(blocksChanged)));
        return blocksChanged;
    }

    /**
     * Pick random spots just above the ground in a region.
     */
    private static List<BlockVector3> pickScatterPositions(EditSession editSession, Region region,
                                                           double density, double spacing) {
        checkCommandArgument(density > 0 && density <= 100, "Density must be above 0 and at most 100");
        checkCommandArgument(spacing >= 0, "Spacing must be >= 0");

        Mask ground = new ExistingBlockMask(editSession);
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        List<BlockVector3> candidates = new ArrayList<>();
        for (int x = min.x(); x <= max.x(); x++) {
            for (int z = min.z(); z <= max.z(); z++) {
                for (int y = max.y(); y >= min.y(); y--) {
                    BlockVector3 position = BlockVector3.at(x, y, z);
                    if (region.contains(position) && ground.test(position)) {
                        // Only the top block of a column counts, and only if there is room above it.
                        if (!ground.test(position.add(0, 1, 0))) {
                            candidates.add(position.add(0, 1, 0));
                        }
                        break;
                    }
                }
            }
        }
        return SurfaceScatter.pick(candidates, density / 100, spacing, new Random());
    }

    private static List<BlockVector3> getPathPoints(Region region) {
        if (region instanceof CuboidRegion cuboidRegion) {
            return ImmutableList.of(cuboidRegion.getPos1(), cuboidRegion.getPos2());
        } else if (region instanceof ConvexPolyhedralRegion convexRegion) {
            return ImmutableList.copyOf(convexRegion.getVertices());
        }
        return null;
    }

    private static int setPositions(EditSession editSession, Pattern pattern, Set<BlockVector3> positions)
            throws MaxChangedBlocksException {
        int affected = 0;
        for (BlockVector3 position : positions) {
            if (editSession.setBlock(position, pattern)) {
                affected++;
            }
        }
        return affected;
    }

    @Command(
        name = "/replace",
        aliases = { "/re", "/rep" },
        desc = "Replace all blocks in the selection with another"
    )
    @CommandPermissions("worldedit.region.replace")
    @Logging(REGION)
    public int replace(Actor actor, EditSession editSession, @Selection Region region,
                       @Arg(desc = "The mask representing blocks to replace", def = "")
                           Mask from,
                       @Arg(desc = "The pattern of blocks to replace with")
                           Pattern to) throws WorldEditException {
        if (from == null) {
            from = new ExistingBlockMask(editSession);
        }
        int affected = editSession.replaceBlocks(region, from, to);
        actor.printInfo(TranslatableComponent.of("worldedit.replace.replaced", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/overlay",
        desc = "Set a block on top of blocks in the region"
    )
    @CommandPermissions("worldedit.region.overlay")
    @Logging(REGION)
    public int overlay(Actor actor, EditSession editSession, @Selection Region region,
                       @Arg(desc = "The pattern of blocks to overlay")
                           Pattern pattern) throws WorldEditException {
        int affected = editSession.overlayCuboidBlocks(region, pattern);
        actor.printInfo(TranslatableComponent.of("worldedit.overlay.overlaid", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/center",
        aliases = { "/middle" },
        desc = "Set the center block(s)"
    )
    @Logging(REGION)
    @CommandPermissions("worldedit.region.center")
    public int center(Actor actor, EditSession editSession, @Selection Region region,
                      @Arg(desc = "The pattern of blocks to set")
                          Pattern pattern) throws WorldEditException {
        int affected = editSession.center(region, pattern);
        actor.printInfo(TranslatableComponent.of("worldedit.center.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/naturalize",
        desc = "3 layers of dirt on top then rock below"
    )
    @CommandPermissions("worldedit.region.naturalize")
    @Logging(REGION)
    public int naturalize(Actor actor, EditSession editSession, @Selection Region region) throws WorldEditException {
        int affected = editSession.naturalizeCuboidBlocks(region);
        actor.printInfo(TranslatableComponent.of("worldedit.naturalize.naturalized", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/walls",
        desc = "Build the four sides of the selection"
    )
    @CommandPermissions("worldedit.region.walls")
    @Logging(REGION)
    public int walls(Actor actor, EditSession editSession, @Selection Region region,
                     @Arg(desc = "The pattern of blocks to set")
                         Pattern pattern) throws WorldEditException {
        int affected = editSession.makeWalls(region, pattern);
        actor.printInfo(TranslatableComponent.of("worldedit.walls.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/faces",
        aliases = { "/outline" },
        desc = "Build the walls, ceiling, and floor of a selection"
    )
    @CommandPermissions("worldedit.region.faces")
    @Logging(REGION)
    public int faces(Actor actor, EditSession editSession, @Selection Region region,
                     @Arg(desc = "The pattern of blocks to set")
                         Pattern pattern) throws WorldEditException {
        int affected = editSession.makeFaces(region, pattern);
        actor.printInfo(TranslatableComponent.of("worldedit.faces.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/smooth",
        desc = "Smooth the elevation in the selection",
        descFooter = "Example: '//smooth 1 grass_block,dirt,stone' would only smooth natural surface terrain."
    )
    @CommandPermissions("worldedit.region.smooth")
    @Logging(REGION)
    public int smooth(Actor actor, EditSession editSession, @Selection Region region,
                      @Arg(desc = "# of iterations to perform", def = "1")
                          int iterations,
                      @Arg(desc = "The mask of blocks to use as the height map", def = "")
                          Mask mask) throws WorldEditException {
        HeightMap heightMap = new HeightMap(editSession, region, mask);
        HeightMapFilter filter = new HeightMapFilter(new GaussianKernel(5, 1.0));
        int affected = heightMap.applyFilter(filter, iterations);
        actor.printInfo(TranslatableComponent.of("worldedit.smooth.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/snowsmooth",
        desc = "Smooth the elevation in the selection with snow layers",
        descFooter = "Example: '//snowsmooth 1 -m snow_block,snow' would only smooth snow terrain."
    )
    @CommandPermissions("worldedit.region.snowsmooth")
    @Logging(REGION)
    public int snowSmooth(Actor actor, EditSession editSession, @Selection Region region,
                          @Arg(desc = "# of iterations to perform", def = "1")
                              int iterations,
                          @ArgFlag(name = 'l', desc = "Set the amount of snow blocks under the snow", def = "1")
                              int snowBlockCount,
                          @ArgFlag(name = 'm', desc = "The mask of blocks to use as the height map")
                              Mask mask) throws WorldEditException {
        SnowHeightMap heightMap = new SnowHeightMap(editSession, region, mask);
        HeightMapFilter filter = new HeightMapFilter(new GaussianKernel(5, 1.0));
        float[] changed = heightMap.applyFilter(filter, iterations);
        int affected = heightMap.applyChanges(changed, snowBlockCount);
        actor.printInfo(TranslatableComponent.of("worldedit.snowsmooth.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/move",
        desc = "Move the contents of the selection"
    )
    @CommandPermissions("worldedit.region.move")
    @Logging(ORIENTATION_REGION)
    public int move(Actor actor, World world, EditSession editSession, LocalSession session,
                    @Selection Region region,
                    @Arg(desc = "number of times to apply the offset", def = "1")
                        int multiplier,
                    @Arg(desc = "The offset to move", def = Offset.FORWARD)
                    @Offset
                        BlockVector3 offset,
                    @Arg(desc = "The pattern of blocks to leave", def = "air")
                        Pattern replace,
                    @Switch(name = 's', desc = "Shift the selection to the target location")
                        boolean moveSelection,
                    @Switch(name = 'a', desc = "Ignore air blocks")
                        boolean ignoreAirBlocks,
                    @Switch(name = 'e', desc = "Also copy entities")
                        boolean copyEntities,
                    @Switch(name = 'b', desc = "Also copy biomes")
                        boolean copyBiomes,
                    @ArgFlag(name = 'm', desc = "Set the include mask, non-matching blocks become air")
                        Mask mask) throws WorldEditException {
        checkCommandArgument(multiplier >= 1, "Multiplier must be >= 1");

        Mask combinedMask;
        if (ignoreAirBlocks) {
            if (mask == null) {
                combinedMask = new ExistingBlockMask(editSession);
            } else {
                combinedMask = new MaskIntersection(mask, new ExistingBlockMask(editSession));
            }
        } else {
            combinedMask = mask;
        }

        int affected = editSession.moveRegion(region, offset, multiplier, copyEntities, copyBiomes, combinedMask, replace);

        if (moveSelection) {
            try {
                region.shift(offset.multiply(multiplier));

                session.getRegionSelector(world).learnChanges();
                session.getRegionSelector(world).explainRegionAdjust(actor, session);
            } catch (RegionOperationException e) {
                actor.printError(e.getRichMessage());
            }
        }

        actor.printInfo(TranslatableComponent.of("worldedit.move.moved", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/stack",
        desc = "Repeat the contents of the selection"
    )
    @CommandPermissions("worldedit.region.stack")
    @Logging(ORIENTATION_REGION)
    public int stack(Actor actor, World world, EditSession editSession, LocalSession session,
                     @Selection Region region,
                     @Arg(desc = "# of copies to stack", def = "1")
                         int count,
                     @Arg(desc = "How far to move the contents each stack", def = Offset.FORWARD)
                     @Offset
                         BlockVector3 offset,
                     @Switch(name = 's', desc = "Shift the selection to the last stacked copy")
                         boolean moveSelection,
                     @Switch(name = 'a', desc = "Ignore air blocks")
                         boolean ignoreAirBlocks,
                     @Switch(name = 'e', desc = "Also copy entities")
                         boolean copyEntities,
                     @Switch(name = 'b', desc = "Also copy biomes")
                         boolean copyBiomes,
                     @Switch(name = 'r', desc = "Use block units")
                        boolean blockUnits,
                     @ArgFlag(name = 'm', desc = "Set the include mask, non-matching blocks become air")
                         Mask mask) throws WorldEditException {
        checkCommandArgument(count >= 1, "Count must be >= 1");

        Mask combinedMask;
        if (ignoreAirBlocks) {
            if (mask == null) {
                combinedMask = new ExistingBlockMask(editSession);
            } else {
                combinedMask = new MaskIntersection(mask, new ExistingBlockMask(editSession));
            }
        } else {
            combinedMask = mask;
        }

        int affected;
        if (blockUnits) {
            affected = editSession.stackRegionBlockUnits(region, offset, count, copyEntities, copyBiomes, combinedMask);
        } else {
            affected = editSession.stackCuboidRegion(region, offset, count, copyEntities, copyBiomes, combinedMask);
        }

        if (moveSelection) {
            try {
                final BlockVector3 size = region.getMaximumPoint().subtract(region.getMinimumPoint()).add(1, 1, 1);

                final BlockVector3 shiftSize = blockUnits ? offset : offset.multiply(size);
                final BlockVector3 shiftVector = shiftSize.multiply(count);
                region.shift(shiftVector);

                session.getRegionSelector(world).learnChanges();
                session.getRegionSelector(world).explainRegionAdjust(actor, session);
            } catch (RegionOperationException e) {
                actor.printError(e.getRichMessage());
            }
        }

        actor.printInfo(TranslatableComponent.of("worldedit.stack.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/regen",
        desc = "Regenerates the contents of the selection"
    )
    @CommandPermissions("worldedit.regen")
    @Logging(REGION)
    void regenerate(Actor actor, World world, LocalSession session, EditSession editSession,
                    @Selection Region region,
                    @Arg(desc = "The seed to regenerate with, otherwise uses world seed", def = "")
                        Long seed,
                    @Switch(name = 'b', desc = "Regenerate biomes as well")
                        boolean regenBiomes,
                    @Switch(name = 'c', desc = "Regenerate to the clipboard")
                        boolean toClipboard) throws WorldEditException {
        Mask mask = session.getMask();
        boolean success;
        try {
            session.setMask(null);
            RegenOptions options = RegenOptions.builder()
                .seed(seed)
                .regenBiomes(regenBiomes)
                .build();
            Extent outputExtent = editSession;
            BlockArrayClipboard clipboard = null;
            if (toClipboard) {
                clipboard = new BlockArrayClipboard(region);
                clipboard.setOrigin(session.getPlacementPosition(actor));
                outputExtent = clipboard;
            }
            success = world.regenerate(region, outputExtent, options);
            if (success && toClipboard) {
                session.setClipboard(new ClipboardHolder(clipboard));
            }
        } finally {
            session.setMask(mask);
        }
        if (success) {
            actor.printInfo(TranslatableComponent.of("worldedit.regen.regenerated"));
        } else {
            actor.printError(TranslatableComponent.of("worldedit.regen.failed"));
        }
    }

    @Command(
        name = "/deform",
        desc = "Deforms a selected region with an expression",
        descFooter =
            """
            The expression is executed for each block and is expected
            to modify the variables x, y and z to point to a new block
            to fetch. For details, see https://ehub.to/we/expr
            """
    )
    @CommandPermissions("worldedit.region.deform")
    @Logging(ALL)
    public int deform(Actor actor, LocalSession session, EditSession editSession,
                      @Selection Region region,
                      @Arg(desc = "The expression to use", variable = true)
                          List<String> expression,
                      @Switch(name = 'r', desc = "Use the game's coordinate origin")
                          boolean useRawCoords,
                      @Switch(name = 'o', desc = "Use the placement's coordinate origin")
                          boolean offsetPlacement,
                      @Switch(name = 'c', desc = "Use the selection's center as origin")
                          boolean offsetCenter,
                      @Switch(name = 'l', desc = "Fetch from the clipboard instead of the world")
                          boolean useClipboard) throws WorldEditException {
        final Transform targetTransform = TransformUtil.createTransformForExpressionCommand(actor, session, region, useRawCoords, offsetPlacement, offsetCenter);

        final InputExtent sourceExtent;
        final Transform sourceTransform;
        if (useClipboard) {
            final Clipboard clipboard = session.getClipboard().getClipboard();
            sourceExtent = clipboard;

            final Vector3 clipboardMin = clipboard.getMinimumPoint().toVector3();
            final Vector3 clipboardMax = clipboard.getMaximumPoint().toVector3();

            sourceTransform = TransformUtil.createTransformForExpressionCommand(useRawCoords, offsetPlacement, offsetCenter, clipboardMin, clipboardMax, clipboardMin);
        } else {
            sourceExtent = editSession.getWorld();
            sourceTransform = targetTransform;
        }

        try {
            final int affected = editSession.deformRegion(region, targetTransform, String.join(" ", expression), session.getTimeout(), sourceExtent, sourceTransform);
            if (actor instanceof Player player) {
                player.findFreePosition();
            }
            actor.printInfo(TranslatableComponent.of("worldedit.deform.deformed", TextComponent.of(affected)));
            return affected;
        } catch (ExpressionException e) {
            actor.printError(TextComponent.of(e.getMessage()));
            return 0;
        }
    }

    @Command(
        name = "/hollow",
        desc = "Hollows out the object contained in this selection",
        descFooter = "Thickness is measured in manhattan distance."
    )
    @CommandPermissions("worldedit.region.hollow")
    @Logging(REGION)
    public int hollow(Actor actor, EditSession editSession,
                      @Selection Region region,
                      @Arg(desc = "Thickness of the shell to leave", def = "0")
                          int thickness,
                      @Arg(desc = "The pattern of blocks to replace the hollowed area with", def = "air")
                          Pattern pattern) throws WorldEditException {
        checkCommandArgument(thickness >= 0, "Thickness must be >= 0");

        int affected = editSession.hollowOutRegion(region, thickness, pattern);
        actor.printInfo(TranslatableComponent.of("worldedit.hollow.changed", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/forest",
        desc = "Make a forest within the region"
    )
    @CommandPermissions("worldedit.region.forest")
    @Logging(REGION)
    public int forest(Actor actor, EditSession editSession, @Selection Region region,
                      @Arg(desc = "The type of tree to place", def = "tree")
                          TreeType type,
                      @Arg(desc = "The density of the forest", def = "5")
                          double density) throws WorldEditException {
        checkCommandArgument(0 <= density && density <= 100, "Density must be in [0, 100]");
        int affected = editSession.makeForest(region, density / 100, type);
        actor.printInfo(TranslatableComponent.of("worldedit.forest.created", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/flora",
        desc = "Make flora within the region"
    )
    @CommandPermissions("worldedit.region.flora")
    @Logging(REGION)
    public int flora(Actor actor, EditSession editSession, @Selection Region region,
                     @Arg(desc = "The density of the forest", def = "5")
                         double density) throws WorldEditException {
        checkCommandArgument(0 <= density && density <= 100, "Density must be in [0, 100]");
        density = density / 100;
        FloraGenerator generator = new FloraGenerator(editSession);
        GroundFunction ground = new GroundFunction(new ExistingBlockMask(editSession), generator);
        LayerVisitor visitor = new LayerVisitor(asFlatRegion(region), minimumBlockY(region), maximumBlockY(region), ground);
        visitor.setMask(new NoiseFilter2D(new RandomNoise(), density));
        Operations.completeLegacy(visitor);

        int affected = ground.getAffected();
        actor.printInfo(TranslatableComponent.of("worldedit.flora.created", TextComponent.of(affected)));
        return affected;
    }

    @Command(
        name = "/update",
        desc = "Apply side effects to your selection"
    )
    @CommandPermissions("worldedit.update")
    void update(Actor actor, LocalSession session, World injectedWorld,
                @Arg(desc = "The side effects", def = "")
                SideEffectSet sideEffectSet) throws WorldEditException {
        if (sideEffectSet == null) {
            // Use defaults if none supplied.
            sideEffectSet = SideEffectSet.defaults();
        }
        RegionFunction apply = new ApplySideEffect(injectedWorld, sideEffectSet);
        if (session.getMask() != null) {
            apply = new RegionMaskingFilter(session.getMask(), apply);
        }
        if (session.getBlockChangeLimit() >= 0) {
            // Only apply limits if one is set.
            apply = new ChangeLimitingFilter(session.getBlockChangeLimit(), apply);
        }

        RegionVisitor visitor = new RegionVisitor(session.getSelection(injectedWorld), apply);
        Operations.complete(visitor);

        actor.printInfo(TranslatableComponent.of("worldedit.update"));
    }
}
