package com.ziggfreed.rpgstations.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.ziggfreed.common.validation.Finding;
import com.ziggfreed.rpgstations.asset.ExtensionAsset;
import com.ziggfreed.rpgstations.asset.StationPage;

/** The page coverage of the extension validator: a section the page would skip, show empty or word with a missing key. */
class StationValidatorPageTest {

    private static ExtensionAsset withPage(StationPage.Section... sections) {
        return ExtensionAsset.of("pagetest", null, null).withPage(StationPage.of(sections));
    }

    private static Set<String> codes(List<Finding> findings) {
        return findings.stream().map(Finding::code).collect(Collectors.toSet());
    }

    @Test
    void aSectionWithNoIdOrNoGroupsOrAMissingKeyIsReported() throws Exception {
        StationPage.Section bare = StationPage.Section.of(null, "page.missing", null, null, null);
        Set<String> codes = codes(StationValidator.validatePages(List.of(withPage(bare)), key -> false, id -> true));
        assertTrue(codes.contains("PAGE_SECTION_NO_ID"));
        assertTrue(codes.contains("PAGE_SECTION_EMPTY"));
        assertTrue(codes.contains("PAGE_TEXT_KEY_UNKNOWN"));
    }

    @Test
    void aRepeatedIdIsReportedAndAGoodSectionIsClean() throws Exception {
        StationPage.Section first = StationPage.Section.of("Finds", "page.finds", null, null,
                StationPage.Log.of(null));
        StationPage.Section again = StationPage.Section.of("finds", "page.finds", null, null,
                StationPage.Log.of(null));
        assertEquals(Set.of(), codes(StationValidator.validatePages(List.of(withPage(first)), key -> true, id -> true)));
        assertEquals(Set.of("PAGE_SECTION_DUPLICATE_ID"),
                codes(StationValidator.validatePages(List.of(withPage(first, again)), key -> true, id -> true)));
    }
}
