package com.ziggfreed.rpgstations.owner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.ziggfreed.common.owner.OwnerLift;
import com.ziggfreed.common.owner.OwnerLifts;
import com.ziggfreed.rpgstations.asset.ExtensionAsset;

/**
 * The shape of this mod's owner forms (CommonLib's {@code ShippedOwnerFormsTest} checks only CommonLib's own): every form
 * sits in this mod's menu section, its {@code Order} is its own within the section, its {@code File} is one of the owner
 * files this mod binds, and every word it shows is a key of the en-US lang file. Also the list lifts an extension's rows
 * are written through, and that an owner entry over an extension keeps the leaves it does not write.
 */
class RpgStationsOwnerFormsTest {

    private static final Path RESOURCES = Path.of("src", "main", "resources", "Server");
    private static final Path FORMS = RESOURCES.resolve(Path.of("ZiggfreedCommon", "OwnerForms", "RpgStations"));
    private static final Path LANG = RESOURCES.resolve(Path.of("Languages", "en-US", "rpgstations.lang"));

    private static final Set<String> BOUND = Set.of(
            RpgStationsOwnerMenu.FOLDER.bindingId("settings.json"),
            RpgStationsOwnerMenu.FOLDER.bindingId("extensions.json"));

    @Test
    void everyFormHasItsOwnPlaceInTheSectionAndNamesABoundFileAndRealWords() throws IOException {
        Set<String> keys = langKeys();
        Set<Integer> orders = new HashSet<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(FORMS, "*.json")) {
            for (Path file : files) {
                JsonObject form = read(file);
                String name = file.getFileName().toString();
                assertEquals(RpgStationsOwnerMenu.SECTION, form.get("Section").getAsString(), name + ": Section");
                assertTrue(orders.add(form.get("Order").getAsInt()), name + ": Order is already taken in the section");
                assertTrue(BOUND.contains(form.get("File").getAsString()), name + ": File is not an owner file this mod binds");
                requireKey(keys, form, "Title", name);
                requireKey(keys, form, "Description", name);
                Set<String> paths = new HashSet<>();
                for (JsonElement sectionEl : form.getAsJsonArray("Sections")) {
                    JsonObject section = sectionEl.getAsJsonObject();
                    requireKey(keys, section, "Heading", name);
                    if (section.has("Note")) {
                        requireKey(keys, section, "Note", name);
                    }
                    for (JsonElement fieldEl : section.getAsJsonArray("Fields")) {
                        JsonObject field = fieldEl.getAsJsonObject();
                        assertTrue(paths.add(field.get("Path").getAsString()), name + ": a path is on the form twice");
                        requireKey(keys, field, "Label", name);
                        requireKey(keys, field, "Hint", name);
                    }
                }
            }
        }
        assertFalse(orders.isEmpty(), "no owner form under " + FORMS.toAbsolutePath());
        assertTrue(keys.contains("ui.owner.section"), "the section heading key");
    }

    @Test
    void aContributionWordChangesOneRowAndKeepsItsChannel() {
        OwnerLift lift = ExtensionOwnerLifts.contributions("ContributionWords", "PerCycleContributions");
        OwnerLift.Entry entry = entry("""
                { "PerCycleContributions": [
                    { "Channel": "yourmod:points", "Param": "ALPHA", "Amount": 30.0 },
                    { "Channel": "yourmod:points", "Param": "BETA", "Amount": 15.0 } ] }
                """);

        JsonObject lifted = new JsonObject();
        lifted.add("PerCycleContributions", entry.below().get("PerCycleContributions"));
        lift.lift(lifted);
        assertEquals("[\"ALPHA=30\",\"BETA=15\"]", lifted.get("ContributionWords").toString());

        Map<String, Object> out = lift.lower("ContributionWords", List.of("ALPHA=40", "BETA=15"), entry);
        List<?> rows = (List<?>) out.get("PerCycleContributions");
        assertEquals(2, rows.size());
        Map<?, ?> first = (Map<?, ?>) rows.get(0);
        assertEquals("yourmod:points", first.get("Channel"));
        assertEquals(40.0, ((Number) first.get("Amount")).doubleValue());

        Map<String, Object> same = lift.lower("ContributionWords", List.of("ALPHA=30", "BETA=15"), entry);
        assertNull(same.get("PerCycleContributions"), "rows equal to the packs' write nothing");
        assertTrue(same.containsKey("PerCycleContributions"), "and take an earlier owner word out");

        Map<String, Object> left = lift.lower("ContributionWords", List.of("BETA=15"), entry);
        assertEquals(1, ((List<?>) left.get("PerCycleContributions")).size(), "a row can be left out");

        assertThrows(IllegalArgumentException.class,
                () -> lift.lower("ContributionWords", List.of("GAMMA=5"), entry), "a row cannot be added");
        assertThrows(IllegalArgumentException.class,
                () -> lift.lower("ContributionWords", List.of("ALPHA=lots"), entry), "an amount is a number");
    }

    @Test
    void aPageShowWordChangesOneLeafOfTheSectionAndKeepsTheRest() {
        OwnerLift lift = ExtensionOwnerLifts.pageShow("PageShowWords");
        OwnerLift.Entry entry = entry("""
                { "Page": { "Sections": [
                    { "Id": "Odds", "Odds": { "Items": [ "Coin" ] } },
                    { "Id": "Finds", "Requires": { "Factors": [ { "Factor": "yourmod:technique", "Param": "Log", "Min": 1 } ] },
                      "Log": { "Show": { "Base": -5, "Factors": [ { "Factor": "yourmod:technique", "Param": "Log", "Weight": 15 } ] } } } ] } }
                """);

        JsonObject lifted = new JsonObject();
        lifted.add("Page", entry.below().get("Page"));
        lift.lift(lifted);
        assertEquals("[\"Finds.Base=-5\",\"Finds.Weight=15\"]", lifted.get("PageShowWords").toString());

        Map<String, Object> out = lift.lower("PageShowWords", List.of("Finds.Base=-5", "Finds.Weight=20"), entry);
        List<?> sections = (List<?>) out.get("Page.Sections");
        assertEquals(2, sections.size(), "the other sections stay");
        Map<?, ?> finds = (Map<?, ?>) sections.get(1);
        assertTrue(finds.containsKey("Requires"), "the section keeps its gate");
        Map<?, ?> show = (Map<?, ?>) ((Map<?, ?>) finds.get("Log")).get("Show");
        assertEquals(20.0, ((Number) ((Map<?, ?>) ((List<?>) show.get("Factors")).get(0)).get("Weight")).doubleValue());

        assertNull(lift.lower("PageShowWords", List.of("Finds.Base=-5", "Finds.Weight=15"), entry).get("Page.Sections"),
                "words equal to the packs' write nothing");
        assertThrows(IllegalArgumentException.class,
                () -> lift.lower("PageShowWords", List.of("Odds.Base=3"), entry), "a section with no log is not added to");
    }

    @Test
    void aFormulaWordChangesItsBaseOrAWeightAndKeepsTheRest() {
        OwnerLift lift = OwnerLifts.formula("CarryWithinWords", "Work.Carry.Within");
        OwnerLift.Entry entry = entry("""
                { "Work": { "Carry": { "Within": { "Base": -60,
                    "Factors": [ { "Factor": "yourmod:technique", "Param": "Warm", "Weight": 120 } ], "Clamp": { "Min": 0 } } } } }
                """);

        JsonObject lifted = new JsonObject();
        lifted.add("Work", entry.below().get("Work"));
        lift.lift(lifted);
        assertEquals("[\"Base=-60\",\"Warm=120\"]", lifted.get("CarryWithinWords").toString());

        Map<String, Object> out = lift.lower("CarryWithinWords", List.of("Base=-30", "warm=90"), entry);
        Map<?, ?> within = (Map<?, ?>) out.get("Work.Carry.Within");
        assertEquals(-30.0, ((Number) within.get("Base")).doubleValue());
        Map<?, ?> term = (Map<?, ?>) ((List<?>) within.get("Factors")).get(0);
        assertEquals(90.0, ((Number) term.get("Weight")).doubleValue(), "a factor is named by its Param, any case");
        assertEquals("yourmod:technique", term.get("Factor"), "the factor stays the pack's");
        assertTrue(within.containsKey("Clamp"), "the formula keeps its other leaves");

        assertNull(lift.lower("CarryWithinWords", List.of("Base=-60", "Warm=120"), entry).get("Work.Carry.Within"),
                "words equal to the packs' write nothing");
        assertThrows(IllegalArgumentException.class,
                () -> lift.lower("CarryWithinWords", List.of("Other=5"), entry), "a factor cannot be added");
        assertThrows(IllegalArgumentException.class,
                () -> OwnerLifts.formula("HeapMaxWords", "Work.Heap.Max")
                        .lower("HeapMaxWords", List.of("Base=2"), entry), "a formula the extension lacks is not started");
    }

    @Test
    void aLadderWordKeepsEachFloorsConditionsByPlace() {
        OwnerLift lift = ExtensionOwnerLifts.ladder("ContributionLadderWords", "ContributionScale.Floors");
        OwnerLift.Entry entry = entry("""
                { "ContributionScale": { "Floors": [
                    { "Min": 11, "Scale": 1.5, "Conditions": [ { "Factor": "yourmod:level", "Min": 10 } ] },
                    { "Min": 22, "Scale": 2.0 } ] } }
                """);

        Map<String, Object> out = lift.lower("ContributionLadderWords", List.of("11=1.75", "22=2"), entry);
        List<?> floors = (List<?>) out.get("ContributionScale.Floors");
        Map<?, ?> first = (Map<?, ?>) floors.get(0);
        assertEquals(1.75, ((Number) first.get("Scale")).doubleValue());
        assertTrue(first.containsKey("Conditions"), "the floor keeps the bounds it was authored with");

        assertNull(lift.lower("ContributionLadderWords", List.of("11=1.5", "22=2"), entry).get("ContributionScale.Floors"));
        assertThrows(IllegalArgumentException.class, () -> lift.lower("ContributionLadderWords", List.of("11"), entry));
    }

    @Test
    void aLadderFloorLeftOutDoesNotMoveTheOthersBounds() {
        OwnerLift lift = ExtensionOwnerLifts.ladder("ContributionLadderWords", "ContributionScale.Floors");
        OwnerLift.Entry entry = entry("""
                { "ContributionScale": { "Floors": [
                    { "Min": 11, "Scale": 1.5, "Conditions": [ { "Factor": "yourmod:level", "Min": 10 } ] },
                    { "Min": 22, "Scale": 2.0, "Conditions": [ { "Factor": "yourmod:level", "Min": 25 } ] } ] } }
                """);
        Map<String, Object> out = lift.lower("ContributionLadderWords", List.of("22=2.5"), entry);
        Map<?, ?> only = (Map<?, ?>) ((List<?>) out.get("ContributionScale.Floors")).get(0);
        assertEquals(22.0, ((Number) only.get("Min")).doubleValue());
        assertTrue(only.toString().contains("25"), "the floor keeps its own level bound, not the dropped floor's");
    }

    @Test
    void anOwnerEntryOverAnExtensionKeepsTheLeavesItDoesNotWrite() throws Exception {
        ExtensionAsset below = decode("""
                { "Priority": 3, "Pace": { "Stretch": 2.5, "Clamp": { "Min": 0.42 } },
                  "Recipe": { "Yield": { "Base": 2 } },
                  "PerCycleContributions": [ { "Channel": "yourmod:points", "Param": "ALPHA", "Amount": 30.0 } ] }
                """, null);
        ExtensionAsset over = decode("{ \"Pace\": { \"Stretch\": 1.5 } }", below);

        assertEquals(3, over.effectivePriority());
        assertEquals(1.5, over.getPace().getStretch());
        assertEquals(0.42, over.getPace().getClamp().getMin());
        assertEquals(2, over.getRecipe().getYield().getBase());
        assertEquals(1, over.getPerCycleContributions().length);
    }

    private static ExtensionAsset decode(String json, ExtensionAsset base) throws Exception {
        return ExtensionAsset.CODEC.decodeAndInheritJsonAsset(RawJsonReader.fromJsonString(json), base,
                new AssetExtraInfo<>(new AssetExtraInfo.Data(ExtensionAsset.class, "fixture", null)));
    }

    private static OwnerLift.Entry entry(String below) {
        JsonObject root = JsonParser.parseString(below).getAsJsonObject();
        return new OwnerLift.Entry(new JsonObject(), root.deepCopy(), root);
    }

    private static JsonObject read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static void requireKey(Set<String> keys, JsonObject holder, String member, String form) {
        String full = holder.get(member).getAsString();
        assertTrue(full.startsWith("rpgstations."), form + ": " + member + " " + full + " is not a rpgstations key");
        assertTrue(keys.contains(full.substring("rpgstations.".length())),
                form + ": " + member + " " + full + " is not in the en-US lang file");
    }

    private static Set<String> langKeys() throws IOException {
        Set<String> keys = new HashSet<>();
        for (String line : Files.readAllLines(LANG, StandardCharsets.UTF_8)) {
            int eq = line.indexOf(" = ");
            if (!line.startsWith("#") && eq > 0) {
                keys.add(line.substring(0, eq).trim());
            }
        }
        return keys;
    }
}
