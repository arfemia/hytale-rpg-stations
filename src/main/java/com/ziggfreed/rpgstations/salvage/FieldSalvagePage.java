package com.ziggfreed.rpgstations.salvage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.protocol.packets.interface_.Page;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.OpenCustomUIInteraction;
import com.hypixel.hytale.server.core.ui.DropdownEntryInfo;
import com.hypixel.hytale.server.core.ui.LocalizableString;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.asset.EditorSchema;
import com.ziggfreed.common.i18n.Msg;
import com.ziggfreed.common.i18n.NativeNames;
import com.ziggfreed.common.loot.LootRef;
import com.ziggfreed.common.progress.gate.GateSpec;
import com.ziggfreed.common.ui.SettingsUiUtil;
import com.ziggfreed.common.ui.ZigFrame;
import com.ziggfreed.common.ui.kit.Hero;
import com.ziggfreed.common.ui.kit.HeroPainter;
import com.ziggfreed.rpgstations.api.FactorContext;
import com.ziggfreed.rpgstations.api.impl.FactorRegistryImpl;
import com.ziggfreed.rpgstations.i18n.RpgMsg;
import com.ziggfreed.rpgstations.util.Log;

/**
 * The field salvage page ({@code Pages/RpgFieldSalvagePage.ui}), opened by a kit item whose {@code OpenCustomUI} page
 * is {@code "Id": "RpgFieldSalvage"}: a dropdown of the gear in the player's bag (and, with reach, loose gear nearby),
 * what the picked piece breaks down into, and a button that breaks it down ({@link FieldSalvage}). The page lists
 * what the game's own Salvage bench would take and pays what it would give; what a pack adds on top is the kit's
 * {@code Bonus} tables. It is the same page whatever opens it: the kit's {@code Requires} says who may.
 *
 * <p>Every exit answers the client: a refusal says why on the status line, a salvage repaints the list in place and
 * says what it gave. Every value the client sends is read again at the press ({@link FieldSalvage#salvage}).
 */
public final class FieldSalvagePage extends InteractiveCustomUIPage<FieldSalvagePage.Event> {

    /** The page id a kit's {@code OpenCustomUI} names. */
    public static final String PAGE_ID = "RpgFieldSalvage";

    /** The page document. */
    public static final String PAGE_TEMPLATE = "Pages/RpgFieldSalvagePage.ui";

    static final String STATUS = "#RpgFieldSalvageStatus";
    static final String PIECE = "#RpgFieldSalvagePiece";
    static final String GIVES = "#RpgFieldSalvageGives";
    static final String GO = "#RpgFieldSalvageGo";

    static final String ACTION = "Action";
    static final String A_CLOSE = "close";
    static final String A_PICK = "pick";
    static final String A_GO = "go";
    static final String K_PIECE = "@Piece";

    /** What the page's events round-trip: which button, and the dropdown's live value. */
    public static final class Event {

        String action;
        String piece;

        public static final BuilderCodec<Event> CODEC = BuilderCodec.builder(Event.class, Event::new)
                .append(new KeyedCodec<>(ACTION, Codec.STRING),
                        (e, v, info) -> e.action = v, (e, info) -> e.action).add()
                .append(new KeyedCodec<>(K_PIECE, Codec.STRING),
                        (e, v, info) -> e.piece = v, (e, info) -> e.piece).add()
                .build();
    }

    @Nonnull private final Settings settings;
    @Nullable private String selected;

    private FieldSalvagePage(@Nonnull PlayerRef playerRef, @Nonnull Settings settings) {
        super(playerRef, CustomPageLifetime.CanDismissOrCloseThroughInteraction, Event.CODEC);
        this.settings = settings;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd, @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        cmd.append(PAGE_TEMPLATE);
        bind(events);
        try {
            HeroPainter.paint(cmd, new Hero(null, RpgMsg.tr("fieldsalvage.title"), RpgMsg.tr("fieldsalvage.line"), null));
            paintList(cmd, store, ref, null);
        } catch (Throwable t) {
            Log.warn("FIELD SALVAGE page could not paint everything: " + t.getMessage());
        }
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Event data) {
        boolean answered = false;
        try {
            Player player = ref.isValid() ? store.getComponent(ref, Player.getComponentType()) : null;
            answered = player != null && route(ref, store, player, data);
        } catch (Throwable t) {
            Log.warn("FIELD SALVAGE page event failed: " + t.getMessage());
        }
        if (!answered) {
            this.sendUpdate(new UICommandBuilder(), new UIEventBuilder(), false);
        }
    }

    /** Closes, repaints or salvages for one event; false when it sent nothing. */
    private boolean route(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Player player,
            @Nonnull Event data) {
        String action = data.action == null ? "" : data.action;
        if (A_CLOSE.equals(action)) {
            player.getPageManager().setPage(ref, store, Page.None);
            return true;
        }
        if (A_PICK.equals(action)) {
            selected = data.piece;
            UICommandBuilder cmd = new UICommandBuilder();
            paintGives(cmd, store, ref, data.piece);
            this.sendUpdate(cmd, new UIEventBuilder(), false);
            return true;
        }
        if (!A_GO.equals(action)) {
            return false;
        }
        UICommandBuilder cmd = new UICommandBuilder();
        Message refusal = settings.refusal(store, ref, this.playerRef);
        if (refusal != null) {
            SettingsUiUtil.setStatus(cmd, STATUS, refusal, true);
            this.sendUpdate(cmd, new UIEventBuilder(), false);
            return true;
        }
        FieldSalvage.Result result = FieldSalvage.salvage(store, ref, player, this.playerRef,
                data.piece == null ? "" : data.piece, settings.bench(), settings.protectStation(),
                settings.protectAction(), settings.bonus);
        Message line = switch (result.outcome()) {
            case DONE -> RpgMsg.tr("fieldsalvage.done", NativeNames.itemNameMsg(result.piece().getItemId()));
            case NOTHING -> RpgMsg.tr("fieldsalvage.nothing");
            default -> RpgMsg.tr("fieldsalvage.gone");
        };
        selected = null;
        paintList(cmd, store, ref, null);
        SettingsUiUtil.setStatus(cmd, STATUS, line, result.outcome() != FieldSalvage.Outcome.DONE);
        this.sendUpdate(cmd, new UIEventBuilder(), false);
        return true;
    }

    /** The dropdown and what the picked piece gives; with nothing to salvage, the line saying so and the button off. */
    private void paintList(@Nonnull UICommandBuilder cmd, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nullable String keep) {
        List<FieldSalvage.Piece> pieces = FieldSalvage.candidates(store, ref, settings.bench(),
                settings.protectStation(), settings.protectAction());
        List<DropdownEntryInfo> entries = new ArrayList<>();
        String value = null;
        for (FieldSalvage.Piece piece : pieces) {
            String key = piece.key();
            if (value == null || key.equals(keep != null ? keep : selected)) {
                value = key;
            }
            String nameKey = FieldSalvage.nameKeyOf(piece.stack().getItemId());
            LocalizableString label = nameKey != null ? LocalizableString.fromMessageId(nameKey)
                    : LocalizableString.fromString(piece.stack().getItemId());
            entries.add(new DropdownEntryInfo(label, key));
        }
        cmd.set(PIECE + ".Entries", entries);
        if (value != null) {
            cmd.set(PIECE + ".Value", value);
        }
        cmd.set(GO + ".Disabled", value == null);
        paintGives(cmd, store, ref, value);
        if (value == null) {
            SettingsUiUtil.setStatus(cmd, STATUS, RpgMsg.tr("fieldsalvage.empty"), true);
        }
    }

    /** What the picked piece breaks down into, one line. */
    private void paintGives(@Nonnull UICommandBuilder cmd, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nullable String key) {
        List<Message> parts = new ArrayList<>();
        String[] where = key == null ? new String[0] : key.split(":", 3);
        if (where.length == 3) {
            List<ItemStack> gives = FieldSalvage.returnOf(new ItemStack(where[2], 1), settings.bench());
            for (ItemStack give : gives) {
                if (!parts.isEmpty()) {
                    parts.add(Msg.raw(", "));
                }
                parts.add(RpgMsg.tr("fieldsalvage.gives.one", Msg.num(give.getQuantity()),
                        NativeNames.itemNameMsg(give.getItemId())));
            }
        }
        cmd.set(GIVES + ".TextSpans", parts.isEmpty() ? Msg.raw("") : RpgMsg.tr("fieldsalvage.gives",
                Msg.cat(parts.toArray(new Message[0]))));
    }

    private static void bind(@Nonnull UIEventBuilder events) {
        events.addEventBinding(CustomUIEventBindingType.Activating, ZigFrame.CLOSE, EventData.of(ACTION, A_CLOSE));
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, PIECE,
                EventData.of(ACTION, A_PICK).append(K_PIECE, PIECE + ".Value"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, GO,
                EventData.of(ACTION, A_GO).append(K_PIECE, PIECE + ".Value"), false);
    }

    /** The kit's authored page settings: who may use it, which bench's recipes it reads, and its bonus tables. */
    public static final class Settings {

        @Nullable private GateSpec requires;
        @Nullable private String bench;
        @Nullable private String protectStation;
        @Nullable private String protectAction;
        @Nullable private LootRef bonus;

        public static final BuilderCodec<Settings> CODEC = BuilderCodec.builder(Settings.class, Settings::new)
                .appendInherited(new KeyedCodec<>("Requires", GateSpec.CODEC, false),
                        (s, v) -> s.requires = v, s -> s.requires, (s, p) -> s.requires = p.requires)
                .documentation("Who may open the page: a Requires block (the shape quests use). A player who does "
                        + "not meet it is told what they lack. Anyone when unauthored.").add()
                .appendInherited(new KeyedCodec<>("Bench", Codec.STRING, false),
                        (s, v) -> s.bench = v, s -> s.bench, (s, p) -> s.bench = p.bench)
                .metadata(EditorSchema.defaultValue("Salvagebench"))
                .documentation("The native bench id whose recipes decide what a piece breaks down into. "
                        + "Salvagebench (the game's Salvage bench) when unauthored.").add()
                .appendInherited(new KeyedCodec<>("ProtectStation", Codec.STRING, false),
                        (s, v) -> s.protectStation = v, s -> s.protectStation, (s, p) -> s.protectStation = p.protectStation)
                .metadata(EditorSchema.defaultValue("Disenchanting_Table"))
                .documentation("The station whose protect-list files also say what this page never offers. "
                        + "Disenchanting_Table when unauthored.").add()
                .appendInherited(new KeyedCodec<>("ProtectAction", Codec.STRING, false),
                        (s, v) -> s.protectAction = v, s -> s.protectAction, (s, p) -> s.protectAction = p.protectAction)
                .metadata(EditorSchema.defaultValue("Disenchant"))
                .documentation("The action of that station the protect-list scope is read at. Disenchant when "
                        + "unauthored.").add()
                .appendInherited(new KeyedCodec<>("Bonus", LootRef.CODEC, false),
                        (s, v) -> s.bonus = v, s -> s.bonus, (s, p) -> s.bonus = p.bonus)
                .documentation("Loot tables rolled once for each piece broken down, against that piece (its level, "
                        + "quality and wear are what a table's conditions read), as a station's Bonus is. Nothing "
                        + "when unauthored.").add()
                .build();

        @Nonnull
        String bench() {
            return FieldSalvage.word(bench, "Salvagebench");
        }

        @Nonnull
        String protectStation() {
            return FieldSalvage.word(protectStation, "Disenchanting_Table");
        }

        @Nonnull
        String protectAction() {
            return FieldSalvage.word(protectAction, "Disenchant");
        }

        /** The line a player who may not use the page reads, or null when they may. */
        @Nullable
        Message refusal(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef who) {
            if (requires == null) {
                return null;
            }
            UUID uuid = who.getUuid();
            FactorContext context = FactorContext.builder().store(store).playerRef(who).playerId(uuid)
                    .stationId(FieldSalvage.SOURCE).actionId(FieldSalvage.SOURCE).sessionSeconds(0L).cycleIndex(0)
                    .build();
            return FactorRegistryImpl.getInstance().refusal(requires, context);
        }
    }

    /** The page supplier a kit's {@code OpenCustomUI} reaches. */
    public static final class Supplier implements OpenCustomUIInteraction.CustomPageSupplier {

        @Nullable private Settings settings;

        public static final BuilderCodec<Supplier> CODEC = BuilderCodec.builder(Supplier.class, Supplier::new)
                .append(new KeyedCodec<>("Settings", Settings.CODEC, false),
                        (s, v) -> s.settings = v, s -> s.settings)
                .documentation("The page's settings: who may open it, the bench whose recipes it reads and the bonus "
                        + "tables it rolls. The defaults when unauthored.").add()
                .build();

        @Nullable
        @Override
        public CustomUIPage tryCreate(@Nonnull Ref<EntityStore> ref, @Nonnull ComponentAccessor<EntityStore> accessor,
                @Nonnull PlayerRef playerRef, @Nonnull InteractionContext context) {
            Settings used = settings != null ? settings : new Settings();
            Store<EntityStore> store = ref.getStore();
            Message refusal = used.refusal(store, ref, playerRef);
            if (refusal != null) {
                playerRef.sendMessage(refusal);
                return null;
            }
            return new FieldSalvagePage(playerRef, used);
        }
    }
}
