package port.rsc;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

final class Stacks {
    private static final Pattern RGB = Pattern.compile("(?i)\\{#[0-9a-f]{6}\\}|&#[0-9a-f]{6}|§x(?:§[0-9a-f]){6}");
    private static final Map<String, String> LEGACY = new HashMap<>();
    static {
        String[] mapping = {
            "CRAFTING_TABLE WORKBENCH", "SNOWBALL SNOW_BALL", "GUNPOWDER SULPHUR", "SUGAR_CANE SUGAR_CANE",
            "GOLDEN_SWORD GOLD_SWORD", "GOLDEN_PICKAXE GOLD_PICKAXE", "GOLDEN_AXE GOLD_AXE", "GOLDEN_SHOVEL GOLD_SPADE",
            "WOODEN_PICKAXE WOOD_PICKAXE", "WOODEN_SWORD WOOD_SWORD", "WOODEN_AXE WOOD_AXE", "WOODEN_SHOVEL WOOD_SPADE",
            "IRON_SHOVEL IRON_SPADE", "STONE_SHOVEL STONE_SPADE", "DIAMOND_SHOVEL DIAMOND_SPADE", "GRASS_BLOCK GRASS",
            "EXPERIENCE_BOTTLE EXP_BOTTLE", "FIREWORK_ROCKET FIREWORK", "FIREWORK_STAR FIREWORK_CHARGE", "FIRE_CHARGE FIREBALL",
            "END_STONE ENDER_STONE", "END_STONE_BRICKS END_BRICKS", "ENDER_EYE EYE_OF_ENDER", "END_CRYSTAL END_CRYSTAL",
            "NETHER_QUARTZ_ORE QUARTZ_ORE", "NETHER_BRICKS NETHER_BRICK", "NETHER_BRICK NETHER_BRICK_ITEM", "NETHER_WART NETHER_STALK",
            "BRICK CLAY_BRICK", "BRICKS BRICK", "COBWEB WEB", "GLASS_PANE THIN_GLASS", "IRON_BARS IRON_FENCE",
            "PISTON PISTON_BASE", "STICKY_PISTON PISTON_STICKY_BASE", "REPEATER DIODE", "COMPARATOR REDSTONE_COMPARATOR",
            "REDSTONE_TORCH REDSTONE_TORCH_ON", "REDSTONE_LAMP REDSTONE_LAMP_OFF", "RAIL RAILS", "POWERED_RAIL POWERED_RAIL",
            "CLOCK WATCH", "OAK_DOOR WOOD_DOOR", "OAK_FENCE FENCE", "OAK_TRAPDOOR TRAP_DOOR", "IRON_TRAPDOOR IRON_TRAPDOOR",
            "STONE_BRICKS SMOOTH_BRICK", "MOSSY_STONE_BRICKS SMOOTH_BRICK:1", "GRANITE STONE:1", "DIORITE STONE:3", "ANDESITE STONE:5",
            "TERRACOTTA HARD_CLAY", "MAGMA_BLOCK MAGMA", "LILY_PAD WATER_LILY", "DANDELION YELLOW_FLOWER", "POPPY RED_ROSE",
            "MELON_SLICE MELON", "MELON MELON_BLOCK", "GLISTERING_MELON_SLICE SPECKLED_MELON", "POTATO POTATO_ITEM", "CARROT CARROT_ITEM",
            "PORKCHOP PORK", "COOKED_PORKCHOP GRILLED_PORK", "BEEF RAW_BEEF", "CHICKEN RAW_CHICKEN", "COD RAW_FISH", "SALMON RAW_FISH:1",
            "TROPICAL_FISH RAW_FISH:2", "PUFFERFISH RAW_FISH:3", "COOKED_COD COOKED_FISH", "COOKED_SALMON COOKED_FISH:1",
            "CHARCOAL COAL:1", "BONE_MEAL INK_SACK:15", "LAPIS_LAZULI INK_SACK:4", "COCOA_BEANS INK_SACK:3", "INK_SAC INK_SACK",
            "PLAYER_HEAD SKULL_ITEM:3", "SKELETON_SKULL SKULL_ITEM", "WITHER_SKELETON_SKULL SKULL_ITEM:1", "CREEPER_HEAD SKULL_ITEM:4",
            "ZOMBIE_HEAD SKULL_ITEM:2", "DRAGON_HEAD SKULL_ITEM:5", "TOTEM_OF_UNDYING TOTEM", "WRITABLE_BOOK BOOK_AND_QUILL",
            "COMMAND_BLOCK COMMAND", "CHAIN_COMMAND_BLOCK COMMAND_CHAIN", "REPEATING_COMMAND_BLOCK COMMAND_REPEATING", "SPAWNER MOB_SPAWNER"
        };
        for (String pair : mapping) { String[] p = pair.split(" "); LEGACY.put(p[0], p[1]); }
        String[] colors = "WHITE ORANGE MAGENTA LIGHT_BLUE YELLOW LIME PINK GRAY LIGHT_GRAY CYAN PURPLE BLUE BROWN GREEN RED BLACK".split(" ");
        for (int i = 0; i < colors.length; i++) {
            String prefix = colors[i] + "_";
            for (String type : Arrays.asList("WOOL", "STAINED_GLASS", "STAINED_GLASS_PANE", "CARPET", "CONCRETE", "CONCRETE_POWDER")) {
                LEGACY.put(prefix + type, type + ":" + i);
            }
            LEGACY.put(prefix + "TERRACOTTA", "STAINED_CLAY:" + i);
            LEGACY.put(prefix + "DYE", "INK_SACK:" + (15 - i));
        }
        String[] woods = "OAK SPRUCE BIRCH JUNGLE ACACIA DARK_OAK".split(" ");
        for (int i = 0; i < woods.length; i++) {
            LEGACY.put(woods[i] + "_PLANKS", "WOOD:" + i);
            LEGACY.put(woods[i] + "_LOG", (i >= 4 ? "LOG_2:" : "LOG:") + (i % 4));
            LEGACY.put(woods[i] + "_SAPLING", "SAPLING:" + i);
            LEGACY.put(woods[i] + "_SIGN", "SIGN");
        }
    }

    static String color(String text) { return ChatColor.translateAlternateColorCodes('&', RGB.matcher(text).replaceAll("")); }

    static ConfigurationSection section(ConfigurationSection cfg, String key) {
        ConfigurationSection result = cfg.getConfigurationSection(key);
        if (result == null) throw new IllegalArgumentException("missing section " + key);
        return result;
    }

    static int number(ConfigurationSection cfg, String key, int fallback, int min, int max) {
        int value = cfg.contains(key) ? Integer.parseInt(cfg.getString(key)) : fallback;
        if (value < min || value > max) throw new IllegalArgumentException("invalid " + key + ": " + value);
        return value;
    }

    static ItemStack read(ConfigurationSection cfg, boolean display) {
        String kind = cfg.getString("material_type", "mc").toLowerCase(Locale.ROOT);
        String name = cfg.getString("material", "").trim();
        ItemStack result;
        if (kind.equals("slimefun") || kind.equals("sf")) {
            SlimefunItem sf = SlimefunItem.getById(name);
            if (sf == null) sf = SlimefunItem.getById(name.toUpperCase(Locale.ROOT));
            if (sf == null || sf.isDisabled()) throw new MissingItem(name);
            // CraftItemStack 1.12 special-cases exactly ItemStack.class, not arbitrary subclasses.
            result = new ItemStack(sf.getItem());
        } else if (display && (kind.equals("skull_hash") || kind.equals("skull_base64") || kind.equals("skull_url"))) {
            result = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        } else if (kind.equals("mc") || kind.equals("minecraft") || kind.equals("vanilla")) {
            String upper = name.toUpperCase(Locale.ROOT).replace("MINECRAFT:", "");
            String[] spec = LEGACY.getOrDefault(upper, upper).split(":", -1);
            Material material = Material.getMaterial(spec[0]);
            if (spec.length > 2 || material == null || material == Material.AIR) {
                throw new IllegalArgumentException("unsupported material " + name);
            }
            int data = number(cfg, "data", spec.length == 2 ? Integer.parseInt(spec[1]) : 0, 0, 32767);
            result = new ItemStack(material, 1, (short) data);
        } else throw new IllegalArgumentException("unsupported material_type " + kind);
        result.setAmount(number(cfg, "amount", 1, 1, 3456));
        if (cfg.contains("name") || cfg.contains("lore") || cfg.getBoolean("glow") || cfg.contains("enchants")) {
            ItemMeta meta = result.getItemMeta();
            if (cfg.contains("name")) meta.setDisplayName(color(cfg.getString("name")));
            if (cfg.contains("lore")) {
                List<String> lore = new ArrayList<>();
                for (String line : cfg.getStringList("lore")) lore.add(color(line));
                meta.setLore(lore);
            }
            if (cfg.contains("enchants")) {
                ConfigurationSection enchants = section(cfg, "enchants");
                for (String key : enchants.getKeys(false)) {
                    Enchantment enchantment = Enchantment.getByName(key.toUpperCase(Locale.ROOT));
                    if (enchantment == null) throw new IllegalArgumentException("unknown enchantment " + key);
                    meta.addEnchant(enchantment, number(enchants, key, 1, 1, 32767), true);
                }
            }
            if (cfg.getBoolean("glow") && !meta.hasEnchants()) {
                meta.addEnchant(Enchantment.DURABILITY, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            result.setItemMeta(meta);
        }
        return result;
    }

    static final class MissingItem extends IllegalArgumentException {
        MissingItem(String id) { super("unresolved Slimefun item " + id); }
    }
}
