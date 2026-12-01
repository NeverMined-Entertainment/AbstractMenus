package ru.abstractmenus.data.properties;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.abstractmenus.api.Handlers;
import ru.abstractmenus.api.inventory.ItemProperty;
import ru.abstractmenus.api.inventory.Menu;
import ru.abstractmenus.hocon.api.ConfigNode;
import ru.abstractmenus.hocon.api.serialize.NodeSerializeException;
import ru.abstractmenus.hocon.api.serialize.NodeSerializer;
import ru.abstractmenus.menu.AbstractMenu;
import ru.abstractmenus.services.MenuManager;
import ru.abstractmenus.util.bukkit.ItemUtil;
import ru.abstractmenus.util.bukkit.Skulls;

import java.util.Locale;
import java.util.UUID;

public class PropSkullOwner implements ItemProperty {

    private final String owner;

    private PropSkullOwner(String owner) {
        this.owner = owner;
    }

    @Override
    public boolean canReplaceMaterial() {
        return true;
    }

    @Override
    public boolean isApplyMeta() {
        return false;
    }

    public String resolveOwner(Player player) {
        return Handlers.getPlaceholderHandler().replace(player, owner);
    }

    public void warmup() {
        if (owner == null || owner.isEmpty() || owner.indexOf('%') != -1) return;
        Skulls.warmupPlayerSkull(owner);
    }

    @Override
    public void apply(ItemStack item, ItemMeta meta, Player player, Menu menu) {
        String replaced = resolveOwner(player);
        Runnable onLoaded = null;
        if (player != null && replaced != null && !replaced.isEmpty() && menu instanceof AbstractMenu abstractMenu) {
            onLoaded = new MenuRefreshCallback(player.getUniqueId(), abstractMenu, replaced.toLowerCase(Locale.ROOT));
        }

        ItemStack skullItem = Skulls.getPlayerSkull(replaced, onLoaded);

        if (skullItem == null) {
            skullItem = Skulls.createSkullItem();
        }

        ItemUtil.merge(item, skullItem);
    }

    private record MenuRefreshCallback(UUID viewerId, AbstractMenu menu, String ownerLower) implements Runnable {
        @Override
        public void run() {
            Player online = Bukkit.getPlayer(viewerId);
            if (online == null || !online.isOnline()) return;
            MenuManager manager = MenuManager.instance();
            if (manager == null || manager.getOpenedMenu(online) != menu) return;
            menu.refreshSkullSlots(online, ownerLower);
        }
    }

    public static class Serializer implements NodeSerializer<PropSkullOwner> {

        @Override
        public PropSkullOwner deserialize(Class type, ConfigNode node) throws NodeSerializeException {
            return new PropSkullOwner(node.getString());
        }

    }
}
