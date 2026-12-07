package dev.frosthaven.ranchercompanion.client.screen;

import dev.frosthaven.ranchercompanion.RancherCompanion;
import dev.frosthaven.ranchercompanion.entity.DrekkiEntity;
import dev.frosthaven.ranchercompanion.entity.DrekkiMenu;
import dev.frosthaven.ranchercompanion.life.Life;
import dev.frosthaven.ranchercompanion.trait.Tips;
import dev.frosthaven.ranchercompanion.look.Astral;
import dev.frosthaven.ranchercompanion.look.Diet;
import dev.frosthaven.ranchercompanion.trait.Trait;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

/**
 * The drekki screen (spec, Drekki screen; design page, UI tab), drawn from tools/screen_textures.py's drekki sheets: the
 * name over two tabs (Details, Traits), the hat slot, the drekki's own model (it turns to follow the mouse),
 * then Details (hearts, food, bloodline, astral, diet, mood with its buffs) or Traits (its slots by stage, each with its
 * tooltip), the stance buttons at the foot from stage 2, its pack from stage 2, and the player's inventory below.
 */
public final class DrekkiScreen extends AbstractContainerScreen<DrekkiMenu> {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/drekki.png"),
        TEX_GEAR = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/drekki_gear.png"),
        TEX_SADDLE = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/drekki_saddle.png"),
        SPR = ResourceLocation.fromNamespaceAndPath(RancherCompanion.ID, "textures/gui/drekki_sprites.png");
    private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("hud/heart/full"),
        HALF = ResourceLocation.withDefaultNamespace("hud/heart/half"), EMPTY = ResourceLocation.withDefaultNamespace("hud/heart/container"),
        FOOD = ResourceLocation.withDefaultNamespace("hud/food_full"), FOOD_HALF = ResourceLocation.withDefaultNamespace("hud/food_half"),
        FOOD_EMPTY = ResourceLocation.withDefaultNamespace("hud/food_empty");
    private static final net.minecraft.world.item.ItemStack GHOST_HAT = dev.frosthaven.ranchercompanion.item.DrekkiItems.hatStack(5);
    private static final net.minecraft.world.item.ItemStack GHOST_SADDLE = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE);
    /** the faint items in the empty barding and accessory slots: what goes there */
    private net.minecraft.world.item.ItemStack ghostBarding, ghostBag;
    /** drekki_sprites (tools/screen_textures.py: SX, TAB_*, STANCE_*, ICON_Y, BUFF_Y) */
    private static final int SX = 0, TAB_W = 40, TAB_H = 12, STANCE = 14, STANCE_Y = 40, ICON_Y = 56, BUFF_Y = 66;
    /** the wells: model 28..80 x 22..122, info 83..214; text from 86, 125 wide; the tabs at the header's right */
    private static final int INFO_X = 86, INFO_W = 125, WELL_TOP = 22, WELL_BOTTOM = 122, TAB1 = 134, TAB2 = 174;
    private static final int[] BAND_COLOR = {0xFFC04050, 0xFFF0B040, 0xFFC9A45A, 0xFF6AA83E, 0xFF7FF0DC};

    private boolean traitsTab;
    /** Lend, Take ownership and the "Lent to" label (DrekkiDeals) */
    final DrekkiDeals deals = new DrekkiDeals(this);
    /** where this frame drew each part, in screen coordinates (the self test hovers and clicks them) */
    private final java.util.Map<String, int[]> spots = new java.util.HashMap<>();

    public int[] spot(String key) { return spots.get(key); }
    /** the self test: the Lend popup is open; a name typed into it */
    public boolean lending() { return deals.lending != null; }
    public void typeLend(String name) { deals.lendTo(name, false); }
    /** the tooltip drawn last frame, null for none (the self test reads it) */
    public List<Component> shownTip() { return tip; }

    /** the self test's mouse (a cursor moved by the program does not reach a headless window): screen coordinates, or null */
    public static int[] testMouse;

    private void spot(String key, int x, int y, int w, int h) { spots.put(key, new int[]{leftPos + x + w / 2, topPos + y + h / 2}); }
    /** what the mouse is over this frame, set while drawing, shown after */
    private List<Component> tip;

    public DrekkiScreen(DrekkiMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        traitsTab = menu.traitsTab;
        imageWidth = 220;
        imageHeight = 220;
        inventoryLabelY = 10000;  /* the steel panel needs no label */
    }

    private ResourceLocation tex() { return menu.saddled ? TEX_SADDLE : menu.gear ? TEX_GEAR : TEX; }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(tex(), leftPos, topPos, 0, 0, imageWidth, imageHeight);
        /* an empty equipment slot shows what goes there, dim: the item, then the slot's own fill over it at 70% */
        DrekkiEntity d = menu.drekki;
        ghost(g, 0, GHOST_HAT, DrekkiMenu.HAT_Y);
        if (menu.gear && d != null) {
            if (ghostBarding == null) {
                ghostBarding = new net.minecraft.world.item.ItemStack((d.stage() == 2 ? dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING
                    : dev.frosthaven.ranchercompanion.item.DrekkiItems.BARDING).get(dev.frosthaven.ranchercompanion.item.Barding.IRON).get());
                ghostBag = new net.minecraft.world.item.ItemStack(dev.frosthaven.ranchercompanion.item.DrekkiItems.BAGS.get(d.stage() == 2 ? 0 : 1).get());
            }
            ghost(g, 1, ghostBarding, DrekkiMenu.BARDING_Y);
            ghost(g, 2, ghostBag, DrekkiMenu.ACCESSORY_Y);
            if (menu.saddled) ghost(g, 3, GHOST_SADDLE, DrekkiMenu.SADDLE_Y);
        }
        if (d == null) return;
        int k = d.stage() == 1 ? 42 : d.stage() == 2 ? 35 : 21;  /* the frame as before: the model is at 75% from stage 2 (Dims.scale) */
        dev.frosthaven.ranchercompanion.client.DrekkiRenderer.inScreen = true;
        try {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, leftPos + 29, topPos + 23, leftPos + 79, topPos + 121, k, 0.0625f, mx, my, d);
        } finally { dev.frosthaven.ranchercompanion.client.DrekkiRenderer.inScreen = false; }
    }

    private void ghost(GuiGraphics g, int slot, net.minecraft.world.item.ItemStack item, int sy) {
        if (!menu.slots.get(slot).getItem().isEmpty()) return;
        int x = leftPos + DrekkiMenu.HAT_X, y = topPos + sy;
        g.renderFakeItem(item, x, y);
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        g.fill(x, y, x + 16, y + 16, 0xB3221428);
        g.pose().popPose();
    }

    /** gear slots no gear comes off for this viewer (a borrower; Owner rights without Handle): dimmed, the reason on hover */
    private void lockedGear(GuiGraphics g, int rx, int ry) {
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (me == null || menu.locked() || !menu.gearLocked(me)) return;
        for (int i = 0; i < menu.gearSlots(); i++) {
            var sl = menu.slots.get(i);
            g.fill(sl.x, sl.y, sl.x + 16, sl.y + 16, 0x99170e1b);
            spot("gear_slot" + i, sl.x, sl.y, 16, 16);
            if (Art.in(rx, ry, sl.x, sl.y, 16, 16)) tip = java.util.List.of(Component.translatable("screen.rancher_companion.drekki.gear_locked"),
                Component.translatable(menu.drekki.lent() ? "screen.rancher_companion.drekki.gear_locked.lent" : "screen.rancher_companion.drekki.gear_locked.owner").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        DrekkiEntity d = menu.drekki;
        tip = null;
        spots.clear();
        if (menu.gear) spot("accessory", DrekkiMenu.HAT_X, DrekkiMenu.ACCESSORY_Y, 16, 16);  /* the self test right-clicks the bag here */
        int rx = mx - leftPos, ry = my - topPos;
        g.drawString(font, title, 8, 6, Art.THREAD, false);
        if (d == null) return;
        /* the name only (2026-11-20): no stage, no ghost tag */
        tab(g, TAB1, false, rx, ry);
        tab(g, TAB2, true, rx, ry);
        spot("tab_details", TAB1, 4, TAB_W, TAB_H);
        spot("tab_traits", TAB2, 4, TAB_W, TAB_H);
        if (traitsTab) traits(g, d, rx, ry); else details(g, d, rx, ry);
        if (d.stage() >= 2) stances(g, d, rx, ry);
        /* Return home on any of its owner's drekki that is not at home (off a job first); Check out on one at its hatchery
           (Shane, 2026-11-28; Recall from job became Return home) */
        var dealTip = deals.draw(g, font, d, rx, ry);
        if (dealTip != null) tip = dealTip;
        spot("deal", DrekkiDeals.X, DrekkiDeals.Y, DrekkiDeals.S, DrekkiDeals.S);
        lockedGear(g, rx, ry);
        if (!d.ghost()) {
            if (showsMoves(d)) moves(g, d, rx, ry);
            if (showsHome(d)) homeButton(g, d, d.job() > 0 || d.move() > 0, rx, ry);
        }
    }

    private void tab(GuiGraphics g, int x, boolean traits, int rx, int ry) {
        boolean on = traitsTab == traits, hover = !on && Art.in(rx, ry, x, 4, TAB_W, TAB_H);
        g.blit(SPR, x, 4, SX, on ? TAB_H : hover ? TAB_H * 2 : 0, TAB_W, TAB_H);
        Component l = Component.translatable("screen.rancher_companion.drekki." + (traits ? "traits" : "details"));
        g.drawString(font, l, x + (TAB_W - font.width(l)) / 2, 6, on ? Art.THREAD : Art.DIM, false);
    }

    /** health, food, bloodline, astral, diet, and mood with its buffs */
    private void details(GuiGraphics g, DrekkiEntity d, int rx, int ry) {
        int x = INFO_X, y = 26;
        int hearts = (int) Math.ceil(d.getMaxHealth() / 2), full = (int) d.getHealth() / 2;
        boolean half = ((int) Math.ceil(d.getHealth())) % 2 == 1;
        /* vanilla's ten to a row; past 20, two even rows (a Mature's 25 take 13, Hearty's 28 take 14), so they stay two rows
           over the text (Hearty's 28 made three at 13 a row and pushed the mood line onto the buttons); past 30 (Health Boost)
           the hearts of a row move closer than vanilla's 8 px so the row still fits the panel */
        int perRow = hearts > 20 ? (hearts + 1) / 2 : 10;
        int dx = perRow <= 15 ? 8 : Math.max(2, (INFO_W - 9) / (perRow - 1));
        for (int i = 0; i < hearts; i++) {
            int hx = x + (i % perRow) * dx, hy = y + (i / perRow) * 9;
            g.blitSprite(EMPTY, hx, hy, 9, 9);
            if (i < full) g.blitSprite(HEART, hx, hy, 9, 9);
            else if (i == full && half) g.blitSprite(HALF, hx, hy, 9, 9);
        }
        y += ((hearts + perRow - 1) / perRow) * 9 + 1;
        float food = Life.shownFood(d.food());
        for (int i = 0; i < Life.FOOD_MAX; i++) {
            int fx = x + i * 8;
            g.blitSprite(FOOD_EMPTY, fx, y, 9, 9);
            if (food >= i + 1) g.blitSprite(FOOD, fx, y, 9, 9);
            else if (food >= i + 0.5f) g.blitSprite(FOOD_HALF, fx, y, 9, 9);
        }
        if (Art.in(rx, ry, x, y, 81, 9)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.food", food % 1 == 0 ? String.valueOf((int) food) : String.valueOf(food), Life.FOOD_MAX));
        int ty = y + 12;
        Component diet = d.stage() == 1 ? Component.translatable("screen.rancher_companion.drekki.diet_open")
            : Component.translatable("screen.rancher_companion.drekki.diet", Diet.of(d.diet()).label);
        ty = text(g, Component.literal(d.lineage().name()), ty, Art.THREAD) + 2;
        /* the astral name in its eye color (Dormant's brown is too dark on the panel: dim instead), its tooltip on hover,
           the same lines as the chat message when it settles */
        ty = astral(g, d, x, ty, rx, ry) + 2;
        ty = text(g, diet, ty, Art.THREAD) + 2;
        if (d.ghost()) return;  /* a ghost has no mood (Shane, 2026-11-26): no line, no buffs; it shows again after rebirth */
        Life.Band band = d.band();
        Component bandName = Component.translatable("mood.rancher_companion." + band.name().toLowerCase());
        Component mood = Component.translatable("screen.rancher_companion.drekki.mood", "");
        g.drawString(font, mood, x, ty, Art.THREAD, false);
        int bx = x + font.width(mood);
        g.drawString(font, bandName, bx, ty, BAND_COLOR[band.ordinal()], false);
        if (Art.in(rx, ry, x, ty - 1, font.width(mood) + font.width(bandName), 10)) tip = moodTip(d, band);
        spot("mood", x, ty - 1, font.width(mood) + font.width(bandName), 10);
        /* who it is out with when that is not its owner ("Lent to Sam", "Lent by Alex", "With Sam"), the line below the mood */
        Component deal = DrekkiDeals.label(d);
        if (deal != null && ty + 21 <= WELL_BOTTOM - STANCE - 2) Art.small(g, font, deal, x, ty + 12, INFO_W, Art.GLOW);
        /* buffs after the band: Recently pet, Kinship */
        int ix = bx + font.width(bandName) + 3;
        if (d.petLeft() > 0) {
            g.blit(SPR, ix, ty - 1, SX, BUFF_Y, 9, 9);
            spot("pet", ix, ty - 1, 9, 9);
            if (Art.in(rx, ry, ix, ty - 1, 9, 9)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.pet").withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("screen.rancher_companion.drekki.pet.desc").withStyle(ChatFormatting.GRAY),
                Component.translatable("screen.rancher_companion.drekki.pet.duration", Tips.time(Life.PET_MILLIS / 50)).withStyle(ChatFormatting.GOLD),
                Component.translatable("screen.rancher_companion.drekki.pet.ends_in", Tips.time(d.petLeft() * 20L)).withStyle(ChatFormatting.RED));
            ix += 10;
        }
        if (d.soulflameLeft() > 0) {  /* Soulflame, a debuff: after a reclaim, two bands down for a day */
            g.blit(SPR, ix, ty - 1, SX + 20, BUFF_Y, 9, 9);
            spot("soulflame", ix, ty - 1, 9, 9);
            if (Art.in(rx, ry, ix, ty - 1, 9, 9)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.soulflame").withStyle(ChatFormatting.AQUA),
                Component.translatable("screen.rancher_companion.drekki.soulflame.desc").withStyle(ChatFormatting.GRAY),
                Component.translatable("screen.rancher_companion.drekki.pet.ends_in", Tips.time(d.soulflameLeft())).withStyle(ChatFormatting.RED));
            ix += 10;
        }
        if (d.kin() > 0) {
            g.blit(SPR, ix, ty - 1, SX + 10, BUFF_Y, 9, 9);
            if (Art.in(rx, ry, ix, ty - 1, 9, 9)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.kin").withStyle(ChatFormatting.GOLD),
                Component.translatable("screen.rancher_companion.drekki.kin.desc", d.kin(), Math.round(Life.kinBonus(d.kin()))).withStyle(ChatFormatting.GRAY));
            ix += 10;
        }
        if (d.homeLift()) {  /* Home terrain: where it stands is its astral's own (Shane, 2026-11-28), a house in its eye color */
            int here = dev.frosthaven.ranchercompanion.life.Places.astral(d.level(), d.blockPosition());
            int a = d.hasAstral(here) ? here : d.astral();  /* the eye whose ground this is (a two-eyed drekki has two) */
            Art.house(g, ix, ty - 1, 0xFF000000 | Astral.iris(a));
            spot("home", ix, ty - 1, 9, 9);
            if (Art.in(rx, ry, ix, ty - 1, 9, 9)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.home").withStyle(s -> s.withColor(Astral.iris(a))),
                Component.translatable("screen.rancher_companion.drekki.home.desc").withStyle(ChatFormatting.GRAY));
        }
    }

    /** "Astral:" and its eye icon in the eye color, split down the middle for a two-eyed drekki (Shane, 2026-11-26: icons,
     *  so splits fit the one line); the astral names and what they do on hover. Returns the next line's y */
    private int astral(GuiGraphics g, DrekkiEntity d, int x, int ty, int rx, int ry) {
        int a = d.astral(), a2 = d.astral2();
        Component label = Component.translatable("screen.rancher_companion.drekki.astral", "");
        g.drawString(font, label, x, ty, Art.THREAD, false);
        int ix = x + font.width(label);
        Art.eye(g, ix, ty, a, a2);
        int w = ix + Art.EYE_W - x;
        spot("astral", x, ty - 1, w, 10);
        if (Art.in(rx, ry, x, ty - 1, w, 10)) {
            tip = dev.frosthaven.ranchercompanion.trait.Tips.astral(a, a2);
        }
        return ty + 10;
    }

    /** the band's name, effects and reasons (spec, Mood: the hover tooltip) */
    private List<Component> moodTip(DrekkiEntity d, Life.Band band) {
        List<Component> t = new ArrayList<>();
        t.add(Component.translatable("mood.rancher_companion." + band.name().toLowerCase()).withStyle(s -> s.withColor(BAND_COLOR[band.ordinal()])));
        t.add(Component.translatable("mood.rancher_companion." + band.name().toLowerCase() + ".desc").withStyle(ChatFormatting.GRAY));
        if (d.food() <= 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.hungry").withStyle(ChatFormatting.RED));
        var owner = d.leader();
        if (owner != null && owner.distanceToSqr(d) > 30 * 30) t.add(Component.translatable("screen.rancher_companion.drekki.reason.far").withStyle(ChatFormatting.RED));
        if (d.petLeft() > 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.pet").withStyle(ChatFormatting.GREEN));
        if (d.homeLift()) t.add(Component.translatable("screen.rancher_companion.drekki.reason.home").withStyle(ChatFormatting.GREEN));
        if (d.soulflameLeft() > 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.soulflame").withStyle(ChatFormatting.RED));
        if (d.kin() > 0) t.add(Component.translatable("screen.rancher_companion.drekki.reason.kin", Math.round(Life.kinBonus(d.kin()))).withStyle(ChatFormatting.GREEN));
        return t;
    }

    /** the offer's yes and no buttons: 9 x 9, at the right of its row */
    private static final int ANSWER = 9, YES_X = INFO_X + INFO_W - 2 * ANSWER - 3, NO_X = INFO_X + INFO_W - ANSWER - 1;

    /** the row the offer sits in (the first free slot), or -1 with none */
    private int offerRow(DrekkiEntity d) {
        if (d.ghost() || !d.traitView().contains("offer")) return -1;
        int n = d.traitView().getList("traits", Tag.TAG_STRING).size();
        return n < Trait.cap(d.stage(), d.traitView().getBoolean("horizons")) ? 26 + n * 10 : -1;
    }

    /** its trait slots by stage: learned ones in green with their tooltip, the offer in gold with yes and no, free ones dim */
    private void traits(GuiGraphics g, DrekkiEntity d, int rx, int ry) {
        List<String> held = new ArrayList<>();
        for (Tag s : d.traitView().getList("traits", Tag.TAG_STRING)) held.add(s.getAsString());
        boolean horizons = d.traitView().getBoolean("horizons");
        int y = 26, slots = Math.max(Trait.cap(d.stage(), horizons), held.size()), offerY = owns(d) ? offerRow(d) : -1;  /* the offer is its owner's */
        for (int i = 0; i < slots; i++) {
            boolean unlocked = horizons && i == slots - 1;  /* the slot a Potion of Horizons unlocked: the last one */
            if (y == offerY) { offer(g, d, d.traitView().getString("offer"), y, rx, ry); if (unlocked) emerald(g, y, rx, ry); y += 10; continue; }
            if (i < held.size()) {
                Component name = Component.translatable("trait.rancher_companion." + held.get(i));
                long readyIn = Math.max(0, d.traitView().getCompound("ready").getLong(held.get(i)) - d.level().getGameTime());
                int tier = 0xFF000000 | Trait.color(held.get(i));  /* its rarity's color: the bullet and the name, dimmer while it recharges */
                if (!unlocked) g.fill(INFO_X, y + 2, INFO_X + 4, y + 6, tier);
                g.drawString(font, name, INFO_X + 7, y, readyIn > 0 ? Art.dim(tier) : tier, false);
                if (readyIn > 0) Art.hourglass(g, INFO_X + 7 + font.width(name) + 3, y);  /* recharging: dimmer name and an hourglass after it */
                int h = 10;
                spot("trait" + i, INFO_X, y - 1, INFO_W, h);
                if (Art.in(rx, ry, INFO_X, y - 1, INFO_W, h)) tip = dev.frosthaven.ranchercompanion.trait.Tips.trait(held.get(i), readyIn, d.ghost());
            } else {
                if (!unlocked) g.fill(INFO_X, y + 2, INFO_X + 4, y + 6, 0xFF3B2A44);
                g.drawString(font, Component.translatable("screen.rancher_companion.drekki.free_slot"), INFO_X + 7, y, Art.DIM, false);
            }
            if (unlocked) emerald(g, y, rx, ry);
            y += 10;
        }
    }

    /** the slot a Potion of Horizons unlocked: an emerald where the other rows have their bullet, with its own tooltip */
    private void emerald(GuiGraphics g, int y, int rx, int ry) {
        g.pose().pushPose();
        g.pose().translate(INFO_X - 3, y - 1, 0);
        g.pose().scale(0.625f, 0.625f, 1);  /* 10 px: the gem itself is about the bullet's size */
        g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD), 0, 0);
        g.pose().popPose();
        spot("horizons", INFO_X - 2, y, 8, 8);
        if (Art.in(rx, ry, INFO_X - 3, y - 1, 10, 10)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.horizons").withStyle(ChatFormatting.GREEN));
    }

    /** the trait it wants to learn: a gold name with its tooltip, then yes (learn it) and no (pass) */
    private void offer(GuiGraphics g, DrekkiEntity d, String id, int y, int rx, int ry) {
        Component name = Component.translatable("trait.rancher_companion." + id);
        /* an offer keeps its rarity's color; a gold "!" stands where the bullet would */
        g.drawString(font, "!", INFO_X + 1, y, 0xFFF0C860, false);
        g.drawString(font, font.plainSubstrByWidth(name.getString(), YES_X - INFO_X - 9), INFO_X + 7, y, 0xFF000000 | Trait.color(id), false);
        spot("offer", INFO_X, y - 1, YES_X - INFO_X - 2, 10);
        if (Art.in(rx, ry, INFO_X, y - 1, YES_X - INFO_X - 2, 10)) {
            List<Component> t = new ArrayList<>(dev.frosthaven.ranchercompanion.trait.Tips.trait(id, 0, false));
            t.add(Component.translatable("screen.rancher_companion.drekki.offer").withStyle(ChatFormatting.GOLD));
            tip = t;
        }
        answer(g, YES_X, y - 1, true, rx, ry);
        answer(g, NO_X, y - 1, false, rx, ry);
    }

    /** a 9 x 9 button: a check on green (learn) or a cross on red (pass), lighter on hover */
    private void answer(GuiGraphics g, int x, int y, boolean yes, int rx, int ry) {
        boolean hover = Art.in(rx, ry, x, y, ANSWER, ANSWER);
        spot(yes ? "offer_yes" : "offer_no", x, y, ANSWER, ANSWER);
        int edge = yes ? 0xFF2F5A30 : 0xFF6A2630, face = yes ? (hover ? 0xFF5FA85C : 0xFF467F44) : (hover ? 0xFFC0505A : 0xFF8E3A44), mark = 0xFFF4F0E0;
        g.fill(x, y, x + ANSWER, y + ANSWER, edge);
        g.fill(x + 1, y + 1, x + ANSWER - 1, y + ANSWER - 1, face);
        if (yes) {  /* a check: down-right two, then up-right four */
            for (int i = 0; i < 2; i++) g.fill(x + 2 + i, y + 4 + i, x + 3 + i, y + 5 + i, mark);
            for (int i = 0; i < 4; i++) g.fill(x + 4 + i, y + 5 - i, x + 5 + i, y + 6 - i, mark);
        } else for (int i = 0; i < 5; i++) {  /* a cross */
            g.fill(x + 2 + i, y + 2 + i, x + 3 + i, y + 3 + i, mark);
            g.fill(x + 6 - i, y + 2 + i, x + 7 - i, y + 3 + i, mark);
        }
        if (hover) tip = List.of(Component.translatable("screen.rancher_companion.drekki.offer_" + (yes ? "yes" : "no")).withStyle(yes ? ChatFormatting.GREEN : ChatFormatting.RED),
            Component.translatable("screen.rancher_companion.drekki.offer_" + (yes ? "yes" : "no") + ".desc").withStyle(ChatFormatting.GRAY));
    }

    /** the three stance buttons at the foot of the info well, whichever tab is open (spec, Combat; design page, UI tab) */
    private void stances(GuiGraphics g, DrekkiEntity d, int rx, int ry) {
        if (d.ghost()) return;  /* a ghost neither fights nor takes orders: no stance buttons (Shane, 2026-11-26) */
        int y = WELL_BOTTOM - STANCE - 2;
        for (Life.Stance s : Life.Stance.values()) {
            int x = INFO_X + s.ordinal() * (STANCE + 2);
            boolean on = d.stance() == s, over = Art.in(rx, ry, x, y, STANCE, STANCE), hover = over;
            spot("stance" + s.ordinal(), x, y, STANCE, STANCE);
            g.blit(SPR, x, y, SX + (hover && !on ? 2 : 0) * STANCE, STANCE_Y, STANCE, STANCE);
            if (on) g.renderOutline(x, y, STANCE, STANCE, Art.ON);  /* the chosen one: a green border, nothing else */
            g.blit(SPR, x + 3, y + 3, SX + s.ordinal() * 8, ICON_Y, 8, 8);
            if (over) tip = List.of(Component.translatable("stance.rancher_companion." + s.name().toLowerCase()).withStyle(ChatFormatting.WHITE),
                    Component.translatable("stance.rancher_companion." + s.name().toLowerCase() + ".desc").withStyle(ChatFormatting.GRAY));
        }
    }

    /** the button slots at the foot of the info well, counted from the right: 1 the right-most, 0 next, -1 next */
    private static int moveX(int i) { return INFO_X + INFO_W - (2 - i) * (STANCE + 2) + 2; }

    /** Return home and Check out: its owner, Take out, or the player it is out with (Send back); Stop mentoring shows to
     *  Manage too (the server asks each) */
    private static boolean showsHome(DrekkiEntity d) {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        return dev.frosthaven.ranchercompanion.ranch.Access.owner(p, d.owner()) || p.getUUID().equals(d.keeper()) && d.move() > 0
            || dev.frosthaven.ranchercompanion.ranch.Access.may(p, d, dev.frosthaven.ranchercompanion.ranch.Access.Group.TAKE_OUT) || d.job() == 0 && d.move() == 0 && d.mentoring();
    }

    /** the trait offer is its owner's to answer */
    private static boolean owns(DrekkiEntity d) { return dev.frosthaven.ranchercompanion.ranch.Access.owner(net.minecraft.client.Minecraft.getInstance().player, d.owner()); }

    /** Stay and Follow show on a checked-out drekki that is not at work */
    private static boolean showsMoves(DrekkiEntity d) { return d.move() > 0 && d.job() == 0 && !d.ghost(); }

    /** Return home or Check out: one fixed place, with Stay (0) and Follow (1) to its right when they show (Shane, 2026-11-28) */
    private static int homeX(DrekkiEntity d) { return moveX(-1); }

    /** Stay and Follow at the foot of the info well, right aligned, every stage of a checked-out drekki (spec, Stay and follow) */
    private void moves(GuiGraphics g, DrekkiEntity d, int rx, int ry) {
        if (d.ghost()) return;  /* nor Stay and Follow */
        int y = WELL_BOTTOM - STANCE - 2;
        for (int i = 0; i < 2; i++) {
            int x = moveX(i);  /* Return home, then Stay and Follow at the right */
            String key = i == 0 ? "stay" : "follow";
            boolean on = d.isStaying() == (i == 0), over = Art.in(rx, ry, x, y, STANCE, STANCE), hover = over;
            spot(key, x, y, STANCE, STANCE);
            g.blit(SPR, x, y, SX + (hover && !on ? 2 : 0) * STANCE, STANCE_Y, STANCE, STANCE);
            if (on) g.renderOutline(x, y, STANCE, STANCE, Art.ON);
            g.blit(SPR, x + 3, y + 3, SX + (3 + i) * 8, ICON_Y, 8, 8);
            if (over) tip = List.of(Component.translatable("move.rancher_companion." + key).withStyle(ChatFormatting.WHITE),
                Component.translatable("move.rancher_companion." + key + ".desc").withStyle(ChatFormatting.GRAY));
        }
    }

    /** Return home on a drekki that is out or employed (its tooltip names the job), Check out on one at its hatchery; left
     *  of Stay and Follow when they show */
    private void homeButton(GuiGraphics g, DrekkiEntity d, boolean away, int rx, int ry) {
        int x = homeX(d), y = WELL_BOTTOM - STANCE - 2;
        boolean over = Art.in(rx, ry, x, y, STANCE, STANCE);
        boolean mentor = !away && d.mentoring();  /* its hatchery's mentor: Stop mentoring in Check out's place (Shane, 2026-11-28) */
        spot(away ? "recall" : mentor ? "stop_mentoring" : "check_out", x, y, STANCE, STANCE);
        g.blit(SPR, x, y, SX + (over ? 2 : 0) * STANCE, STANCE_Y, STANCE, STANCE);
        g.blit(SPR, x + 3, y + 3, SX + (away || mentor ? 5 : 4) * 8, ICON_Y, 8, 8);
        if (!over) return;
        if (mentor) tip = List.of(Component.translatable("move.rancher_companion.stop_mentoring").withStyle(ChatFormatting.WHITE),
            Component.translatable("move.rancher_companion.stop_mentoring.desc").withStyle(ChatFormatting.GRAY));
        else if (!away) tip = List.of(Component.translatable("move.rancher_companion.check_out").withStyle(ChatFormatting.WHITE),
            Component.translatable("move.rancher_companion.check_out.desc").withStyle(ChatFormatting.GRAY));
        /* at a job: Employed, its job in cyan, then what the button does (Shane, 2026-11-28) */
        else if (d.job() > 0) tip = List.of(Component.translatable("screen.rancher_companion.where.employed").withStyle(ChatFormatting.WHITE),
            dev.frosthaven.ranchercompanion.ranch.Seats.title(d.job()).copy().withStyle(ChatFormatting.AQUA),
            Component.translatable("move.rancher_companion.recall.desc").withStyle(ChatFormatting.GRAY));
        else if (d.lent() && !owns(d)) tip = List.of(Component.translatable("screen.rancher_companion.drekki.send_back").withStyle(ChatFormatting.WHITE),
            Component.translatable("screen.rancher_companion.drekki.send_back.desc").withStyle(ChatFormatting.GRAY));  /* the borrower's Send back */
        else tip = List.of(Component.translatable("move.rancher_companion.recall").withStyle(ChatFormatting.WHITE),
            Component.translatable("move.rancher_companion.home.desc").withStyle(ChatFormatting.GRAY));
    }

    /** a line wrapped inside the info well, as vanilla wraps text: 10 px a row; returns the next y */
    private int text(GuiGraphics g, Component line, int y, int color) {
        for (FormattedCharSequence row : font.split(line, INFO_W)) { g.drawString(font, row, INFO_X, y, color, false); y += 10; }
        return y;
    }

    /** Sophisticated's Open Backpack key over the bag it wears opens that bag (spec, Accessory: bags) */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (deals.lending != null) { deals.lending.key(keyCode, scanCode, modifiers); return true; }
        if (menu.gear && menu.drekki != null && hoveredSlot != null && hoveredSlot.index == 2 && hoveredSlot.hasItem() && menu.getCarried().isEmpty()
            && dev.frosthaven.ranchercompanion.item.Bags.sophisticated()
            && dev.frosthaven.ranchercompanion.compat.sophisticated.client.SophKeys.isOpenKey(keyCode, scanCode)) {
            if (!owns(menu.drekki)) { DrekkiDeals.bagRefused(menu.drekki); return true; }
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, DrekkiMenu.BAG);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int mods) { if (deals.lending != null) { deals.lending.typed(c, mods); return true; } return super.charTyped(c, mods); }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        double rx = mx - leftPos, ry = my - topPos;
        if (deals.lending != null) { if (button == 0) deals.lending.click(mx, my, button); return true; }
        if (button == 0 && deals.click(menu.drekki, rx, ry)) { click(); return true; }
        if (button == 0 && Art.in(rx, ry, TAB1, 4, TAB_W, TAB_H)) { traitsTab = false; click(); return true; }
        if (button == 0 && Art.in(rx, ry, TAB2, 4, TAB_W, TAB_H)) { traitsTab = true; click(); return true; }
        DrekkiEntity d = menu.drekki;
        /* right-click the bag it wears to open it, as a placed shulker box opens (spec, Accessory: bags); a left click still takes it */
        if (button == 1 && menu.gear && d != null && menu.getCarried().isEmpty() && menu.slots.get(2).hasItem()
            && Art.in(rx, ry, DrekkiMenu.HAT_X, DrekkiMenu.ACCESSORY_Y, 16, 16)) {
            if (!owns(d)) { DrekkiDeals.bagRefused(d); return true; }  /* its bag's contents are its owner's (the server refuses too) */
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, DrekkiMenu.BAG);
            click();
            return true;
        }
        int offerY = d == null || !traitsTab || !owns(d) ? -1 : offerRow(d);
        if (button == 0 && offerY >= 0) for (int b = 0; b < 2; b++)
            if (Art.in(rx, ry, b == 0 ? YES_X : NO_X, offerY - 1, ANSWER, ANSWER)) {
                if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, b == 0 ? DrekkiMenu.LEARN : DrekkiMenu.PASS);
                click();
                return true;
            }
        if (button == 0 && d != null && d.stage() >= 2 && !d.ghost()) for (Life.Stance s : Life.Stance.values()) {
            int x = INFO_X + s.ordinal() * (STANCE + 2), y = WELL_BOTTOM - STANCE - 2;
            if (Art.in(rx, ry, x, y, STANCE, STANCE)) {
                if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, s.ordinal());
                click();
                return true;
            }
        }
        if (button == 0 && d != null && !d.ghost() && showsHome(d) && Art.in(rx, ry, homeX(d), WELL_BOTTOM - STANCE - 2, STANCE, STANCE)) {
            int id = d.job() > 0 || d.move() > 0 ? DrekkiMenu.RECALL : d.mentoring() ? DrekkiMenu.STOP_MENTORING : DrekkiMenu.CHECK_OUT;
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
            click();
            return true;
        }
        if (button == 0 && d != null && d.move() > 0 && d.job() == 0 && !d.ghost()) for (int i = 0; i < 2; i++)
            if (Art.in(rx, ry, moveX(i), WELL_BOTTOM - STANCE - 2, STANCE, STANCE)) {
                if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, i == 0 ? DrekkiMenu.STAY : DrekkiMenu.FOLLOW);
                click();
                return true;
            }
        return super.mouseClicked(mx, my, button);
    }

    private void click() {
        if (minecraft != null) minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (testMouse != null) { mx = testMouse[0]; my = testMouse[1]; }
        super.render(g, mx, my, pt);
        if (deals.lending != null) { deals.lending.render(g, mx, my, pt); return; }
        if (tip != null && menu.getCarried().isEmpty()) Art.tip(g, font, tip, true, mx, my);
        else renderTooltip(g, mx, my);
    }
}
