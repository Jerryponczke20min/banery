package pl.banery;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerTextures;
import org.joml.Matrix4f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.*;

public final class Banery extends JavaPlugin implements Listener {
    private static final List<String> COLORS = List.of("RED", "ORANGE", "YELLOW", "LIME", "GREEN", "CYAN",
            "LIGHT_BLUE", "BLUE", "PURPLE", "MAGENTA", "PINK", "BROWN", "BLACK", "GRAY", "LIGHT_GRAY", "WHITE");
    private static final List<String> ANIMS = List.of("machanie", "kolysanie", "skakanie", "brak");
    private static final List<String> ADDONS = List.of("logo", "przycisk", "medal", "kwiaty", "lampki", "snieg");
    private static final float PX = 0.05f; // rozmiar piksela skina

    static final class Banner {
        String name, world, skin = "", bg = "RED", frame = "BLACK", anim = "machanie";
        String title = "&c&lMÓJ &f&lSERWER", button = "&f&lZAGRAJ!", command = "";
        double x, y, z; float yaw, scale = 1f;
        boolean slim;
        BufferedImage image;
        final Set<String> addons = new LinkedHashSet<>(ADDONS);
        final List<Entity> entities = new ArrayList<>();
        final List<Part> moving = new ArrayList<>();
    }
    record Part(Display display, Matrix4f base, String limb) {}
    static final class Menu implements InventoryHolder {
        final Banner banner; Inventory inv;
        Menu(Banner b) { banner = b; }
        @Override public Inventory getInventory() { return inv; }
    }
    record Prompt(Banner banner, String field, Inventory anvil) {}

    private final Map<String, Banner> banners = new LinkedHashMap<>();
    private final Map<UUID, Prompt> prompts = new HashMap<>();
    private int tick;

    @Override
    public void onEnable() {
        load();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 20L, 4L);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Prompt pr = prompts.get(p.getUniqueId());
            if (pr != null) pr.anvil().clear();
            if (pr != null || p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
        }
        banners.values().forEach(this::despawn);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Tylko w grze."); return true; }
        if (a.length == 2 && a[0].equalsIgnoreCase("stworz") && a[1].matches("[\\p{L}\\p{N}_-]{1,32}")) {
            String id = a[1].toLowerCase(Locale.ROOT);
            if (banners.containsKey(id)) { msg(p, "&cTaki baner już jest."); return true; }
            Banner b = new Banner();
            b.name = id;
            banners.put(id, b);
            move(b, p);
            loadSkin(b, p.getName(), p);
            open(p, b);
        } else if (a.length == 1 && banners.containsKey(a[0].toLowerCase(Locale.ROOT))) {
            open(p, banners.get(a[0].toLowerCase(Locale.ROOT)));
        } else {
            msg(p, "&e/baner stworz <nazwa> &7- nowy baner");
            msg(p, "&e/baner <nazwa> &7- edytor. Banery: " + String.join(", ", banners.keySet()));
        }
        return true;
    }

    private void move(Banner b, Player p) {
        float yaw = Math.round(p.getLocation().getYaw() / 45f) * 45f;
        double r = Math.toRadians(yaw);
        b.world = p.getWorld().getName();
        b.x = p.getLocation().getX() - Math.sin(r) * 3;
        b.y = p.getLocation().getY();
        b.z = p.getLocation().getZ() + Math.cos(r) * 3;
        b.yaw = yaw + 180;
    }

    // ---------- GUI ----------

    private void open(Player p, Banner b) {
        Menu m = new Menu(b);
        m.inv = Bukkit.createInventory(m, 54, text("&8Baner: " + b.name));
        draw(m);
        p.openInventory(m.inv);
    }

    private void draw(Menu m) {
        Banner b = m.banner;
        Inventory v = m.inv;
        v.clear();
        // podgląd: kolumny 0-3
        ItemStack bg = icon(Material.valueOf(b.bg + "_STAINED_GLASS_PANE"), "&7Tło");
        ItemStack fr = icon(Material.valueOf(b.frame + "_STAINED_GLASS_PANE"), "&7Ramka");
        for (int row = 0; row < 5; row++)
            for (int col = 0; col < 4; col++) v.setItem(row * 9 + col, col == 0 || col == 3 || row == 0 ? fr : bg);
        v.setItem(45, fr);
        v.setItem(47, fr);
        if (b.addons.contains("kwiaty")) { v.setItem(0, icon(Material.POPPY, "&cKwiat")); v.setItem(3, icon(Material.POPPY, "&cKwiat")); }
        if (b.addons.contains("lampki")) v.setItem(2, icon(Material.LANTERN, "&eLampki"));
        if (b.addons.contains("medal")) v.setItem(1, icon(Material.GOLD_INGOT, "&6Medal"));
        ItemStack head = icon(Material.PLAYER_HEAD, "&fSkin: " + b.skin);
        if (!b.skin.isEmpty() && head.getItemMeta() instanceof SkullMeta sm) {
            sm.setPlayerProfile(Bukkit.createProfile(b.skin));
            head.setItemMeta(sm);
        }
        v.setItem(10, head);
        v.setItem(19, icon(Material.LEATHER_CHESTPLATE, "&7Postać (" + b.anim + ")"));
        v.setItem(28, icon(Material.LEATHER_LEGGINGS, "&7Skala: " + b.scale));
        if (b.addons.contains("logo")) v.setItem(37, icon(Material.NAME_TAG, b.title));
        if (b.addons.contains("przycisk")) v.setItem(38, icon(Material.LIME_CONCRETE, b.button));
        if (b.addons.contains("snieg")) v.setItem(11, icon(Material.SNOWBALL, "&fŚnieg"));
        // przyciski: kolumny 5-8
        v.setItem(5, icon(Material.valueOf(b.bg + "_WOOL"), "&eKolor tła: " + b.bg, "&7LPM następny, PPM poprzedni"));
        v.setItem(6, icon(Material.valueOf(b.frame + "_CONCRETE"), "&eKolor ramki: " + b.frame, "&7LPM następny, PPM poprzedni"));
        v.setItem(7, icon(Material.ARMOR_STAND, "&eAnimacja: " + b.anim, "&7Kliknij, aby zmienić"));
        v.setItem(8, icon(Material.SPYGLASS, "&eSkala: " + b.scale, "&7LPM większy, PPM mniejszy"));
        v.setItem(14, icon(Material.PLAYER_HEAD, "&eZmień skin", "&7Wpisz nick"));
        v.setItem(15, icon(Material.OAK_SIGN, "&eTytuł", "&7" + b.title));
        v.setItem(16, icon(Material.BIRCH_SIGN, "&eNapis przycisku", "&7" + b.button));
        v.setItem(17, icon(Material.COMMAND_BLOCK, "&eKomenda po kliknięciu", "&7" + (b.command.isEmpty() ? "brak" : "/" + b.command)));
        int slot = 23;
        for (String addon : ADDONS) {
            boolean on = b.addons.contains(addon);
            v.setItem(slot, icon(on ? Material.LIME_DYE : Material.GRAY_DYE, (on ? "&a" : "&c") + "Dodatek: " + addon, "&7Kliknij: dodaj/usuń"));
            slot = slot == 26 ? 32 : slot + 1;
        }
        v.setItem(50, icon(Material.ENDER_PEARL, "&bPrzenieś przed siebie"));
        v.setItem(53, icon(Material.BARRIER, "&cUsuń baner", "&7Shift + klik"));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Prompt pr = prompts.get(p.getUniqueId());
        if (pr != null && e.getView().getTopInventory().equals(pr.anvil())) {
            e.setCancelled(true);
            if (e.getRawSlot() != 2 || !(e.getView() instanceof AnvilView view) || view.getRenameText() == null) return;
            String t = view.getRenameText().trim();
            getServer().getScheduler().runTask(this, () -> apply(p, pr, t));
            return;
        }
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        Banner b = m.banner;
        if (banners.get(b.name) != b) { getServer().getScheduler().runTask(this, () -> p.closeInventory()); return; }
        int s = e.getRawSlot(), dir = e.isRightClick() ? -1 : 1;
        String field = switch (s) { case 14 -> "skin"; case 15 -> "title"; case 16 -> "button"; case 17 -> "command"; default -> null; };
        if (field != null) { getServer().getScheduler().runTask(this, () -> prompt(p, b, field)); return; }
        int addon = s >= 23 && s <= 26 ? s - 23 : s >= 32 && s <= 33 ? s - 28 : -1;
        if (s == 5) b.bg = cycle(COLORS, b.bg, dir);
        else if (s == 6) b.frame = cycle(COLORS, b.frame, dir);
        else if (s == 7) b.anim = cycle(ANIMS, b.anim, dir);
        else if (s == 8) b.scale = Math.max(0.5f, Math.min(4f, b.scale + 0.25f * dir));
        else if (addon >= 0) { if (!b.addons.remove(ADDONS.get(addon))) b.addons.add(ADDONS.get(addon)); }
        else if (s == 50) move(b, p);
        else if (s == 53 && e.isShiftClick()) {
            despawn(b);
            banners.remove(b.name);
            save();
            getServer().getScheduler().runTask(this, () -> p.closeInventory());
            return;
        } else return;
        changed(b);
        draw(m);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    private void prompt(Player p, Banner b, String field) {
        p.closeInventory();
        InventoryView view = p.openAnvil(null, true);
        if (view == null) return;
        Inventory anvil = view.getTopInventory();
        prompts.put(p.getUniqueId(), new Prompt(b, field, anvil));
        String now = switch (field) { case "skin" -> b.skin; case "title" -> b.title; case "button" -> b.button; default -> b.command; };
        ItemStack paper = new ItemStack(Material.PAPER);
        ItemMeta meta = paper.getItemMeta();
        meta.displayName(Component.text(now.isEmpty() ? "wpisz" : now));
        paper.setItemMeta(meta);
        anvil.setItem(0, paper);
    }

    private void apply(Player p, Prompt pr, String t) {
        p.closeInventory();
        Banner b = pr.banner();
        if (banners.get(b.name) != b) return;
        switch (pr.field()) {
            case "skin" -> { if (t.matches("[A-Za-z0-9_]{1,16}")) loadSkin(b, t, p); else msg(p, "&cZły nick."); }
            case "title" -> b.title = t;
            case "button" -> b.button = t;
            default -> b.command = t.equals("wpisz") ? "" : t.replaceFirst("^/", "");
        }
        changed(b);
        open(p, b);
    }

    @EventHandler
    public void onPrepare(PrepareAnvilEvent e) {
        Prompt pr = prompts.get(e.getView().getPlayer().getUniqueId());
        if (pr == null || !e.getInventory().equals(pr.anvil())) return;
        e.setResult(icon(Material.PAPER, "&aZapisz"));
        if (e.getView() instanceof AnvilView view) view.setRepairCost(0);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Prompt pr = prompts.get(e.getPlayer().getUniqueId());
        if (pr != null && e.getInventory().equals(pr.anvil())) {
            pr.anvil().clear();
            prompts.remove(e.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        for (Banner b : banners.values())
            if (!b.command.isEmpty() && b.entities.contains(e.getRightClicked())) e.getPlayer().performCommand(b.command);
    }

    // ---------- skin ----------

    private void loadSkin(Banner b, String nick, Player who) {
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                var profile = Bukkit.createProfile(nick);
                profile.complete();
                PlayerTextures t = profile.getTextures();
                if (t.getSkin() == null) throw new IOException("brak skina");
                BufferedImage img = ImageIO.read(t.getSkin());
                if (img == null) throw new IOException("nie pobrano obrazka");
                boolean slim = t.getSkinModel() == PlayerTextures.SkinModel.SLIM;
                getServer().getScheduler().runTask(this, () -> {
                    if (banners.get(b.name) != b) return;
                    b.skin = nick; b.image = img; b.slim = slim;
                    try {
                        new File(getDataFolder(), "skins").mkdirs();
                        ImageIO.write(img, "png", new File(getDataFolder(), "skins/" + b.name + ".png"));
                    } catch (IOException ex) { getLogger().warning(ex.getMessage()); }
                    changed(b);
                    if (who.getOpenInventory().getTopInventory().getHolder() instanceof Menu m && m.banner == b) draw(m);
                });
            } catch (Exception ex) {
                getServer().getScheduler().runTask(this, () -> msg(who, "&cNie udało się pobrać skina " + nick));
            }
        });
    }

    // ---------- budowanie banera ----------

    private void changed(Banner b) { despawn(b); save(); }

    private void despawn(Banner b) {
        b.entities.forEach(Entity::remove);
        b.entities.clear();
        b.moving.clear();
    }

    private <T extends Entity> T spawn(Banner b, Class<T> type, double up) {
        World w = Bukkit.getWorld(b.world);
        T e = w.spawn(new Location(w, b.x, b.y + up, b.z, b.yaw, 0), type, x -> x.setPersistent(false));
        b.entities.add(e);
        return e;
    }

    private Matrix4f root(Banner b) { return new Matrix4f().scale(b.scale); }

    private void place(Display d, Matrix4f m) {
        d.setBrightness(new Display.Brightness(15, 15));
        d.setTransformationMatrix(m);
    }

    private void box(Banner b, Material mat, float x, float y, float z, float w, float h, float d, float roll) {
        BlockDisplay e = spawn(b, BlockDisplay.class, 0);
        e.setBlock(mat.createBlockData());
        place(e, root(b).translate(x, y, z).rotateZ(roll).scale(w, h, d).translate(-.5f, -.5f, -.5f));
    }

    private void label(Banner b, String s, float y, float z, float size) {
        TextDisplay t = spawn(b, TextDisplay.class, 0);
        t.text(text(s));
        t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        t.setShadowed(true);
        place(t, root(b).translate(0, y, z).scale(size));
    }

    private void spawnBanner(Banner b) {
        Material bg = Material.valueOf(b.bg + "_CONCRETE"), fr = Material.valueOf(b.frame + "_CONCRETE");
        float[] low = {.1f, .5f, .25f, .65f, .35f, 0f, .35f, .65f, .25f, .5f, .1f};
        for (int i = 0; i < low.length; i++) {
            float x = -1f + i * .2f, h = 3.1f - low[i];
            box(b, bg, x, low[i] + h / 2, 0, .2f, h, .06f, 0);
            box(b, fr, x, low[i], 0, .2f, .08f, .09f, 0);
        }
        box(b, fr, -1.14f, 1.6f, 0, .08f, 3f, .12f, 0);
        box(b, fr, 1.14f, 1.6f, 0, .08f, 3f, .12f, 0);
        box(b, Material.DARK_OAK_PLANKS, 0, 3.14f, 0, 2.5f, .1f, .16f, 0);
        if (b.addons.contains("medal")) {
            box(b, Material.GOLD_BLOCK, 0, 3.15f, .12f, .45f, .45f, .05f, 0);
            box(b, Material.GOLD_BLOCK, 0, 3.15f, .13f, .45f, .45f, .05f, .785f);
            box(b, fr, 0, 3.15f, .17f, .28f, .28f, .05f, 0);
        }
        if (b.addons.contains("kwiaty")) for (float x : new float[]{-1f, 1f}) {
            for (int i = 0; i < 4; i++) box(b, Material.RED_WOOL, x, 3.05f, .14f + i * .004f, .55f, .16f, .05f, i * .785f);
            box(b, Material.YELLOW_CONCRETE, x, 3.05f, .19f, .12f, .12f, .05f, 0);
        }
        if (b.addons.contains("lampki")) {
            Material[] lights = {Material.SEA_LANTERN, Material.GLOWSTONE, Material.REDSTONE_BLOCK, Material.EMERALD_BLOCK};
            for (int i = 0; i < 11; i++) {
                float x = -.9f + i * .18f, y = 2.72f + x * x * .25f;
                box(b, lights[i % 4], x, y, .1f, .08f, .11f, .08f, 0);
            }
        }
        if (b.addons.contains("logo")) label(b, b.title, .82f, .5f, 1.4f);
        if (b.addons.contains("przycisk")) {
            box(b, fr, 0, .6f, .42f, 1.2f, .3f, .06f, 0);
            label(b, b.button, .5f, .47f, .9f);
            Interaction hit = spawn(b, Interaction.class, .45 * b.scale);
            hit.setInteractionWidth(1.2f * b.scale);
            hit.setInteractionHeight(.4f * b.scale);
        }
        if (b.image != null) skin(b);
    }

    private void skin(Banner b) {
        int aw = b.slim ? 3 : 4;
        boolean old = b.image.getHeight() < 64;
        // limb, u, v, u2, v2 (nakładka), w, h, d, środek x, y
        limb(b, "head", 0, 0, 32, 0, 8, 8, 8, 0, 28);
        limb(b, "body", 16, 16, 16, 32, 8, 12, 4, 0, 18);
        limb(b, "rarm", 40, 16, 40, 32, aw, 12, 4, -4 - aw / 2f, 18);
        limb(b, "larm", old ? 40 : 32, old ? 16 : 48, old ? -1 : 48, 48, aw, 12, 4, 4 + aw / 2f, 18);
        limb(b, "rleg", 0, 16, 0, 32, 4, 12, 4, -2, 6);
        limb(b, "lleg", old ? 0 : 16, old ? 16 : 48, old ? -1 : 0, 48, 4, 12, 4, 2, 6);
    }

    private void limb(Banner b, String name, int u, int v, int u2, int v2, int w, int h, int d, float cx, float cy) {
        Matrix4f c = new Matrix4f().translate(cx * PX, 1.1f + cy * PX, .25f);
        float q = (float) Math.PI / 2;
        face(b, name, new Matrix4f(c), u + d, v + d, u2 + d, v2 + d, u2, w, h, d / 2f);
        face(b, name, new Matrix4f(c).rotateY(-q), u, v + d, u2, v2 + d, u2, d, h, w / 2f);
        face(b, name, new Matrix4f(c).rotateY(q), u + d + w, v + d, u2 + d + w, v2 + d, u2, d, h, w / 2f);
        face(b, name, new Matrix4f(c).rotateX(-q), u + d, v, u2 + d, v2, u2, w, d, h / 2f);
    }

    /** Jedna ściana: piksele o tym samym kolorze łączone w prostokąty. */
    private void face(Banner b, String limb, Matrix4f plane, int u, int v, int ou, int ov, int overlay,
                      int w, int h, float off) {
        BufferedImage img = b.image;
        int[][] px = new int[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = img.getRGB(u + x, v + y);
                if (overlay >= 0 && ov + y < img.getHeight()) {
                    int o = img.getRGB(ou + x, ov + y);
                    if ((o >>> 24) > 127 && img.getHeight() >= 64) c = o;
                }
                px[y][x] = c | 0xFF000000;
            }
        boolean[][] done = new boolean[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (done[y][x]) continue;
                int c = px[y][x], rw = 1, rh = 1;
                while (x + rw < w && !done[y][x + rw] && px[y][x + rw] == c) rw++;
                grow:
                while (y + rh < h) {
                    for (int i = x; i < x + rw; i++) if (done[y + rh][i] || px[y + rh][i] != c) break grow;
                    rh++;
                }
                for (int j = y; j < y + rh; j++) Arrays.fill(done[j], x, x + rw, true);
                TextDisplay t = spawn(b, TextDisplay.class, 0);
                t.text(Component.text(" "));
                t.setBackgroundColor(Color.fromARGB(c));
                Matrix4f local = new Matrix4f(plane)
                        .translate((-w / 2f + x) * PX, (h / 2f - y - rh) * PX, off * PX)
                        .scale(rw * PX, rh * PX, 1)
                        .translate(.4f, 0, 0).scale(8, 4, 1); // pusty tekst -> kwadrat 1x1
                place(t, root(b).mul(local));
                b.moving.add(new Part(t, local, limb));
            }
    }

    // ---------- animacja ----------

    private void tick() {
        tick++;
        for (Banner b : banners.values()) {
            World w = Bukkit.getWorld(b.world);
            if (w == null || !w.isChunkLoaded((int) Math.floor(b.x) >> 4, (int) Math.floor(b.z) >> 4)) continue;
            if (b.entities.isEmpty() || !b.entities.get(0).isValid()) { despawn(b); spawnBanner(b); }
            if (b.addons.contains("snieg"))
                w.spawnParticle(Particle.SNOWFLAKE, b.x, b.y + 3.4 * b.scale, b.z, 3, b.scale, .1, b.scale, 0);
            if (b.anim.equals("brak")) continue;
            float t = tick * .6f;
            for (Part part : b.moving) {
                Matrix4f g = root(b);
                if (b.anim.equals("skakanie")) g.translate(0, Math.abs((float) Math.sin(t * .7f)) * .18f, 0);
                if (b.anim.equals("kolysanie")) g.translate(0, 0, .25f).rotateY((float) Math.sin(t * .4f) * .45f).translate(0, 0, -.25f);
                if (b.anim.equals("machanie") && part.limb().equals("rarm")) {
                    float sx = -5 * PX, sy = 1.1f + 23 * PX;
                    g.translate(sx, sy, 0).rotateZ(-2.4f - (float) Math.sin(t * 1.5f) * .35f).translate(-sx, -sy, 0);
                }
                if (b.anim.equals("machanie") && !part.limb().equals("rarm")) continue;
                part.display().setInterpolationDelay(0);
                part.display().setInterpolationDuration(4);
                part.display().setTransformationMatrix(g.mul(part.base()));
            }
        }
    }

    // ---------- pomocnicze i zapis ----------

    private static String cycle(List<String> list, String now, int dir) {
        return list.get(Math.floorMod(list.indexOf(now) + dir, list.size()));
    }
    private static Component text(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
    private static void msg(Player p, String s) { p.sendMessage(text(s)); }
    private static ItemStack icon(Material mat, String name, String... lore) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        m.displayName(text(name));
        m.lore(Arrays.stream(lore).map(Banery::text).toList());
        i.setItemMeta(m);
        return i;
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        banners.forEach((k, b) -> {
            var s = y.createSection(k);
            s.set("world", b.world); s.set("x", b.x); s.set("y", b.y); s.set("z", b.z);
            s.set("yaw", b.yaw); s.set("scale", b.scale); s.set("skin", b.skin); s.set("slim", b.slim);
            s.set("bg", b.bg); s.set("frame", b.frame); s.set("anim", b.anim);
            s.set("title", b.title); s.set("button", b.button); s.set("command", b.command);
            s.set("addons", new ArrayList<>(b.addons));
        });
        try { y.save(new File(getDataFolder(), "banery.yml")); }
        catch (IOException e) { getLogger().severe("Błąd zapisu: " + e.getMessage()); }
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "banery.yml"));
        for (String k : y.getKeys(false)) {
            var s = y.getConfigurationSection(k);
            Banner b = new Banner();
            b.name = k; b.world = s.getString("world"); b.x = s.getDouble("x"); b.y = s.getDouble("y"); b.z = s.getDouble("z");
            b.yaw = (float) s.getDouble("yaw"); b.scale = (float) s.getDouble("scale", 1);
            b.skin = s.getString("skin", ""); b.slim = s.getBoolean("slim");
            b.bg = s.getString("bg", b.bg); b.frame = s.getString("frame", b.frame); b.anim = s.getString("anim", b.anim);
            b.title = s.getString("title", b.title); b.button = s.getString("button", b.button); b.command = s.getString("command", "");
            b.addons.clear(); b.addons.addAll(s.getStringList("addons"));
            try {
                File f = new File(getDataFolder(), "skins/" + k + ".png");
                if (f.exists()) b.image = ImageIO.read(f);
            } catch (IOException e) { getLogger().warning(e.getMessage()); }
            banners.put(k, b);
        }
    }
}
