package port.rsc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

/** A single immutable recipe definition, shared across placed machines. */
final class Process {
    private static final class Ingredient {
        final ItemStack stack;
        final boolean catalyst;
        Ingredient(ConfigurationSection cfg) {
            stack = Stacks.read(cfg, false);
            catalyst = cfg.getBoolean("noConsume");
            if (cfg.contains("chance") && Double.parseDouble(cfg.getString("chance")) != 100) {
                throw new IllegalArgumentException("input chance unsupported");
            }
        }
    }

    private static final class Product {
        final ItemStack stack;
        final double chance;
        Product(ConfigurationSection cfg) {
            stack = Stacks.read(cfg, false);
            chance = Double.parseDouble(cfg.getString("chance", "100"));
            if (!(chance > 0 && chance <= 100)) throw new IllegalArgumentException("expected output chance in (0,100]");
        }
    }

    final int duration;
    private final boolean chooseOne;
    private final List<Ingredient> inputs = new ArrayList<>();
    private final List<Product> outputs = new ArrayList<>();

    private Process(int duration, boolean chooseOne) { this.duration = duration; this.chooseOne = chooseOne; }

    static Process generator(ConfigurationSection cfg) {
        Process recipe = new Process(Stacks.number(cfg, "tickRate", 1, 1, Integer.MAX_VALUE), false);
        recipe.outputs.add(new Product(Stacks.section(cfg, "outputItem")));
        return recipe;
    }

    static Process parse(ConfigurationSection cfg, int speed) {
        double seconds = Double.parseDouble(cfg.getString("seconds", "0"));
        if (!(seconds >= 0 && seconds <= Integer.MAX_VALUE / 2)) throw new IllegalArgumentException("invalid seconds");
        if (!cfg.getString("script", "").isEmpty()) throw new IllegalArgumentException("script recipe skipped");
        Process recipe = new Process(Math.max(1, (int) Math.ceil(2 * seconds / speed)), cfg.getBoolean("chooseOne"));
        ConfigurationSection input = Stacks.section(cfg, "input");
        ConfigurationSection output = Stacks.section(cfg, "output");
        for (String n : input.getKeys(false)) recipe.inputs.add(new Ingredient(Stacks.section(input, n)));
        for (String n : output.getKeys(false)) recipe.outputs.add(new Product(Stacks.section(output, n)));
        if (recipe.inputs.isEmpty() || recipe.outputs.isEmpty()) throw new IllegalArgumentException("empty input/output");
        return recipe;
    }

    /** Reserve counts once, even for duplicate requirements and retained tools. */
    int[] match(ItemStack[] slots) {
        int[] reserved = new int[slots.length];
        int[] consume = new int[slots.length];
        for (Ingredient ingredient : inputs) {
            int remaining = ingredient.stack.getAmount();
            for (int i = 0; i < slots.length && remaining > 0; i++) {
                if (slots[i] == null || !slots[i].isSimilar(ingredient.stack)) continue;
                int n = Math.min(slots[i].getAmount() - reserved[i], remaining);
                reserved[i] += n;
                if (!ingredient.catalyst) consume[i] += n;
                remaining -= n;
            }
            if (remaining != 0) return null;
        }
        return consume;
    }

    boolean fits(ItemStack[] contents) {
        ItemStack[] test = contents.clone();
        for (Product product : outputs) {
            if (!push(chooseOne ? contents.clone() : test, product.stack)) return false;
        }
        return true;
    }

    ItemStack[] produce(ItemStack[] contents) {
        ItemStack[] next = contents.clone();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (chooseOne) {
            double total = 0;
            for (Product product : outputs) total += product.chance;
            double ticket = random.nextDouble(Math.max(100, total));
            for (Product product : outputs) {
                ticket -= product.chance;
                if (ticket < 0) { push(next, product.stack); break; }
            }
        } else {
            for (Product product : outputs) if (product.chance >= 100 || random.nextDouble(100) < product.chance) push(next, product.stack);
        }
        return next;
    }

    private static boolean push(ItemStack[] slots, ItemStack product) {
        int left = product.getAmount();
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < slots.length; i++) {
            ItemStack previous = slots[i];
            if (pass == 0 ? previous == null || !previous.isSimilar(product) : previous != null) continue;
            int before = previous == null ? 0 : previous.getAmount();
            int move = Math.min(product.getMaxStackSize() - before, left);
            if (move <= 0) continue;
            slots[i] = product.clone();
            slots[i].setAmount(before + move);
            left -= move;
            if (left == 0) return true;
        }
        return false;
    }
}
