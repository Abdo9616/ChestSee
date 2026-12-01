package com.chestsee;

import com.chestsee.command.ChestSeeCommand;
import com.chestsee.config.ChestSeeConfig;
import com.chestsee.log.LogMaintenance;
import com.chestsee.permission.ChestSeePermissions;
import com.chestsee.util.ContainerType;
import com.chestsee.util.Utils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.*;

@Mod(ChestSee.MOD_ID)
public class ChestSee {
	public static final String MOD_ID = "chestsee";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final Map<UUID, Tracked> clickedContainers = new HashMap<>();
	private static final Map<UUID, OpenContainer> openContainers = new HashMap<>();
	private static final Set<UUID> inspecting = new HashSet<>();
	private static Path logFolder;
	private static ChestSeeConfig config = new ChestSeeConfig();

	private record Tracked(List<Container> containers, List<String> logPaths, boolean comparePlayer) {}
	private record OpenContainer(AbstractContainerMenu menu, Tracked tracked, List<String> items) {}

	public ChestSee() {
		MinecraftForge.EVENT_BUS.register(this);
		MinecraftForge.EVENT_BUS.addListener(ChestSeePermissions::registerNodes);
	}

	@SubscribeEvent public void registerCommands(RegisterCommandsEvent event) { ChestSeeCommand.register(event.getDispatcher()); }
	@SubscribeEvent public void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
		UUID id = event.getEntity().getUUID();
		clickedContainers.remove(id); openContainers.remove(id); inspecting.remove(id);
	}

	@SubscribeEvent public void serverStarted(ServerStartedEvent event) {
		var server = event.getServer();
		reloadConfig();
		logFolder = server.getWorldPath(LevelResource.ROOT).resolve("ChestLog");
		clickedContainers.clear(); openContainers.clear(); inspecting.clear();
		for (String dim : List.of("", "Overworld", "The Nether", "The End")) {
			File folder = logFolder.resolve(dim).toFile();
			if (!folder.exists() && !folder.mkdirs()) LOGGER.error("Failed to create folder: {}", folder);
		}
		int removed = LogMaintenance.removeOldEntries(logFolder, config.retentionDays);
		if (removed > 0) LOGGER.info("Removed {} log entries older than {} days", removed, config.retentionDays);
	}

	@SubscribeEvent public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		Player player = event.getEntity(); Level world = event.getLevel();
		if (world.isClientSide) return;
		BlockPos pos = event.getPos();
		if (isInspecting(player)) {
			ChestSeeCommand.showBlockLog(((ServerPlayer)player).createCommandSourceStack(), (ServerLevel)world, pos, 1);
			event.setCanceled(true); event.setCancellationResult(InteractionResult.FAIL); return;
		}
		BlockEntity be = world.getBlockEntity(pos);
		if (!(be instanceof BaseContainerBlockEntity container)) return;
		String type = ContainerType.of(container);
		if (!shouldLog(world, type)) return;
		List<Container> containers = new ArrayList<>(List.of(container));
		List<String> paths = new ArrayList<>(List.of(getLogPath(world, world.getBlockState(pos), pos)));
		ChestBlockEntity second = Utils.getSecondChest(world.getBlockState(pos), be, world);
		if (second != null) { containers.add(second); paths.add(getLogPath(world, second.getBlockState(), second.getBlockPos())); }
		clickedContainers.put(player.getUUID(), new Tracked(containers, paths, ContainerType.comparesPlayerInventory(type)));
	}

	@SubscribeEvent public void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
		Player player = event.getEntity();
		if (event.getLevel().isClientSide || !isInspecting(player)) return;
		ChestSeeCommand.showBlockLog(((ServerPlayer)player).createCommandSourceStack(), (ServerLevel)event.getLevel(), event.getPos(), 1);
		event.setCanceled(true); event.setCancellationResult(InteractionResult.FAIL);
	}

	@SubscribeEvent public void onRightClickEntity(PlayerInteractEvent.EntityInteract event) { inspectEntity(event, event.getTarget()); }
	@SubscribeEvent public void onRightClickEntitySpecific(PlayerInteractEvent.EntityInteractSpecific event) { inspectEntity(event, event.getTarget()); }
	private void inspectEntity(PlayerInteractEvent event, Entity entity) {
		Player player = event.getEntity();
		if (event.getLevel().isClientSide || !(entity instanceof ContainerEntity) || !isInspecting(player)) return;
		ChestSeeCommand.showEntityLog(((ServerPlayer)player).createCommandSourceStack(), entity, 1);
		event.setCanceled(true); event.setCancellationResult(InteractionResult.FAIL);
	}

	@SubscribeEvent public void onAttackEntity(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
		Player player = event.getEntity(); Entity entity = event.getTarget();
		if (player.level().isClientSide || !(entity instanceof ContainerEntity) || !isInspecting(player)) return;
		ChestSeeCommand.showEntityLog(((ServerPlayer)player).createCommandSourceStack(), entity, 1); event.setCanceled(true);
	}

	@SubscribeEvent public void onMenuOpen(PlayerContainerEvent.Open event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		AbstractContainerMenu menu = event.getContainer();
		Tracked tracked = clickedContainers.remove(player.getUUID());
		if (menu.slots.isEmpty()) return;
		Container opened = menu.slots.get(0).container;
		if (tracked == null) {
			if (!(opened instanceof Entity entity) || !(opened instanceof ContainerEntity) || !shouldLog(entity.level(), ContainerType.of(entity))) return;
			tracked = new Tracked(List.of(opened), List.of(getEntityLogPath(entity)), false);
		} else {
			Container first = tracked.containers().get(0);
			if (opened != first && !(opened instanceof CompoundContainer compound && compound.contains(first))) return;
		}
		openContainers.put(player.getUUID(), new OpenContainer(menu, tracked, snapshot(player, menu, tracked)));
	}

	@SubscribeEvent public void onMenuClose(PlayerContainerEvent.Close event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		OpenContainer open = openContainers.get(player.getUUID());
		if (open == null || open.menu() != event.getContainer()) return;
		openContainers.remove(player.getUUID());
		List<String> before = open.items(), after = snapshot(player, event.getContainer(), open.tracked());
		List<String> added = Utils.getChangedItems(before, after), removed = Utils.getChangedItems(after, before);
		if (open.tracked().comparePlayer()) { List<String> swap = added; added = removed; removed = swap; }
		if (added.isEmpty() && removed.isEmpty()) return;
		String timestamp = Utils.getTimeStamp();
		for (String path : open.tracked().logPaths()) Utils.writeLog(timestamp, player.getName().getString(), path, added, removed);
	}

	@SubscribeEvent public void onBreak(BlockEvent.BreakEvent event) {
		Player player = event.getPlayer(); Level world = (Level)event.getLevel(); BlockState state = event.getState();
		if (isInspecting(player)) { event.setCanceled(true); return; }
		if (!(world.getBlockEntity(event.getPos()) instanceof BaseContainerBlockEntity be) || !shouldLog(world, ContainerType.of(be))) return;
		Utils.writeMessageLog(Utils.getTimeStamp(), player.getName().getString(), getLogPath(world, state, event.getPos()), "Broke " + state.getBlock().getName().getString());
	}

	@SubscribeEvent public void onPlace(BlockEvent.EntityPlaceEvent event) {
		Level world = (Level)event.getLevel(); BlockPos pos = event.getPos();
		if (world.isClientSide || event.getEntity() == null || world.getBlockState(pos).getBlock() != Blocks.HOPPER) return;
		BlockPos chestPos = pos.above(); BlockEntity be = world.getBlockEntity(chestPos);
		if (!(be instanceof BaseContainerBlockEntity) || !shouldLog(world, ContainerType.of(be))) return;
		BlockState state = world.getBlockState(chestPos); ChestBlockEntity second = Utils.getSecondChest(state, be, world);
		String name = event.getEntity().getName().getString();
		Utils.writeMessageLog(Utils.getTimeStamp(), name, getLogPath(world, state, chestPos), "Placed Hopper underneath container");
		if (second != null) Utils.writeMessageLog(Utils.getTimeStamp(), name, getLogPath(world, state, second.getBlockPos()), "Placed Hopper underneath container");
	}

	private static List<String> snapshot(ServerPlayer player, AbstractContainerMenu menu, Tracked tracked) {
		List<ItemStack> items = new ArrayList<>();
		if (tracked.comparePlayer()) { items.addAll(Utils.getItems(player.getInventory())); if (!menu.getCarried().isEmpty()) items.add(menu.getCarried()); }
		else for (Container container : tracked.containers()) items.addAll(Utils.getItems(container));
		return Utils.itemStackListToStrList(items);
	}
	private static boolean shouldLog(Level world, String type) { return config.isLogged(type) && !config.isExcluded(world.dimension().location().toString()); }
	private static String getLogPath(Level world, BlockState state, BlockPos pos) { return logFolder.resolve(Utils.getDimString(world.dimensionTypeRegistration())).resolve(state.getBlock().getName().getString() + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ()).toString(); }
	public static String getEntityLogPath(Entity entity) { return logFolder.resolve(Utils.getDimString(entity.level().dimensionTypeRegistration())).resolve(entity.getType().getDescription().getString() + " " + entity.getUUID()).toString(); }
	public static boolean isInspecting(Player player) { return inspecting.contains(player.getUUID()); }
	public static boolean toggleInspect(ServerPlayer player) { if (inspecting.remove(player.getUUID())) return false; inspecting.add(player.getUUID()); return true; }
	public static void reloadConfig() { config = ChestSeeConfig.load(FMLPaths.CONFIGDIR.get().resolve("chestsee.json")); }
	public static ChestSeeConfig getConfig() { return config; }
	public static Path getLogFolder() { return logFolder; }
}
