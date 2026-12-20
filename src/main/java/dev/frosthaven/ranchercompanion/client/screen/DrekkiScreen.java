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
 * view drop-down at the top left (Details, Traits, Stats; 0.11.0) and the name at the right, the hat slot, the drekki's own model (it turns to follow the mouse),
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
    static final int INFO_X = 86, INFO_W = 125; private static final int WELL_TOP = 22, WELL_BOTTOM = 122;
    private static final int[] BAND_COLOR = {0xFFC04050, 0xFFF0B040, 0xFFC9A45A, 0xFF6AA83E, 0xFF7FF0DC};

    /** the view drop-down at the top left (Details, Traits, Stats; 0.11.0): a trait offer opens it on Traits */
    private final ViewPicker views;
    private final TraitsView traitsView = new TraitsView(this);
    net.minecraft.client.gui.Font font() { return font; }
    /** Lend, Take ownership and the "Lent to" label (DrekkiDeals) */
    final DrekkiDeals deals = new DrekkiDeals(this);
    /** where this frame drew each part, in screen coordinates (the self test hovers and clicks them) */
    private final java.util.Map<String, int[]> spots = new java.util.HashMap<>();

    public int[] spot(String key) { return spots.get(key); }
    /** the older self tests' tab clicks: shows a view as a pick from the drop-down does */
    public void showView(String view) { views.view = ViewPicker.View.valueOf(view.toUpperCase()); ViewPicker.last = views.view; }
    /** the self test: the view picker's button (screen coordinates) */
    public int[] viewButton() { return views.buttonSpot(leftPos, topPos); }
    /** the self test: the view picker's row for a view name (details, traits, stats), in screen coordinates */
    public int[] viewRow(String view) { return views.rowSpot(ViewPicker.View.valueOf(view.toUpperCase()), leftPos, topPos); }
    /** the self test: the Lend popup is open; a name typed into it */
    public boolean lending() { return deals.lending != null; }
    public void typeLend(String name) { deals.lendTo(name, false); }
    /** the self test: the names the Lend popup suggests now (empty when its list is hidden) */
    public List<String> lendSuggestions() { return deals.lending == null ? List.of() : deals.lending.suggested(); }
    /** the tooltip drawn last frame, null for none (the self test reads it) */
    public List<Component> shownTip() { return tip; }

    /** the self test's mouse (a cursor moved by the program does not reach a headless window): screen coordinates, or null */
    public static int[] testMouse;

    void spot(String key, int x, int y, int w, int h) { spots.put(key, new int[]{leftPos + x + w / 2, topPos + y + h / 2}); }
    /** what the mouse is over this frame, set while drawing, shown after */
    List<Component> tip;
    /** this frame's tip is a stat row's: drawn at the window's right edge, not under the mouse */
    private boolean tipRight;

    public DrekkiScreen(DrekkiMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 220;
        views = new ViewPicker(SPR, INFO_X + INFO_W + 6, menu.traitsTab ? ViewPicker.View.TRAITS : ViewPicker.last);  /* right-aligned with the info well */
        imageHeight = 220;
        inventoryLabelY = 10000;  /* the steel panel needs no label */
    }

    @Override
    protected void init() {
        super.init();
        deals.lending = null;  /* a resize moves the screen: the Lend popup placed at open closes, as a cancel would */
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
        ModelView.drawWithEffect(g, "drekki/" + d.getId(), d, leftPos + 29, topPos + 23, 50, 98, k);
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
        if (me == null || menu.locked()) return;
        if (menu.gear && menu.courierBag() && menu.slots.get(2).hasItem() && !menu.gearLocked(me)) {  /* a mail courier's bag: held while hired,
            dimmed; the bag's own tooltip shows over the whole slot (Shane, 2026-12-20: a reason tip hid it) */
            var sl = menu.slots.get(2);
            g.fill(sl.x, sl.y, sl.x + 16, sl.y + 16, 0x99170e1b);
            spot("gear_slot2", sl.x, sl.y, 16, 16);
        }
        if (!menu.gearLocked(me)) return;
        for (int i = 0; i < menu.gearSlots(); i++) {
            if (!menu.slotLocked(me, i)) continue;  /* a borrower's barding slot */
            var sl = menu.slots.get(i);
            g.fill(sl.x, sl.y, sl.x + 16, sl.y + 16, 0x99170e1b);
            spot("gear_slot" + i, sl.x, sl.y, 16, 16);
            if (Art.in(rx, ry, sl.x, sl.y, 16, 16)) tip = DrekkiTips.gearLocked(menu.drekki.lent());
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        DrekkiEntity d = menu.drekki;
        tip = null;
        tipRight = false;
        spots.clear();
        pickX = -1;
        if (menu.gear) spot("accessory", DrekkiMenu.HAT_X, DrekkiMenu.ACCESSORY_Y, 16, 16);  /* the self test right-clicks the bag here */
        int rx = mx - leftPos, ry = my - topPos;
        /* the name only (2026-11-20: no stage, no ghost tag), at the right where the tabs were; the view picker has the left */
        /* the name at the left, the view drop-down at the right (Shane, 2026-12-08) */
        /* who it is out with when that is not its owner ("Lent to Sam", "Lent by Alex", "With Sam"): small, on the name's row
           after the name, so it shows at every stage (2026-12-08: below the mood a Mature's second heart row left it no room) */
        Component deal = d == null ? null : DrekkiDeals.label(d);
        int room = views.x() - 8 - 4;
        if (deal == null) Art.nameCut(g, font, title, 8, 6, room, Art.THREAD);
        else {
            int dealW = Math.min(Art.smallWidth(font, deal), room / 2), nameW = Math.min(font.width(title), room - dealW - 5);
            Art.nameCut(g, font, title, 8, 6, nameW, Art.THREAD);
            int dx = 8 + nameW + 5, dw = room - nameW - 5;
            Art.smallCut(g, font, deal, dx, 8, dw, Art.GLOW);
            spot("deal_label", dx, 6, Math.min(dw, Art.smallWidth(font, deal)), 9);
            if (Art.in(rx, ry, 8, 4, room, 12) && (Art.smallWidth(font, deal) > dw || font.width(title) > nameW)) tip = List.of(title, deal);
        }
        if (d == null) return;
        spot("view", views.x(), Dropdown.Y, ViewPicker.W, Dropdown.H);
        switch (views.view) {
            case TRAITS -> traitsView.traits(g, d, rx, ry);
            case STATS -> {
                var t = StatsView.draw(g, font, d, INFO_X, INFO_W, rx, ry, (k, b) -> spot(k, b[0], b[1], b[2], b[3]));
                if (t != null) { tip = t; tipRight = ry >= StatsView.TOP + CoatLine.H; }  /* a stat row's hover beside the window, the rows stay in view */
            }
            default -> details(g, d, rx, ry);
        }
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
        boolean pick = dev.frosthaven.ranchercompanion.life.DietPick.shown(d, minecraft.getConnection());  /* a pup: its diet pick in the diet line's place (spec, Pup diet pick) */
        var coat = CoatLine.draw(g, font, d.lineage(), d.rareBloodSeen(), INFO_W, x, ty, rx, ry, (k, b) -> spot(k, b[0], b[1], b[2], b[3]));  /* the Details view's coat line (the same as Stats) */
        if (coat != null) tip = coat;
        ty += CoatLine.H + 2;
        /* the astral name in its eye color (Dormant's brown is too dark on the panel: dim instead), its tooltip on hover,
           the same lines as the chat message when it settles */
        ty = astral(g, d, x, ty, rx, ry) + 2;
        ty = pick ? dietPick(g, d, x, ty, rx, ry) : text(g, diet, ty, Art.THREAD) + 2;
        if (d.ghost()) return;  /* a ghost has no mood (Shane, 2026-11-26): no line, no buffs; it shows again after rebirth */
        Life.Band band = d.band();
        Component bandName = Component.translatable("mood.rancher_companion." + band.name().toLowerCase());
        Component mood = Component.translatable("screen.rancher_companion.drekki.mood", "");
        g.drawString(font, mood, x, ty, Art.THREAD, false);
        int bx = x + font.width(mood);
        g.drawString(font, bandName, bx, ty, BAND_COLOR[band.ordinal()], false);
        if (Art.in(rx, ry, x, ty - 1, font.width(mood) + font.width(bandName), 10)) tip = DrekkiTips.mood(d, band, BAND_COLOR[band.ordinal()]);
        spot("mood", x, ty - 1, font.width(mood) + font.width(bandName), 10);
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

    /** where the diet pick's cells start this frame (screen-relative; -1 when not drawn) */
    private int pickX = -1, pickY;

    /** "Diet:" and the pick's cells (Random and the four diets), the current one rimmed; dimmed with the reason on hover
     *  for a viewer without Breed. Returns the next line's y */
    private int dietPick(GuiGraphics g, DrekkiEntity d, int x, int ty, int rx, int ry) {
        Component label = Component.translatable("screen.rancher_companion.drekki.diet", "");
        g.drawString(font, label, x, ty, Art.THREAD, false);
        var me = net.minecraft.client.Minecraft.getInstance().player; boolean live = menu.mayPickDiet(me);
        pickX = x + font.width(label); pickY = ty - 2;
        int over = DietIcons.selector(g, pickX, pickY, dev.frosthaven.ranchercompanion.life.DietPick.of(d), live, rx, ry);
        for (int p = 0; p <= Diet.values().length; p++) spot("diet_pick" + p, pickX + p * DietIcons.STEP, pickY, DietIcons.CELL, DietIcons.CELL);
        if (over >= 0) tip = DietIcons.tip(over, live ? null : Component.translatable(d.lent() && me != null && me.getUUID().equals(d.keeper())
            ? "screen.rancher_companion.drekki.diet_pick.lent" : "screen.rancher_companion.drekki.diet_pick.locked"));
        return ty + 12;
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
    static boolean owns(DrekkiEntity d) { return dev.frosthaven.ranchercompanion.ranch.Access.owner(net.minecraft.client.Minecraft.getInstance().player, d.owner()); }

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
        if (over) tip = DrekkiTips.home(d, away, mentor, owns(d));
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
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && views.open()) { views.close(); return true; }  /* Escape closes the open view list first */
        if (menu.gear && menu.drekki != null && hoveredSlot != null && hoveredSlot.index == 2 && hoveredSlot.hasItem() && menu.getCarried().isEmpty()
            && dev.frosthaven.ranchercompanion.item.Bags.sophisticated()
            && dev.frosthaven.ranchercompanion.compat.sophisticated.client.SophKeys.isOpenKey(keyCode, scanCode)) {
            if (!menu.mayOpenBag(minecraft.player)) { DrekkiDeals.bagRefused(menu.drekki); return true; }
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
        if (button == 0 && menu.drekki != null && views.click(mx, my, leftPos, topPos)) { click(); return true; }
        DrekkiEntity d = menu.drekki;
        /* right-click the bag it wears to open it, as a placed shulker box opens (spec, Accessory: bags); a left click still takes it */
        if (button == 1 && menu.gear && d != null && menu.getCarried().isEmpty() && menu.slots.get(2).hasItem()
            && Art.in(rx, ry, DrekkiMenu.HAT_X, DrekkiMenu.ACCESSORY_Y, 16, 16)) {
            if (!menu.mayOpenBag(minecraft.player)) { DrekkiDeals.bagRefused(d); return true; }  /* its owner, Manage, its borrower (the server asks too) */
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, DrekkiMenu.BAG);
            click();
            return true;
        }
        if (button == 0 && d != null && views.view == ViewPicker.View.DETAILS && pickX >= 0 && dev.frosthaven.ranchercompanion.life.DietPick.shown(d, minecraft.getConnection()) && menu.mayPickDiet(minecraft.player))
            for (int p = 0; p <= Diet.values().length; p++)
                if (Art.in(rx, ry, pickX + p * DietIcons.STEP, pickY, DietIcons.CELL, DietIcons.CELL)) {
                    if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, dev.frosthaven.ranchercompanion.life.DietPick.BUTTON + p);
                    click(); return true;
                }
        int offerY = d == null || views.view != ViewPicker.View.TRAITS || !owns(d) ? -1 : TraitsView.offerRow(d);
        if (button == 0 && offerY >= 0) for (int b = 0; b < 2; b++)
            if (Art.in(rx, ry, b == 0 ? TraitsView.YES_X : TraitsView.NO_X, offerY - 1, TraitsView.ANSWER, TraitsView.ANSWER)) {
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
        ModelView.pointer(mx, my);
        super.render(g, mx, my, pt);
        if (deals.lending != null) { deals.lending.render(g, mx, my, pt); return; }
        if (menu.drekki != null) {
            var t = views.button(g, font, leftPos, topPos, mx, my);
            if (t != null && tip == null) tip = t;
            if (views.open()) { views.list(g, font, leftPos, topPos, mx, my); return; }  /* no tooltip over the open list */
        }
        if (tip != null && menu.getCarried().isEmpty()) Art.tip(g, font, tip, true, tipRight ? leftPos + imageWidth - 8 : mx, tipRight ? topPos + 26 : my);
        else renderTooltip(g, mx, my);
    }
}
