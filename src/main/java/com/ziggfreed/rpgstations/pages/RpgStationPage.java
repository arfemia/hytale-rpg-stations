package com.ziggfreed.rpgstations.pages;

import java.util.List;

import javax.annotation.Nonnull;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.protocol.packets.interface_.Page;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.ziggfreed.common.inventory.PlayerAccess;
import com.ziggfreed.rpgstations.i18n.RpgMsg;
import com.ziggfreed.rpgstations.station.StationPages.SectionView;
import com.ziggfreed.rpgstations.util.Log;

/**
 * The STATION PAGE: a read-only list of sections (a heading and lines each), opened by a crouched press at a station
 * with an empty hand ({@code StationService}). The page owns painting only: what each section says is
 * {@code StationPages.read}'s, so a pack's sections (odds lines, a finds log) show with no code here. Every exit
 * path closes the page, and nothing else can be pressed on it.
 */
public final class RpgStationPage extends InteractiveCustomUIPage<RpgStationPage.PageEventData> {

    private static final String PAGE_TEMPLATE = "Pages/RpgStationPage.ui";
    private static final String HEAD_TEMPLATE = "Pages/RpgStationPageHead.ui";
    private static final String LINE_TEMPLATE = "Pages/RpgStationPageLine.ui";
    private static final String LIST = "#RpgStationPageList";

    private final List<SectionView> sections;

    public RpgStationPage(@Nonnull PlayerRef playerRef, @Nonnull List<SectionView> sections) {
        super(playerRef, CustomPageLifetime.CanDismissOrCloseThroughInteraction, PageEventData.CODEC);
        this.sections = List.copyOf(sections);
    }

    /** Open the page for the registered player {@code ref}; {@code false}, opening nothing, on any missing state. Never throws. */
    public static boolean open(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
            @Nonnull List<SectionView> sections) {
        try {
            PlayerRef playerRef = PlayerAccess.playerRef(store, ref);
            Player player = (Player) store.getComponent(ref, Player.getComponentType());
            if (playerRef == null || player == null) {
                return false;
            }
            player.getPageManager().openCustomPage(ref, store, new RpgStationPage(playerRef, sections));
            return true;
        } catch (Throwable t) {
            Log.fine("RpgStationPage: open failed: " + t.getMessage());
            return false;
        }
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder cmd,
            @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        cmd.append(PAGE_TEMPLATE);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#CloseButton", EventData.of("Action", "close"));
        cmd.set("#RpgStationPageTitle.TextSpans", RpgMsg.tr("page.title"));
        cmd.set("#RpgStationPageHint.TextSpans", RpgMsg.tr("page.hint"));
        int row = 0;
        for (SectionView section : sections) {
            Message title = section.title();
            if (title != null) {
                cmd.append(LIST, HEAD_TEMPLATE);
                cmd.set(LIST + "[" + row + "] #Text.TextSpans", title);
                row++;
            }
            for (Message line : section.lines()) {
                cmd.append(LIST, LINE_TEMPLATE);
                cmd.set(LIST + "[" + row + "] #Text.TextSpans", line);
                row++;
            }
        }
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
            @Nonnull PageEventData data) {
        // The page has one control, its close button: every event closes it, so no default binding is left waiting.
        Player player = (Player) store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getPageManager().setPage(ref, store, Page.None);
        }
    }

    /** The state event this page round-trips: {@code close}. */
    public static final class PageEventData {
        public String action;

        public static final BuilderCodec<PageEventData> CODEC =
                BuilderCodec.builder(PageEventData.class, PageEventData::new)
                        .append(new KeyedCodec<>("Action", Codec.STRING),
                                (d, v, i) -> d.action = v,
                                (d, i) -> d.action)
                        .add()
                        .build();
    }
}
