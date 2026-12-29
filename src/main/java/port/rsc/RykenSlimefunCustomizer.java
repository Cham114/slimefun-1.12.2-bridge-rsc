package port.rsc;

import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.Set;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;

/** Static RSC packs only. Nothing is fetched, extracted or evaluated. */
public final class RykenSlimefunCustomizer extends JavaPlugin implements SlimefunAddon, Listener {
    final Set<String> packs = new LinkedHashSet<>();
    final Set<String> nonPlaceable = new LinkedHashSet<>();
    int groups, items, machines, processes, researches, warnings;

    @Override public JavaPlugin getJavaPlugin() { return this; }
    @Override public String getBugTrackerURL() { return null; }

    @Override public void onEnable() {
        File root = new File(getDataFolder(), "addons");
        if (root.isDirectory()) new PackLoader(this).load(root);
        if (!nonPlaceable.isEmpty() || machines > 0) getServer().getPluginManager().registerEvents(this, this);
        getLogger().info(summary());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        SlimefunItem item = SlimefunItem.getByItem(event.getItemInHand());
        if (item != null && nonPlaceable.contains(item.getId())) event.setCancelled(true);
    }

    // ChestMenu's per-slot callbacks alone cannot protect decoration from collect-to-cursor or dragging.
    final java.util.Map<Inventory, Set<Integer>> machineSlots = new java.util.WeakHashMap<>();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        Set<Integer> inputs = machineSlots.get(top);
        if (inputs == null) return;
        int slot = event.getRawSlot();
        if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR || (slot >= top.getSize() && event.isShiftClick())) {
            event.setCancelled(true);
        } else if (slot >= 0 && slot < top.getSize() && !inputs.contains(slot)) {
            switch (event.getAction()) {
                case PICKUP_ALL: case PICKUP_HALF: case PICKUP_ONE: case PICKUP_SOME:
                case MOVE_TO_OTHER_INVENTORY: case DROP_ALL_SLOT: case DROP_ONE_SLOT: break;
                default: event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        Set<Integer> inputs = machineSlots.get(top);
        if (inputs == null) return;
        for (int slot : event.getRawSlots()) if (slot < top.getSize() && !inputs.contains(slot)) {
            event.setCancelled(true);
            return;
        }
    }

    void warn(String message) {
        if (++warnings <= 40 || getConfig().getBoolean("debug")) getLogger().warning(message);
        else if (warnings == 41) getLogger().warning("Repeated diagnostics suppressed; enable debug for all messages.");
    }

    private String summary() {
        return "RSC packs=" + packs.size() + " groups=" + groups + " items=" + items + " machines=" + machines
                + " processes=" + processes + " researches=" + researches + " warnings=" + warnings;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || (args.length == 1 && "info".equalsIgnoreCase(args[0]))) sender.sendMessage(summary());
        else if (args.length == 1 && "list".equalsIgnoreCase(args[0])) sender.sendMessage("RSC: " + String.join(", ", packs));
        else return false;
        return true;
    }
}
