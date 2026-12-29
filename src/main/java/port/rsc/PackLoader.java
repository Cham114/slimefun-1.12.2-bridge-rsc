package port.rsc;

import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.api.researches.Research;
import java.io.File;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import me.mrCookieSlime.Slimefun.api.energy.ChargableBlock;
import me.mrCookieSlime.Slimefun.api.energy.EnergyNet;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/** One-shot startup loader. Do not retain the packs' YAML trees after registration. */
final class PackLoader {
    private final RykenSlimefunCustomizer plugin;
    private final Map<String, ItemGroup> groups = new LinkedHashMap<>();
    private final Map<String, RecipeType> types = new HashMap<>();
    private final Map<String, Definition> pending = new LinkedHashMap<>();
    private final Map<Machine, Definition> machineDefs = new LinkedHashMap<>();
    private final List<Definition> researchDefs = new ArrayList<>();

    PackLoader(RykenSlimefunCustomizer plugin) {
        this.plugin = plugin;
        for (Field f : RecipeType.class.getFields()) {
            if (f.getType() != RecipeType.class || !java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            try { types.put(f.getName(), (RecipeType) f.get(null)); }
            catch (IllegalAccessException e) { throw new IllegalStateException(e); }
        }
    }

    private static final class Definition {
        final String pack, kind, id;
        final ConfigurationSection cfg, menu;
        String missing;
        Definition(String pack, String kind, String id, ConfigurationSection cfg, ConfigurationSection menu) {
            this.pack = pack; this.kind = kind; this.id = id; this.cfg = cfg; this.menu = menu;
        }
        @Override public String toString() { return pack + "/" + kind + ".yml: " + id; }
    }

    private YamlConfiguration read(File dir, String kind) {
        File file = new File(dir, kind + ".yml");
        YamlConfiguration yaml = new YamlConfiguration();
        if (!file.isFile() || Files.isSymbolicLink(file.toPath())) return yaml;
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            yaml.load(reader);
            return yaml;
        } catch (Exception e) {
            plugin.warn(file + ": " + e.getMessage());
            return new YamlConfiguration();
        }
    }

    void load(File root) {
        File[] directories = root.listFiles(f -> f.isDirectory() && !Files.isSymbolicLink(f.toPath()) && !f.getName().startsWith("."));
        if (directories == null) { plugin.warn("Cannot read " + root); return; }
        Arrays.sort(directories, Comparator.comparing(File::getName));
        Map<String, File> waiting = new LinkedHashMap<>();
        Map<String, List<String>> dependencies = new HashMap<>();
        for (File dir : directories) {
            YamlConfiguration info = read(dir, "info");
            String id = info.getString("id", "").trim();
            if (id.isEmpty()) { plugin.warn(dir + ": missing info.yml id"); continue; }
            if (!info.getBoolean("enabled", true)) continue;
            List<String> missing = info.getStringList("pluginDepends");
            missing.removeIf(p -> p.isEmpty() || plugin.getServer().getPluginManager().getPlugin(p) != null);
            if (!missing.isEmpty()) {
                plugin.warn(id + ": missing pluginDepends " + missing);
                if (plugin.getConfig().getBoolean("strict-plugin-depends", true)) continue;
            }
            if (waiting.putIfAbsent(id, dir) != null) { plugin.warn("Duplicate pack " + id + " at " + dir); continue; }
            List<String> deps = info.getStringList("depends");
            deps.removeIf(String::isEmpty);
            dependencies.put(id, deps);
        }
        int before;
        do {
            before = waiting.size();
            Iterator<Map.Entry<String, File>> iterator = waiting.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, File> entry = iterator.next();
                String pack = entry.getKey();
                if (!plugin.packs.containsAll(dependencies.get(pack))) continue;
                collect(pack, entry.getValue());
                plugin.packs.add(pack);
                iterator.remove();
            }
        } while (waiting.size() < before);
        for (String id : waiting.keySet()) plugin.warn(id + ": missing/cyclic depends " + dependencies.get(id));

        // Resolve forward references without ever replacing a missing ingredient with AIR.
        List<Definition> queue = new ArrayList<>(pending.values());
        queue.sort(Comparator.comparing(d -> d.cfg.getBoolean("lateInit")));
        do {
            before = queue.size();
            Iterator<Definition> iterator = queue.iterator();
            while (iterator.hasNext()) {
                Definition def = iterator.next();
                try { register(def); }
                catch (Stacks.MissingItem e) { def.missing = e.getMessage(); continue; }
                catch (RuntimeException e) { plugin.warn(def + ": " + e.getMessage()); }
                iterator.remove();
            }
        } while (queue.size() < before);
        for (Definition def : queue) plugin.warn(def + ": " + def.missing);
        for (Map.Entry<Machine, Definition> entry : machineDefs.entrySet()) {
            Definition def = entry.getValue();
            try { entry.getKey().processes(def.cfg, def.kind.equals("mat_generators"), plugin); }
            catch (RuntimeException e) { plugin.warn(def + ": " + e.getMessage()); }
        }
        for (Definition def : researchDefs) {
            try { research(def); }
            catch (RuntimeException e) { plugin.warn(def + ": " + e.getMessage()); }
        }
    }

    private void collect(String pack, File dir) {
        YamlConfiguration menus = read(dir, "menus");
        for (String kind : Arrays.asList("groups", "recipe_types", "items", "capacitors", "recipe_machines", "mat_generators", "machines", "researches")) {
            YamlConfiguration yaml = read(dir, kind);
            for (String id : yaml.getKeys(false)) {
                try {
                    ConfigurationSection cfg = Stacks.section(yaml, id);
                    if (!cfg.getBoolean("enabled", true)) continue;
                    Definition def = new Definition(pack, kind, id, cfg, menus.getConfigurationSection(id));
                    switch (kind) {
                        case "groups":
                            if (groups.containsKey(id)) throw new IllegalArgumentException("duplicate group");
                            ItemStack icon;
                            try { icon = Stacks.read(Stacks.section(cfg, "item"), true); }
                            catch (IllegalArgumentException e) {
                                plugin.warn(def + ": using book icon: " + e.getMessage());
                                icon = new ItemStack(Material.BOOK);
                                org.bukkit.inventory.meta.ItemMeta meta = icon.getItemMeta();
                                meta.setDisplayName(Stacks.color(cfg.getString("item.name", id)));
                                icon.setItemMeta(meta);
                            }
                            // Register lazily: empty nested parents should not add blank pages to the legacy guide.
                            groups.put(id, new ItemGroup(key("group", id), icon, cfg.getInt("tier")));
                            break;
                        case "recipe_types":
                            RecipeType type = new RecipeType(key("type", id), Stacks.read(cfg, true), (input, output) -> {});
                            if (types.putIfAbsent(id.toUpperCase(Locale.ROOT), type) != null) throw new IllegalArgumentException("duplicate recipe type");
                            break;
                        case "researches": researchDefs.add(def); break;
                        default:
                            if (!cfg.getString("script", "").isEmpty() || (kind.equals("machines") && !cfg.isConfigurationSection("recipes"))) {
                                throw new IllegalArgumentException("script or non-declarative machine skipped");
                            }
                            if (SlimefunItem.getById(id) != null || pending.putIfAbsent(id, def) != null) throw new IllegalArgumentException("duplicate item");
                    }
                } catch (RuntimeException e) { plugin.warn(pack + "/" + kind + ".yml: " + id + ": " + e.getMessage()); }
            }
        }
    }

    private NamespacedKey key(String kind, String id) {
        String token = id.matches("[a-z0-9_-]{1,160}") ? id : "encoded/" + UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8));
        return new NamespacedKey(plugin, kind + "/" + token);
    }

    private void register(Definition d) {
        ConfigurationSection cfg = d.cfg;
        ItemGroup group = groups.get(cfg.getString("item_group"));
        if (group == null) throw new IllegalArgumentException("unknown item_group " + cfg.getString("item_group"));
        String typeName = cfg.getString("recipe_type", "NULL").toUpperCase(Locale.ROOT);
        RecipeType type = types.get(typeName);
        if (type == null) throw new IllegalArgumentException("unknown recipe_type " + typeName);
        ItemStack raw = Stacks.read(Stacks.section(cfg, "item"), true);
        int amount = Stacks.number(cfg, "amount", raw.getAmount(), 1, raw.getMaxStackSize());
        raw.setAmount(1);
        SlimefunItemStack stack = new SlimefunItemStack(d.id, raw);
        ItemStack[] recipe = new ItemStack[9];
        ConfigurationSection grid = cfg.getConfigurationSection("recipe");
        boolean any = false;
        if (grid != null) for (String slot : grid.getKeys(false)) {
            int n = Integer.parseInt(slot) - 1;
            if (n < 0 || n >= 9 || recipe[n] != null) throw new IllegalArgumentException("invalid recipe slot " + slot);
            ConfigurationSection ingredient = Stacks.section(grid, slot);
            if ("AIR".equalsIgnoreCase(ingredient.getString("material")) && "mc".equalsIgnoreCase(ingredient.getString("material_type", "mc"))) continue;
            recipe[n] = Stacks.read(ingredient, false);
            any = true;
        }
        if (!any && (type.getMachineId() != null || type == RecipeType.ANCIENT_ALTAR || type == RecipeType.MOB_DROP)) {
            plugin.warn(d + ": empty recipe, registering as guide-only");
            type = RecipeType.NULL;
        }
        boolean capacitor = d.kind.equals("capacitors");
        boolean machine = !capacitor && !d.kind.equals("items");
        if ((machine || capacitor) && !stack.getType().isBlock() && stack.getType() != Material.SKULL_ITEM) throw new IllegalArgumentException("non-block machine material");
        int capacity = Stacks.number(cfg, "capacity", 0, capacitor ? 1 : 0, Integer.MAX_VALUE);
        Machine runtime = machine ? new Machine(d.id, cfg, d.menu, capacity, d.kind.equals("mat_generators"), plugin) : null;
        SlimefunItem item = new SlimefunItem(group, stack, type, recipe, new SlimefunItemStack(stack, amount));
        if (runtime != null) runtime.attach(item);
        if (cfg.getBoolean("hidden")) item.setHidden(true);
        boolean first = !group.isRegistered();
        item.register(plugin);
        if (first) plugin.groups++;
        if (item.isDisabled()) { plugin.warn(d + ": disabled by core"); return; }
        plugin.items++;
        if (runtime != null) {
            runtime.install(item, capacity);
            machineDefs.put(runtime, d);
            plugin.machines++;
        } else if (capacitor) {
            ChargableBlock.registerCapacitor(d.id, capacity);
            EnergyNet.registerComponent(d.id, EnergyNet.NetworkComponent.DISTRIBUTOR);
        } else if (!cfg.getBoolean("placeable", false)) plugin.nonPlaceable.add(d.id);
    }

    private void research(Definition def) {
        List<SlimefunItem> items = new ArrayList<>();
        for (String id : def.cfg.getStringList("items")) {
            SlimefunItem item = SlimefunItem.getById(id);
            if (item != null && item.getAddon() == plugin && !item.hasResearch()) items.add(item);
        }
        if (items.isEmpty()) throw new IllegalArgumentException("no available RSC items");
        int number = Stacks.number(def.cfg, "id", -1, 0, Integer.MAX_VALUE);
        Research r = new Research(key("research", def.pack + "/" + def.id), number, Stacks.color(def.cfg.getString("name", def.id)),
                Stacks.number(def.cfg, "levelCost", 0, 0, Integer.MAX_VALUE));
        r.register();
        if (!r.isEnabled()) return;
        r.addItems(items.toArray(new SlimefunItem[0]));
        plugin.researches++;
    }
}
