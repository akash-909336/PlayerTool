package me.playertool;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.*;

public class PlayerTool extends JavaPlugin implements Listener {
    private NamespacedKey key;

    private record Button(String text, Material icon, String texture, Runnable run) {}

    private static final class Menu implements InventoryHolder {
        final List<Button> buttons;
        Inventory inv;
        Menu(List<Button> buttons) { this.buttons = buttons; }
        public Inventory getInventory() { return inv; }
    }

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "tool");
        getServer().getPluginManager().registerEvents(this, this);
    }

    private boolean isTool(ItemStack i) {
        return i != null && i.hasItemMeta()
                && i.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private void give(Player p) {
        for (ItemStack i : p.getInventory().getContents()) if (isTool(i)) return;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.displayName(Component.text("Player Tool"));
        m.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(m);
        p.getInventory().addItem(item);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { give(e.getPlayer()); }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> give(p));
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !isTool(e.getItem())) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        e.setCancelled(true);
        main(e.getPlayer());
    }

    private void main(Player p) {
        open(p, "Player Menu", List.of(
            new Button("Homes...", Material.OAK_DOOR, "textures/items/door_wood", () -> homes(p)),
            new Button("Warps...", Material.COMPASS, "textures/items/compass_item",
                    () -> list(p, "Warps", "warp")),
            new Button("Teleport...", Material.ENDER_PEARL, "textures/items/ender_pearl", () -> teleport(p)),
            new Button("Deathback...", Material.SKELETON_SKULL, "textures/items/bone",
                    () -> p.performCommand("back")),
            new Button("Kits...", Material.CHEST, "textures/blocks/chest_front",
                    () -> list(p, "Kits", "kit")),
            new Button("Spawn", Material.GRASS_BLOCK, "textures/blocks/grass_side_carried",
                    () -> p.performCommand("spawn")),
            new Button("My Stats", Material.BOOK, "textures/items/book_normal", () -> stats(p))));
    }

    private void stats(Player p) {
        p.sendMessage("Playtime: " + p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 72000 + " hours");
        p.sendMessage("Deaths: " + p.getStatistic(Statistic.DEATHS));
        p.sendMessage("Mob kills: " + p.getStatistic(Statistic.MOB_KILLS));
        p.sendMessage("Player kills: " + p.getStatistic(Statistic.PLAYER_KILLS));
    }

    private Button back(Runnable to) {
        return new Button("< Back", Material.ARROW, "textures/items/arrow", to);
    }

    // Names come from the command's own tab completion
    private List<String> names(Player p, String command) {
        List<String> r = Bukkit.getCommandMap().tabComplete(p, command + " ");
        return r == null ? List.of() : r;
    }

    private List<Button> entries(Player p, String command) {
        List<Button> b = new ArrayList<>();
        for (String n : names(p, command))
            b.add(new Button(n, Material.PAPER, "textures/items/paper",
                    () -> p.performCommand(command + " " + n)));
        return b;
    }

    private void list(Player p, String title, String command) {
        List<Button> b = entries(p, command);
        b.add(back(() -> main(p)));
        open(p, title, b);
    }

    private void homes(Player p) {
        List<Button> b = new ArrayList<>();
        for (String n : names(p, "home"))
            b.add(new Button(n, Material.OAK_DOOR, "textures/items/door_wood", () -> home(p, n)));
        b.add(new Button("+ Set new home", Material.RED_BED, "textures/items/bed_red", () -> newHome(p)));
        b.add(back(() -> main(p)));
        open(p, "Homes", b);
    }

    private void home(Player p, String n) {
        open(p, n, List.of(
            new Button("Teleport", Material.ENDER_PEARL, "textures/items/ender_pearl",
                    () -> p.performCommand("home " + n)),
            new Button("Delete", Material.BARRIER, "textures/blocks/barrier",
                    () -> open(p, "Delete " + n + "?", List.of(
                        new Button("Yes, delete", Material.BARRIER, "textures/blocks/barrier",
                                () -> p.performCommand("delhome " + n)),
                        back(() -> home(p, n))))),
            back(() -> homes(p))));
    }

    // Bedrock players type a name; Java players get an automatic one
    private void newHome(Player p) {
        if (!FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId())) {
            int i = 1;
            List<String> used = names(p, "home");
            while (used.contains("home" + i)) i++;
            p.performCommand("sethome home" + i);
            return;
        }
        FloodgateApi.getInstance().sendForm(p.getUniqueId(), CustomForm.builder()
                .title("New home")
                .input("Home name", "base")
                .validResultHandler(r -> {
                    String n = r.asInput(0);
                    Bukkit.getScheduler().runTask(this, () -> {
                        if (n != null && n.matches("[A-Za-z0-9_]{1,16}")) p.performCommand("sethome " + n);
                        else p.sendMessage("Naam mein sirf letters, numbers ya _ rakhein.");
                    });
                })
                .build());
    }

    private void teleport(Player p) {
        List<Button> b = new ArrayList<>();
        b.add(new Button("Accept request", Material.LIME_DYE, "textures/items/dye_powder_lime",
                () -> p.performCommand("tpaccept")));
        b.add(new Button("Deny request", Material.RED_DYE, "textures/items/dye_powder_red",
                () -> p.performCommand("tpdeny")));
        b.add(new Button("Cancel my request", Material.BARRIER, "textures/blocks/barrier",
                () -> p.performCommand("tpacancel")));
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(p) || !p.canSee(other)) continue;
            String n = other.getName();
            b.add(new Button(n, Material.PLAYER_HEAD, "textures/items/ender_pearl", () -> open(p, n, List.of(
                new Button("Uske paas jao", Material.ENDER_PEARL, "textures/items/ender_pearl",
                        () -> p.performCommand("tpa " + n)),
                new Button("Use yahan bulao", Material.LEAD, "textures/items/lead",
                        () -> p.performCommand("tpahere " + n)),
                back(() -> teleport(p))))));
        }
        b.add(back(() -> main(p)));
        open(p, "Teleport", b);
    }

    private void open(Player p, String title, List<Button> buttons) {
        if (buttons.isEmpty()) {
            p.sendMessage(title + ": abhi kuch nahi hai.");
            return;
        }
        if (FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId())) {
            SimpleForm.Builder f = SimpleForm.builder().title(title);
            for (Button b : buttons) f.button(b.text(), FormImage.Type.PATH, b.texture());
            f.validResultHandler(r -> Bukkit.getScheduler().runTask(this,
                    () -> buttons.get(r.clickedButtonId()).run().run()));
            FloodgateApi.getInstance().sendForm(p.getUniqueId(), f.build());
            return;
        }
        List<Button> shown = buttons.subList(0, Math.min(54, buttons.size()));
        Menu menu = new Menu(shown);
        menu.inv = Bukkit.createInventory(menu, ((shown.size() + 8) / 9) * 9, Component.text(title));
        for (int i = 0; i < shown.size(); i++) {
            ItemStack item = new ItemStack(shown.get(i).icon());
            ItemMeta m = item.getItemMeta();
            m.displayName(Component.text(shown.get(i).text()));
            item.setItemMeta(m);
            menu.inv.setItem(i, item);
        }
        p.openInventory(menu.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= menu.buttons.size()) return;
        Bukkit.getScheduler().runTask(this, () -> {
            e.getWhoClicked().closeInventory();
            menu.buttons.get(slot).run().run();
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (isTool(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isTool);
    }
}
