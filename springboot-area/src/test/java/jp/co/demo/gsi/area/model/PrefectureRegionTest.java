package jp.co.demo.gsi.area.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class PrefectureRegionTest {

    @Test
    void coversAllPrefecturesOnceWithExpectedRegionCounts() {
        int[] expectedCounts = { 1, 6, 7, 9, 7, 5, 4, 8 };
        PrefectureRegion[] regions = PrefectureRegion.values();
        int[] actualCounts = new int[regions.length];

        assertEquals(expectedCounts.length, regions.length);
        for (int code = 1; code <= 47; code++) {
            final int prefectureCode = code;
            int memberships = 0;
            for (int i = 0; i < regions.length; i++) {
                if (regions[i].includes(prefectureCode)) {
                    memberships++;
                    actualCounts[i]++;
                }
            }
            assertEquals(1, memberships, "prefecture code " + code + " must belong to one region");
        }
        for (int i = 0; i < regions.length; i++) {
            assertEquals(expectedCounts[i], actualCounts[i], regions[i].name());
        }
    }
}
