package com.chestsee.permission;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.permission.PermissionAPI;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import net.minecraftforge.server.permission.nodes.PermissionTypes;

// Forge's permission handler delegates these registered nodes to LuckPerms when it is installed.
public class ChestSeePermissions
{
	private static final int OP_LEVEL = 2;
	private static final PermissionNode<Boolean> INSPECT = node("inspect");
	private static final PermissionNode<Boolean> LOOKUP = node("lookup");
	private static final PermissionNode<Boolean> PLAYER = node("player");
	private static final PermissionNode<Boolean> RELOAD = node("reload");

	private static PermissionNode<Boolean> node(String name)
	{
		return new PermissionNode<>("chestsee", name, PermissionTypes.BOOLEAN,
			(player, playerId, contexts) -> player != null && player.hasPermissions(OP_LEVEL));
	}

	public static void registerNodes(PermissionGatherEvent.Nodes event)
	{
		event.addNodes(INSPECT, LOOKUP, PLAYER, RELOAD);
	}

	public static boolean canInspect(CommandSourceStack source)
	{
		return check(source, INSPECT);
	}

	public static boolean canLookup(CommandSourceStack source)
	{
		return check(source, LOOKUP);
	}

	public static boolean canSearchPlayers(CommandSourceStack source)
	{
		return check(source, PLAYER);
	}

	public static boolean canReload(CommandSourceStack source)
	{
		return check(source, RELOAD);
	}

	public static boolean canUseAny(CommandSourceStack source)
	{
		return canInspect(source) || canLookup(source) || canSearchPlayers(source) || canReload(source);
	}

	private static boolean check(CommandSourceStack source, PermissionNode<Boolean> node)
	{
		ServerPlayer player = source.getPlayer();
		return player == null ? source.hasPermission(OP_LEVEL) : PermissionAPI.getPermission(player, node);
	}
}
