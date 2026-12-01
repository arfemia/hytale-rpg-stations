package com.ziggfreed.rpgstations.owner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.ziggfreed.common.owner.OwnerLift;
import com.ziggfreed.common.owner.OwnerLifts;

/**
 * The shapes of an extension's numbers an owner form cannot address as the file spells them, each a list of rows or a
 * formula's terms that an owner file replaces whole, read by a form as ONE list of words and written back as the leaf
 * the file takes ({@link OwnerLifts#words}): the two below, a station page's finds-log counts ({@link #pageShow}) and a
 * per-worker formula's base and weights ({@link #formula}). One word list is one leaf of the form, so a save never
 * writes two halves of one list:
 *
 * <ul>
 *   <li>{@link #contributions}: a station action's per-cycle contribution rows ({@code PerCycleContributions}), one
 *       word {@code Param=Amount} per row, the row named by its {@code Param} (its {@code Channel} where it has none).
 *       A row can be changed or taken out; a row the pack does not have cannot be added, since its channel is the
 *       pack's to name.</li>
 *   <li>{@link #ladder}: a ladder's floors ({@code ContributionScale.Floors}, {@code Pace.Ladder.Floors} and the
 *       other ladders of the same shape), one word {@code Min=Scale} per floor, matched to the pack's floors by place so
 *       each floor keeps the bounds it was authored with ({@code Conditions}); a floor past the pack's last starts with
 *       none.</li>
 * </ul>
 *
 * <p>Each write puts the rows back only when they read otherwise than the layer under the owner's word; a list equal to
 * the packs' writes nothing, so it keeps following them.
 */
public final class ExtensionOwnerLifts {

    private ExtensionOwnerLifts() {
    }

    /**
     * @param formPath the path the form names ({@code ContributionWords})
     * @param leaf     the file's own leaf, an array of {@code {Channel, Param, Amount}} rows
     */
    @Nonnull
    public static OwnerLift contributions(@Nonnull String formPath, @Nonnull String leaf) {
        return OwnerLifts.words(formPath,
                entry -> {
                    JsonArray rows = arrayAt(entry, leaf);
                    if (rows == null) {
                        return null;
                    }
                    List<String> out = new ArrayList<>();
                    for (JsonElement row : rows) {
                        if (row.isJsonObject()) {
                            String key = rowKey(row.getAsJsonObject());
                            String amount = OwnerLifts.text(row.getAsJsonObject().get("Amount"));
                            if (key != null && amount != null) {
                                out.add(key + "=" + amount);
                            }
                        }
                    }
                    return out;
                },
                (words, entry) -> {
                    Map<String, Object> out = new LinkedHashMap<>();
                    if (words == null || words.isEmpty()) {
                        out.put(leaf, null);
                        return out;
                    }
                    JsonArray base = baseArray(entry, leaf);
                    JsonArray below = arrayAt(entry.below(), leaf);
                    JsonArray rows = new JsonArray();
                    for (String word : words) {
                        int eq = word.indexOf('=');
                        String key = eq <= 0 ? "" : word.substring(0, eq).trim();
                        String raw = eq < 0 ? "" : word.substring(eq + 1).trim();
                        if (key.isEmpty() || raw.isEmpty()) {
                            throw new IllegalArgumentException("'" + word + "' is not a name, an equals sign and an amount");
                        }
                        JsonObject row = rowNamed(base, key);
                        if (row == null) {
                            row = rowNamed(below, key);
                        }
                        if (row == null) {
                            throw new IllegalArgumentException("has no row named '" + key
                                    + "': a row can be changed or left out here, not added");
                        }
                        row.add("Amount", new JsonPrimitive(number(raw, word)));
                        rows.add(row);
                    }
                    out.put(leaf, sameAsBelow(rows, entry, leaf) ? null : OwnerLifts.javaValue(rows));
                    return out;
                });
    }

    /**
     * @param formPath the path the form names ({@code ContributionLadderWords})
     * @param leaf     the dotted path of the ladder's {@code Floors} array inside an entry
     */
    @Nonnull
    public static OwnerLift ladder(@Nonnull String formPath, @Nonnull String leaf) {
        return OwnerLifts.words(formPath,
                entry -> {
                    JsonArray floors = arrayAt(entry, leaf);
                    if (floors == null) {
                        return null;
                    }
                    List<String> out = new ArrayList<>();
                    for (JsonElement floor : floors) {
                        if (floor.isJsonObject()) {
                            String min = OwnerLifts.text(floor.getAsJsonObject().get("Min"));
                            String scale = OwnerLifts.text(floor.getAsJsonObject().get("Scale"));
                            out.add((min == null ? "0" : min) + "=" + (scale == null ? "1" : scale));
                        }
                    }
                    return out;
                },
                (words, entry) -> {
                    Map<String, Object> out = new LinkedHashMap<>();
                    if (words == null || words.isEmpty()) {
                        out.put(leaf, null);
                        return out;
                    }
                    JsonArray below = arrayAt(entry.below(), leaf);
                    JsonArray base = below != null ? below : baseArray(entry, leaf);
                    List<Double> mins = new ArrayList<>();
                    List<String[]> parsed = new ArrayList<>();
                    for (String word : words) {
                        int eq = word.indexOf('=');
                        String min = eq <= 0 ? "" : word.substring(0, eq).trim();
                        String scale = eq < 0 ? "" : word.substring(eq + 1).trim();
                        if (min.isEmpty() || scale.isEmpty()) {
                            throw new IllegalArgumentException("'" + word + "' is not a threshold, an equals sign and a multiple");
                        }
                        mins.add(number(min, word));
                        parsed.add(new String[] {min, scale, word});
                    }
                    JsonArray floors = new JsonArray();
                    for (int i = 0; i < parsed.size(); i++) {
                        JsonObject floor = floorFor(base, mins, i);
                        floor.add("Min", new JsonPrimitive(mins.get(i)));
                        floor.add("Scale", new JsonPrimitive(number(parsed.get(i)[1], parsed.get(i)[2])));
                        floors.add(floor);
                    }
                    out.put(leaf, sameAsBelow(floors, entry, leaf) ? null : OwnerLifts.javaValue(floors));
                    return out;
                });
    }

    /**
     * A station page's finds-log counts ({@code Page.Sections[].Log.Show}), one or two words a section that keeps a log:
     * {@code <Id>.Base=<n>} (the count with no rank) and, when the section's formula has a weighted term, {@code <Id>.Weight=<n>}
     * (what each point of that term adds, the first one). A section is named by its {@code Id}; a section or a leaf
     * the pack does not have cannot be added. The write puts the whole {@code Page.Sections} list back with the changed
     * leaves only when it reads otherwise than the layer under the owner's word.
     *
     * @param formPath the path the form names ({@code PageShowWords})
     */
    @Nonnull
    public static OwnerLift pageShow(@Nonnull String formPath) {
        final String leaf = "Page.Sections";
        return OwnerLifts.words(formPath,
                entry -> {
                    JsonArray sections = arrayAt(entry, leaf);
                    if (sections == null) {
                        return null;
                    }
                    List<String> out = new ArrayList<>();
                    for (JsonElement element : sections) {
                        JsonObject show = element.isJsonObject() ? showOf(element.getAsJsonObject()) : null;
                        String id = element.isJsonObject() ? OwnerLifts.text(element.getAsJsonObject().get("Id")) : null;
                        if (show == null || id == null) {
                            continue;
                        }
                        String base = OwnerLifts.text(show.get("Base"));
                        out.add(id + ".Base=" + (base == null ? "0" : base));
                        JsonObject term = firstTerm(show);
                        String weight = term == null ? null : OwnerLifts.text(term.get("Weight"));
                        if (term != null) {
                            out.add(id + ".Weight=" + (weight == null ? "1" : weight));
                        }
                    }
                    return out;
                },
                (words, entry) -> {
                    Map<String, Object> out = new LinkedHashMap<>();
                    if (words == null || words.isEmpty()) {
                        out.put(leaf, null);
                        return out;
                    }
                    JsonArray rows = new JsonArray();
                    JsonArray base = baseArray(entry, leaf);
                    if (base == null) {
                        throw new IllegalArgumentException("has no page sections to change");
                    }
                    for (JsonElement element : base) {
                        rows.add(element.deepCopy());
                    }
                    for (String word : words) {
                        int eq = word.indexOf('=');
                        int dot = word.lastIndexOf('.', eq < 0 ? word.length() : eq);
                        if (eq <= 0 || dot <= 0 || dot > eq) {
                            throw new IllegalArgumentException("'" + word + "' is not a section, a dot, Base or Weight, an equals sign and a number");
                        }
                        String id = word.substring(0, dot).trim();
                        String which = word.substring(dot + 1, eq).trim();
                        double value = number(word.substring(eq + 1).trim(), word);
                        JsonObject show = null;
                        for (JsonElement element : rows) {
                            if (element.isJsonObject() && id.equalsIgnoreCase(OwnerLifts.text(element.getAsJsonObject().get("Id")))) {
                                show = showOf(element.getAsJsonObject());
                            }
                        }
                        if (show == null) {
                            throw new IllegalArgumentException("has no section '" + id + "' that counts a log: a section cannot be added here");
                        }
                        if ("Base".equalsIgnoreCase(which)) {
                            show.add("Base", new JsonPrimitive(value));
                        } else if ("Weight".equalsIgnoreCase(which) && firstTerm(show) != null) {
                            firstTerm(show).add("Weight", new JsonPrimitive(value));
                        } else {
                            throw new IllegalArgumentException("'" + word + "' names " + which + ", which this section does not have");
                        }
                    }
                    out.put(leaf, sameAsBelow(rows, entry, leaf) ? null : OwnerLifts.javaValue(rows));
                    return out;
                });
    }

    /**
     * One per-worker formula of an extension (a {@code Work} group's {@code Within}, {@code Max} or {@code QualityMax}),
     * as one list of words: {@code Base=<n>} and one {@code <name>=<weight>} for each weighted term, a term named by its
     * {@code Param} (else its {@code Factor}). A term the pack does not have cannot be added, since which factor counts
     * is the pack's to name, and a formula an extension does not author cannot be started here. The write puts the
     * whole formula back with the changed numbers only when it reads otherwise than the layer under the owner's word.
     *
     * @param formPath the path the form names ({@code CarryWithinWords})
     * @param leaf     the dotted path of the formula inside an entry ({@code Work.Carry.Within})
     */
    @Nonnull
    public static OwnerLift formula(@Nonnull String formPath, @Nonnull String leaf) {
        return OwnerLifts.words(formPath,
                entry -> {
                    JsonObject formula = objectAt(entry, leaf);
                    if (formula == null) {
                        return null;
                    }
                    List<String> out = new ArrayList<>();
                    String base = OwnerLifts.text(formula.get("Base"));
                    out.add("Base=" + (base == null ? "0" : base));
                    JsonArray terms = arrayAt(formula, "Factors");
                    if (terms != null) {
                        for (JsonElement term : terms) {
                            String name = term.isJsonObject() ? termName(term.getAsJsonObject()) : null;
                            if (name != null) {
                                String weight = OwnerLifts.text(term.getAsJsonObject().get("Weight"));
                                out.add(name + "=" + (weight == null ? "1" : weight));
                            }
                        }
                    }
                    return out;
                },
                (words, entry) -> {
                    Map<String, Object> out = new LinkedHashMap<>();
                    if (words == null || words.isEmpty()) {
                        out.put(leaf, null);
                        return out;
                    }
                    JsonObject own = objectAt(entry.owner(), leaf);
                    JsonObject start = own != null ? own : objectAt(entry.below(), leaf);
                    if (start == null) {
                        throw new IllegalArgumentException("has no " + leaf + " to change: the pack's extension starts it");
                    }
                    JsonObject formula = start.deepCopy();
                    for (String word : words) {
                        int eq = word.lastIndexOf('=');
                        String name = eq <= 0 ? "" : word.substring(0, eq).trim();
                        String raw = eq < 0 ? "" : word.substring(eq + 1).trim();
                        if (name.isEmpty() || raw.isEmpty()) {
                            throw new IllegalArgumentException("'" + word + "' is not Base or a factor's name, an equals sign and a number");
                        }
                        double value = number(raw, word);
                        if ("Base".equalsIgnoreCase(name)) {
                            formula.add("Base", new JsonPrimitive(value));
                            continue;
                        }
                        JsonObject term = termNamed(arrayAt(formula, "Factors"), name);
                        if (term == null) {
                            throw new IllegalArgumentException("has no factor named '" + name
                                    + "': a factor can be changed here, not added");
                        }
                        term.add("Weight", new JsonPrimitive(value));
                    }
                    JsonObject below = objectAt(entry.below(), leaf);
                    out.put(leaf, below != null && below.equals(formula) ? null : OwnerLifts.javaValue(formula));
                    return out;
                });
    }

    /** A formula term's name: its {@code Param}, else its {@code Factor}. */
    @Nullable
    private static String termName(@Nonnull JsonObject term) {
        String param = OwnerLifts.text(term.get("Param"));
        if (param != null && !param.isBlank()) {
            return param.trim();
        }
        String factor = OwnerLifts.text(term.get("Factor"));
        return factor == null || factor.isBlank() ? null : factor.trim();
    }

    /** The term {@code name} names (any case), the live object inside {@code terms}, or null. */
    @Nullable
    private static JsonObject termNamed(@Nullable JsonArray terms, @Nonnull String name) {
        if (terms == null) {
            return null;
        }
        for (JsonElement term : terms) {
            if (term.isJsonObject()) {
                String own = termName(term.getAsJsonObject());
                if (own != null && own.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) {
                    return term.getAsJsonObject();
                }
            }
        }
        return null;
    }

    @Nullable
    private static JsonObject objectAt(@Nullable JsonObject root, @Nonnull String path) {
        JsonElement found = OwnerLifts.elementAt(root, path);
        return found != null && found.isJsonObject() ? found.getAsJsonObject() : null;
    }

    /** The {@code Log.Show} object of a page section, or null when it keeps no counted log. */
    @Nullable
    private static JsonObject showOf(@Nonnull JsonObject section) {
        JsonElement log = section.get("Log");
        JsonElement show = log != null && log.isJsonObject() ? log.getAsJsonObject().get("Show") : null;
        return show != null && show.isJsonObject() ? show.getAsJsonObject() : null;
    }

    /** The first weighted term of a formula, or null. */
    @Nullable
    private static JsonObject firstTerm(@Nonnull JsonObject formula) {
        JsonElement terms = formula.get("Factors");
        if (terms != null && terms.isJsonArray() && !terms.getAsJsonArray().isEmpty()
                && terms.getAsJsonArray().get(0).isJsonObject()) {
            return terms.getAsJsonArray().get(0).getAsJsonObject();
        }
        return null;
    }

    /**
     * The floor a word starts from, so it keeps the bounds the pack gave it: the pack's floor with the same threshold;
     * else, for a threshold the owner changed, the pack's floor at the same place when no word keeps that floor's own
     * threshold; else a fresh floor with no bounds.
     */
    @Nonnull
    private static JsonObject floorFor(@Nullable JsonArray base, @Nonnull List<Double> mins, int index) {
        if (base != null) {
            for (JsonElement floor : base) {
                if (floor.isJsonObject() && minOf(floor.getAsJsonObject()) == mins.get(index)) {
                    return floor.getAsJsonObject().deepCopy();
                }
            }
            if (index < base.size() && base.get(index).isJsonObject()
                    && !mins.contains(minOf(base.get(index).getAsJsonObject()))) {
                return base.get(index).getAsJsonObject().deepCopy();
            }
        }
        return new JsonObject();
    }

    private static double minOf(@Nonnull JsonObject floor) {
        JsonElement min = floor.get("Min");
        return min != null && min.isJsonPrimitive() && min.getAsJsonPrimitive().isNumber() ? min.getAsDouble() : 0.0;
    }

    /** The row's name: its {@code Param}, else its {@code Channel}. */
    @Nullable
    private static String rowKey(@Nonnull JsonObject row) {
        String param = OwnerLifts.text(row.get("Param"));
        if (param != null && !param.isBlank()) {
            return param.trim();
        }
        String channel = OwnerLifts.text(row.get("Channel"));
        return channel == null || channel.isBlank() ? null : channel.trim();
    }

    /** A fresh copy of the row {@code key} names (any case), or null. */
    @Nullable
    private static JsonObject rowNamed(@Nullable JsonArray rows, @Nonnull String key) {
        if (rows == null) {
            return null;
        }
        for (JsonElement row : rows) {
            if (row.isJsonObject()) {
                String name = rowKey(row.getAsJsonObject());
                if (name != null && name.toLowerCase(Locale.ROOT).equals(key.toLowerCase(Locale.ROOT))) {
                    return row.getAsJsonObject().deepCopy();
                }
            }
        }
        return null;
    }

    /** The rows a write starts from: the owner's own (they stand whole), else the packs'. */
    @Nullable
    private static JsonArray baseArray(@Nonnull OwnerLift.Entry entry, @Nonnull String leaf) {
        JsonArray own = arrayAt(entry.owner(), leaf);
        return own != null ? own : arrayAt(entry.below(), leaf);
    }

    private static boolean sameAsBelow(@Nonnull JsonArray written, @Nonnull OwnerLift.Entry entry, @Nonnull String leaf) {
        JsonArray below = arrayAt(entry.below(), leaf);
        return below != null && below.equals(written);
    }

    @Nullable
    private static JsonArray arrayAt(@Nullable JsonObject root, @Nonnull String path) {
        JsonElement found = OwnerLifts.elementAt(root, path);
        return found != null && found.isJsonArray() ? found.getAsJsonArray() : null;
    }

    private static double number(@Nonnull String raw, @Nonnull String word) {
        try {
            double value = Double.parseDouble(raw);
            if (!Double.isFinite(value)) {
                throw new NumberFormatException(raw);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + word + "' has '" + raw + "', which is not a number");
        }
    }
}
