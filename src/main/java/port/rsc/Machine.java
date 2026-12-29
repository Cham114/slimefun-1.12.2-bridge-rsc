package port.rsc;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import java.util.*;
import me.mrCookieSlime.CSCoreLibPlugin.Configuration.Config;
import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.BlockStorage;
import me.mrCookieSlime.Slimefun.api.energy.ChargableBlock;
import me.mrCookieSlime.Slimefun.api.energy.EnergyNet;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

final class Machine {
    private final String id, title;
    private final int[] input, output;
    private final Set<Integer> io = new LinkedHashSet<>();
    private final Map<Integer, ItemStack> decor = new HashMap<>();
    private final List<Process> recipes = new ArrayList<>();
    private final Map<BlockMenu, Job> progress = new WeakHashMap<>();
    private final int size, cost, speed;
    private int indicator = -1;

    Machine(String id, ConfigurationSection cfg, ConfigurationSection menu, int capacity, boolean generator, RykenSlimefunCustomizer plugin) {
        this.id = id;
        if (BlockMenuPreset.isInventory(id)) throw new IllegalArgumentException("duplicate menu");
        String caption = cfg.getString("item.name", id);
        if (menu != null) caption = menu.getString("title", caption);
        caption = Stacks.color(caption);
        title = caption.substring(0, Math.min(32, caption.length()));
        cost = Stacks.number(cfg, generator ? "per" : "energyPerCraft", 0, 0, capacity);
        speed = Stacks.number(cfg, "speed", 1, 1, Integer.MAX_VALUE);
        input = generator ? new int[0] : slots(cfg, "input", 10, 11);
        output = slots(cfg, "output", 15, 16);
        if (generator && cfg.contains("status")) indicator = Stacks.number(cfg, "status", 0, 0, 53);
        if (menu != null && menu.isConfigurationSection("slots")) {
            ConfigurationSection slots = menu.getConfigurationSection("slots");
            for (String k : slots.getKeys(false)) {
                try {
                    int index = Integer.parseInt(k);
                    if (index < 0 || index >= 54 || io.contains(index)) continue;
                    ConfigurationSection part = Stacks.section(slots, k);
                    if (part.getBoolean("progressbar")) indicator = index;
                    decor.put(index, Stacks.read(part, true));
                } catch (IllegalArgumentException ex) { plugin.warn(id + " menu slot " + k + ": " + ex.getMessage()); }
            }
        }
        if (io.contains(indicator)) throw new IllegalArgumentException("indicator overlaps IO");
        int max = Math.max(indicator, Collections.max(io));
        if (!decor.isEmpty()) max = Math.max(max, Collections.max(decor.keySet()));
        size = Math.max(27, (max / 9 + 1) * 9);
        for (int i = 0; i < size; i++) if (!io.contains(i) && !decor.containsKey(i)) decor.put(i, pane(" ", 7));
    }

    private int[] slots(ConfigurationSection cfg, String key, int... fallback) {
        int[] result = fallback;
        if (cfg.contains(key)) {
            List<?> values = cfg.getList(key);
            if (values == null || values.isEmpty()) throw new IllegalArgumentException("expected nonempty list: " + key);
            result = new int[values.size()];
            for (int i = 0; i < values.size(); i++) result[i] = Integer.parseInt(String.valueOf(values.get(i)));
        }
        for (int n : result) if (n < 0 || n >= 54 || !io.add(n)) throw new IllegalArgumentException("invalid or shared slot: " + n);
        return result;
    }

    void attach(SlimefunItem item) {
        item.addItemHandler(new BlockTicker() {
            @Override public boolean isSynchronized() { return true; }
            @Override public void tick(Block block, SlimefunItem target, Config data) {
                if (!recipes.isEmpty() && id.equals(BlockStorage.checkID(block))) advance(block, BlockStorage.getInventory(block));
            }
        }, new BlockBreakHandler(false, false) {
            @Override public void onPlayerBreak(BlockBreakEvent event, ItemStack tool, List<ItemStack> drops) {
                BlockMenu menu = BlockStorage.getInventory(event.getBlock());
                if (menu == null) return;
                progress.remove(menu);
                for (Integer slot : io) {
                    ItemStack contents = menu.getItemInSlot(slot);
                    if (contents != null && contents.getType() != Material.AIR) drops.add(contents.clone());
                }
            }
        });
    }

    void install(final SlimefunItem item, int capacity) {
        if (capacity > 0) {
            ChargableBlock.registerChargableBlock(id, capacity, true);
            EnergyNet.registerComponent(id, EnergyNet.NetworkComponent.CONSUMER);
        }
        final Set<Integer> inputs = new HashSet<>();
        for (int slot : input) inputs.add(slot);
        final RykenSlimefunCustomizer plugin = (RykenSlimefunCustomizer) item.getAddon();
        new BlockMenuPreset(id, title) {
            @Override public void init() {
                setSize(Machine.this.size);
                // canOpen below tracks only this actual block menu, never a player's unrelated screen.
                for (Map.Entry<Integer, ItemStack> slot : decor.entrySet()) {
                    addItem(slot.getKey(), slot.getValue());
                    addMenuClickHandler(slot.getKey(), (p, n, stack, action) -> false);
                }
            }
            @Override public void newInstance(BlockMenu menu, Location location) {
                // The 1.12 preset inserts a null sentinel at size - 1 after copying decoration.
                int last = Machine.this.size - 1;
                if (decor.containsKey(last)) menu.addItem(last, decor.get(last));
            }
            @Override public void newInstance(BlockMenu menu, Block block) {}
            @Override public boolean canOpen(Block block, Player player) {
                if (!item.canUse(player, true)) return false;
                BlockMenu menu = BlockStorage.getInventory(block);
                if (menu == null) return false;
                plugin.machineSlots.put(menu.toInventory(), inputs);
                return true;
            }
            @Override public int[] getSlotsAccessedByItemTransport(ItemTransportFlow flow) {
                return (flow == ItemTransportFlow.INSERT ? input : output).clone();
            }
        };
    }

    void processes(ConfigurationSection cfg, boolean generator, RykenSlimefunCustomizer plugin) {
        if (generator) {
            recipes.add(Process.generator(cfg));
            plugin.processes++;
            return;
        }
        ConfigurationSection entries = Stacks.section(cfg, "recipes");
        for (String key : entries.getKeys(false)) {
            try {
                ConfigurationSection recipe = Stacks.section(entries, key);
                if (recipe.getBoolean("forDisplay") || !recipe.getBoolean("enabled", true)) continue;
                recipes.add(Process.parse(recipe, speed));
                plugin.processes++;
            } catch (IllegalArgumentException ex) { plugin.warn(id + " recipes." + key + ": " + ex.getMessage()); }
        }
        if (recipes.isEmpty()) plugin.warn(id + ": no executable processes");
    }

    private static final class Job {
        final Process process;
        int ticks;
        Job(Process process) { this.process = process; }
    }

    private static ItemStack pane(String name, int color) {
        ItemStack item = new ItemStack(Material.STAINED_GLASS_PANE, 1, (short) color);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        item.setItemMeta(meta);
        return item;
    }

    private void advance(Block block, BlockMenu menu) {
        if (menu == null) return;
        Job job = progress.get(menu);
        ItemStack[] source = snapshot(menu, input);
        int[] spend = job == null ? null : job.process.match(source);
        if (spend == null) {
            if (job != null) {
                progress.remove(menu);
                if (indicator >= 0) menu.replaceExistingItem(indicator, decor.get(indicator));
            }
            for (Process recipe : recipes) {
                spend = recipe.match(source);
                if (spend == null) continue;
                job = new Job(recipe);
                progress.put(menu, job);
                break;
            }
            if (spend == null) return;
        }
        int charge = cost == 0 ? 0 : ChargableBlock.getCharge(block);
        if (charge < cost) return;
        ItemStack[] destination = snapshot(menu, output);
        if (!job.process.fits(destination)) return;
        if (cost > 0) ChargableBlock.setCharge(block, charge - cost);
        if (++job.ticks < job.process.duration) {
            if (indicator >= 0) menu.replaceExistingItem(indicator, pane("§a" + (100L * job.ticks / job.process.duration) + "%", 5));
            return;
        }
        // On the synchronous ticker, only commit after the full output has been reserved.
        ItemStack[] result = job.process.produce(destination);
        for (int i = 0; i < input.length; i++) if (spend[i] != 0) {
            ItemStack left = source[i].clone();
            left.setAmount(left.getAmount() - spend[i]);
            menu.replaceExistingItem(input[i], left.getAmount() == 0 ? null : left);
        }
        for (int i = 0; i < output.length; i++) {
            if (!Objects.equals(result[i], destination[i])) menu.replaceExistingItem(output[i], result[i]);
        }
        progress.remove(menu);
        if (indicator >= 0) menu.replaceExistingItem(indicator, decor.get(indicator));
    }

    private static ItemStack[] snapshot(BlockMenu menu, int[] slots) {
        ItemStack[] contents = new ItemStack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            ItemStack stack = menu.getItemInSlot(slots[i]);
            if (stack != null && stack.getType() != Material.AIR) contents[i] = stack;
        }
        return contents;
    }
}
