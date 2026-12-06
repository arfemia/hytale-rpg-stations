package com.ziggfreed.rpgstations.owner;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nonnull;

import com.ziggfreed.common.owner.OwnerAssetFile;
import com.ziggfreed.common.owner.OwnerFileBindings;
import com.ziggfreed.common.owner.OwnerLift;
import com.ziggfreed.common.owner.OwnerLifts;
import com.ziggfreed.common.ui.owner.OwnerMenu;
import com.ziggfreed.rpgstations.asset.ExtensionAsset;
import com.ziggfreed.rpgstations.asset.RpgStationsSettingsAsset;
import com.ziggfreed.rpgstations.i18n.RpgMsg;
import com.ziggfreed.rpgstations.station.ExtensionCatalog;
import com.ziggfreed.rpgstations.station.SettingsCatalog;

/**
 * This mod's section of the owner menu ({@code /zigadmin}) and the owner files its forms write: the engine settings
 * ({@code settings.json}) and the station extensions ({@code extensions.json}), each in the mod's data folder
 * ({@link #FOLDER}, CommonLib's {@link OwnerAssetFile}), read leaf by leaf over the pack's entry. The forms themselves
 * are data ({@code Server/ZiggfreedCommon/OwnerForms/RpgStations/*.json}) and name the section by id; a pack may ship
 * forms over the same files.
 *
 * <p>The extension file's word lifts ({@link ExtensionOwnerLifts}) give a form the lists an owner file takes whole:
 * {@value #CONTRIBUTION_WORDS} (a station action's per-cycle contribution rows, named by their {@code Param}), one
 * {@code ...LadderWords} path for each ladder of floors, {@value #PAGE_SHOW_WORDS} (a station page's finds-log counts)
 * and one path for each per-worker {@code Work} formula ({@link #WORK_FORMULA_WORDS}, CommonLib's
 * {@link OwnerLifts#formula}).
 */
public final class RpgStationsOwnerMenu {

    /** This mod's section of the owner menu, by its id: what its owner forms' {@code Section} names. */
    public static final String SECTION = "rpgstations";

    /** The section's place on the owner menu, after Mob Scaling's and Kweebec Nightmare's. */
    public static final int SECTION_ORDER = 320;

    /** The lang key of the section's heading. */
    public static final String SECTION_KEY = "ui.owner.section";

    /**
     * Where this mod's owner files live: its data folder once setup hands it over, else {@code mods/RpgStations};
     * their binding ids start {@code RpgStations/}.
     */
    public static final OwnerAssetFile.Folder FOLDER = new OwnerAssetFile.Folder("RpgStations", "rpgstations");

    /** The owner file an owner form names for the engine settings. */
    public static final String SETTINGS_BINDING = FOLDER.bindingId("settings.json");

    /** The owner file an owner form (this mod's or a pack's) names for the station extensions. */
    public static final String EXTENSIONS_BINDING = FOLDER.bindingId("extensions.json");

    /** The form path of an extension's per-cycle contribution rows, one {@code Param=Amount} word per row. */
    public static final String CONTRIBUTION_WORDS = "ContributionWords";

    /** The form path of the ladder over the contribution amounts, one {@code Min=Scale} word per floor. */
    public static final String CONTRIBUTION_LADDER_WORDS = "ContributionLadderWords";

    /** The form path of an extension's pace ladder. */
    public static final String PACE_LADDER_WORDS = "PaceLadderWords";

    /** The form path of an extension's yield ladder. */
    public static final String YIELD_LADDER_WORDS = "YieldLadderWords";

    /** The form path of an extension's tool wear ladder. */
    public static final String WEAR_LADDER_WORDS = "WearLadderWords";

    /** The form path of an extension's crafting share ladder. */
    public static final String SHARE_LADDER_WORDS = "ShareLadderWords";

    /** The form path of a station page's finds-log counts, one {@code <Id>.Base} or {@code <Id>.Weight} word per leaf. */
    public static final String PAGE_SHOW_WORDS = "PageShowWords";

    /**
     * The form paths of an extension's per-worker {@code Work} formulas, one {@code Base=<n>} word and one
     * {@code <factor>=<weight>} word per term ({@link OwnerLifts#formula}), each to the leaf beside it.
     */
    public static final Map<String, String> WORK_FORMULA_WORDS = Map.of(
            "CarryWithinWords", "Work.Carry.Within",
            "OverflowWithinWords", "Work.Overflow.Within",
            "LoadAllQualityMaxWords", "Work.LoadAll.QualityMax",
            "HeapMaxWords", "Work.Heap.Max",
            "HeapQualityMaxWords", "Work.Heap.QualityMax",
            "IntakeWithinWords", "Work.Intake.Within",
            "IntakeLinkWords", "Work.Intake.Link",
            "IntakeWaitsWords", "Work.Intake.Waits");

    private static final OwnerAssetFile.Fold<RpgStationsSettingsAsset> SETTINGS_ASSETS = new OwnerAssetFile.Fold<>();
    private static final OwnerAssetFile.Fold<ExtensionAsset> EXTENSION_ASSETS = new OwnerAssetFile.Fold<>();

    private static final OwnerAssetFile<RpgStationsSettingsAsset> SETTINGS = new OwnerAssetFile<>(FOLDER,
            "settings.json", "settings", RpgStationsSettingsAsset.class, RpgStationsSettingsAsset.CODEC,
            SETTINGS_ASSETS, RpgStationsOwnerMenu::refoldSettings);

    private static final OwnerAssetFile<ExtensionAsset> EXTENSIONS = new OwnerAssetFile<>(FOLDER,
            "extensions.json", "extension", ExtensionAsset.class, ExtensionAsset.CODEC, EXTENSION_ASSETS,
            RpgStationsOwnerMenu::refoldExtensions, extensionLifts());

    private RpgStationsOwnerMenu() {
    }

    @Nonnull
    private static List<OwnerLift> extensionLifts() {
        List<OwnerLift> lifts = new ArrayList<>(List.of(
                ExtensionOwnerLifts.contributions(CONTRIBUTION_WORDS, "PerCycleContributions"),
                ExtensionOwnerLifts.ladder(CONTRIBUTION_LADDER_WORDS, "ContributionScale.Floors"),
                ExtensionOwnerLifts.ladder(PACE_LADDER_WORDS, "Pace.Ladder.Floors"),
                ExtensionOwnerLifts.ladder(YIELD_LADDER_WORDS, "Recipe.Yield.Ladder.Floors"),
                ExtensionOwnerLifts.ladder(WEAR_LADDER_WORDS, "Tool.Durability.Ladder.Floors"),
                ExtensionOwnerLifts.ladder(SHARE_LADDER_WORDS, "Recipe.Fallback.CraftingShare.Ladder.Floors"),
                ExtensionOwnerLifts.pageShow(PAGE_SHOW_WORDS)));
        new TreeMap<>(WORK_FORMULA_WORDS).forEach((formPath, leaf) -> lifts.add(OwnerLifts.formula(formPath, leaf)));
        return List.copyOf(lifts);
    }

    /**
     * Point the owner files at the mod's data folder, bind each for CommonLib's owner forms and open the section. Call
     * once from setup, before the assets load (the load events read the files).
     */
    public static void register(@Nonnull Path dataFolder) {
        FOLDER.use(dataFolder);
        OwnerFileBindings.register(SETTINGS.binding());
        OwnerFileBindings.register(EXTENSIONS.binding());
        OwnerMenu.section(SECTION, RpgMsg.tr(SECTION_KEY), SECTION_ORDER);
    }

    /** The settings assets landed: fold them as the pack layer, read the owner file over them, refold the catalog. */
    public static void mergeSettings(@Nonnull Map<String, RpgStationsSettingsAsset> layer) {
        SETTINGS.mergePackLayer(layer);
    }

    /** The extension assets landed: fold them as the pack layer, read the owner file over them, refold the catalog. */
    public static void mergeExtensions(@Nonnull Map<String, ExtensionAsset> layer) {
        EXTENSIONS.mergePackLayer(layer);
    }

    private static void refoldSettings() {
        SettingsCatalog.getInstance().fold(SETTINGS_ASSETS.all(), false);
    }

    private static void refoldExtensions() {
        ExtensionCatalog.getInstance().fold(EXTENSION_ASSETS.all(), false);
    }
}
