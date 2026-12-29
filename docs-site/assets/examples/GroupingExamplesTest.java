package com.telamin.fluxtion.example.reference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("interpreted")
class GroupingExamplesTest {
    private List<String> run(String name) { return AnnotatedNodeExamplesTest.run("groupby." + name); }
    private List<String> joins(String name) { return run(name).stream().filter(s -> s.startsWith("join:")).toList(); }
    @Test void innerJoinUpdatesMutableListsAndOmitsUnmatchedKeys() {
        var lines = joins("GroupByJoinSample");
        assertTrue(lines.contains("join:{DEMO_SCHOOL_A=pupils[DEMO_1,DEMO_2]}"), lines.toString());
        assertEquals("join:{DEMO_SCHOOL_A=pupils[DEMO_1,DEMO_2,DEMO_4], DEMO_SCHOOL_B=pupils[DEMO_3,DEMO_5,DEMO_6,DEMO_7]}", lines.getLast());
        assertTrue(lines.stream().noneMatch(s -> s.contains("DEMO_SCHOOL_C") || s.contains("DEMO_SCHOOL_D")));
    }
    @Test void leftJoinKeepsSchoolWithNoPupil() {
        var lines = joins("GroupByLeftOuterJoinSample");
        assertEquals("join:{DEMO_SCHOOL_A=pupils[DEMO_1,DEMO_2], DEMO_SCHOOL_B=pupils[DEMO_3,DEMO_7], DEMO_SCHOOL_C=pupils[]}", lines.getLast());
    }
    @Test void rightJoinKeepsPupilWithNoSchool() {
        var lines = joins("GroupByRightOuterJoinSample");
        assertEquals("join:{DEMO_SCHOOL_A=pupils[DEMO_1,DEMO_2], DEMO_SCHOOL_B=pupils[DEMO_3], DEMO_SCHOOL_C=pupils[DEMO_7]}", lines.getLast());
    }
    @Test void fullJoinKeepsBothUnmatchedSides() {
        var lines = joins("GroupByFullOuterJoinSample");
        assertEquals("join:{DEMO_SCHOOL_A=pupils[DEMO_1,DEMO_2], DEMO_SCHOOL_B=pupils[DEMO_3], DEMO_SCHOOL_C=pupils[DEMO_7], DEMO_SCHOOL_D=pupils[]}", lines.getLast());
    }
    @Test void fieldKeyCountsEachCombination() {
        var lines = run("GroupByFieldsSample");
        int start = lines.lastIndexOf("Pupil count by year/sex ");
        assertTrue(start >= 0, lines.toString());
        assertEquals(List.of("2013_Female: 3", "2013_Male: 2", "2015_Female: 2"),
                lines.subList(start, lines.size()).stream().filter(s -> s.matches("[0-9]{4}_.*")).sorted().toList());
    }
    @Test void mapsCompoundKeysToStrings() {
        var lines = run("GroupByMapKeySample");
        assertEquals(7, lines.size());
        assertEquals("{2013_Female=3, 2013_Male=2, 2015_Female=2}", lines.getLast());
    }
    @Test void deletingGraduatedGroupsHonoursTheYear() {
        var lines = run("GroupByDeleteSample");
        int before2022 = lines.indexOf("graduate before 2022"), before2023 = lines.indexOf("graduate before 2023");
        assertTrue(lines.get(before2022 - 1).contains("2021="), lines.toString());
        assertFalse(lines.get(before2023 - 1).contains("2021="), lines.toString());
        assertTrue(lines.get(before2023 - 1).contains("2022="));
        assertEquals("{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]]}", lines.getLast());
    }
    @Test void countResetsEachKey() {
        assertEquals(List.of("ODD/EVEN map:{odds=1}", "ODD/EVEN map:{evens=1, odds=1}", "--- RESET ---", "ODD/EVEN map:{}",
                "ODD/EVEN map:{odds=1}", "ODD/EVEN map:{odds=2}", "--- RESET ---", "ODD/EVEN map:{}", "ODD/EVEN map:{evens=1}"), run("GroupBySample"));
    }
    @Test void groupedListsKeepDuplicates() {
        var lines = run("GroupByToListSample");
        assertEquals("ODD/EVEN map:{evens=[2, 2], odds=[1, 5, 7]}", lines.get(4));
        assertEquals("ODD/EVEN map:{}", lines.getLast());
    }
    @Test void groupedSetsRemoveDuplicates() {
        var lines = run("GroupByToSetSample");
        assertEquals("ODD/EVEN map:{evens=[2], odds=[1, 5, 7]}", lines.get(lines.size() - 3));
        assertEquals("ODD/EVEN map:{}", lines.getLast());
    }
    @Test void mapsGroupedSetsToRanges() {
        var lines = run("GroupByMapValuesSample");
        assertEquals("ODD/EVEN map:{evens=range [2,2], odds=range [1,7]}", lines.get(lines.size() - 3));
        assertEquals("ODD/EVEN map:{}", lines.getLast());
    }
    @Test void reducesRunningKeyTotals() {
        var lines = run("GroupByReduceSample");
        assertEquals(List.of("REDUCED sum:1", "REDUCED sum:3", "REDUCED sum:8", "REDUCED sum:15", "REDUCED sum:17"),
                lines.stream().filter(s -> s.startsWith("REDUCED")).toList());
    }
    @Test void multiJoinWaitsForRequiredFieldsAndUpdatesOptionalList() {
        var lines = run("MultiJoinSample");
        assertEquals("multi join result : {DEMO_A=55 male UK guardian for: [DEMO_C, DEMO_D], DEMO_B=47 male UK no dependents}", lines.getLast());
        assertTrue(lines.contains("multi join result : {DEMO_A=47 male UK no dependents}"), lines.toString());
    }
}
