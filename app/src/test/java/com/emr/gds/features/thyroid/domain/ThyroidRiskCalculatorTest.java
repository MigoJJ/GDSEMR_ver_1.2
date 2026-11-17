package com.emr.gds.features.thyroid.domain;

import com.emr.gds.features.thyroid.domain.ThyroidRiskCalculator.TiRadsFeature;
import com.emr.gds.features.thyroid.domain.ThyroidRiskCalculator.TiRadsResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static com.emr.gds.features.thyroid.domain.ThyroidRiskCalculator.TiRadsFeature.*;
import static org.junit.jupiter.api.Assertions.*;

class ThyroidRiskCalculatorTest {

    // ---------- ATA risk ----------

    private static String ata(int nodes, double sizeCm) {
        return ThyroidRiskCalculator.calculateAtaRisk(false, false, false, false, false, nodes, sizeCm);
    }

    @ParameterizedTest(name = "{0} nodes, {1} cm -> {2}")
    @CsvSource({
            "0, 0.0, Low Risk",
            "5, 2.9, Low Risk",            // <= 5 small nodes
            "6, 2.9, Intermediate Risk",   // > 5 nodes, all < 3 cm
            "1, 3.0, High Risk",           // boundary: node >= 3 cm is high risk
            "1, 4.5, High Risk",
            "10, 3.0, High Risk"           // size criterion outranks node count
    })
    void ataLymphNodeCriteria(int nodes, double sizeCm, String expected) {
        assertEquals(expected, ata(nodes, sizeCm));
    }

    @Test
    void ataHighRiskFeaturesOutrankIntermediate() {
        assertEquals("High Risk",
                ThyroidRiskCalculator.calculateAtaRisk(true, false, false, true, true, 0, 0));
        assertEquals("Intermediate Risk",
                ThyroidRiskCalculator.calculateAtaRisk(false, false, false, false, true, 0, 0));
    }

    // ---------- TI-RADS ----------

    @Test
    void scoreOfOneIsReachableAndTreatedAsTr1() {
        TiRadsResult r = ThyroidRiskCalculator.calculateTiRads(
                COMP_MIXED, ECHO_ANECHOIC, SHAPE_WIDER, MARGIN_SMOOTH, FOCI_NONE);
        assertEquals(1, r.score);
        assertTrue(r.level.startsWith("TR1"));
    }

    @ParameterizedTest(name = "score {0} -> {1}")
    @CsvSource({"0, TR1", "2, TR2", "3, TR3", "4, TR4", "6, TR4", "7, TR5"})
    void levelBoundaries(int expectedScore, String expectedLevel) {
        TiRadsResult r = scoreOf(expectedScore);
        assertEquals(expectedScore, r.score);
        assertTrue(r.level.startsWith(expectedLevel), r.level);
    }

    /** Builds a nodule with the given total score using composition/echogenicity/margin points. */
    private static TiRadsResult scoreOf(int target) {
        TiRadsFeature[] comp = {COMP_CYSTIC_SPONGI, COMP_MIXED, COMP_SOLID};
        TiRadsFeature[] echo = {ECHO_ANECHOIC, ECHO_HYPER_ISO, ECHO_HYPO, ECHO_VERY_HYPO};
        TiRadsFeature[] margin = {MARGIN_SMOOTH, MARGIN_SMOOTH, MARGIN_LOBULATED, MARGIN_EXTRA};
        for (TiRadsFeature c : comp)
            for (TiRadsFeature e : echo)
                for (TiRadsFeature m : margin)
                    if (c.points + e.points + m.points == target)
                        return ThyroidRiskCalculator.calculateTiRads(c, e, SHAPE_WIDER, m, List.of());
        throw new IllegalArgumentException("unreachable score " + target);
    }

    @Test
    void echogenicFociAreAdditive() {
        TiRadsResult r = ThyroidRiskCalculator.calculateTiRads(
                COMP_SOLID, ECHO_HYPO, SHAPE_WIDER, MARGIN_SMOOTH,
                List.of(FOCI_MACRO, FOCI_PUNCTATE));
        assertEquals(2 + 2 + 1 + 3, r.score);
        assertTrue(r.level.startsWith("TR5"));
    }

    @Test
    void emptyFociMeansNoneAndDuplicatesCountOnce() {
        assertEquals(4, ThyroidRiskCalculator.calculateTiRads(
                COMP_SOLID, ECHO_HYPO, SHAPE_WIDER, MARGIN_SMOOTH, List.of()).score);
        assertEquals(7, ThyroidRiskCalculator.calculateTiRads(
                COMP_SOLID, ECHO_HYPO, SHAPE_WIDER, MARGIN_SMOOTH,
                List.of(FOCI_PUNCTATE, FOCI_PUNCTATE)).score);
    }

    @Test
    void singleFocusOverloadMatchesCollectionOverload() {
        assertEquals(
                ThyroidRiskCalculator.calculateTiRads(COMP_SOLID, ECHO_HYPO, SHAPE_TALLER, MARGIN_LOBULATED, List.of(FOCI_RIM)).score,
                ThyroidRiskCalculator.calculateTiRads(COMP_SOLID, ECHO_HYPO, SHAPE_TALLER, MARGIN_LOBULATED, FOCI_RIM).score);
    }

    @Test
    void featureFromWrongCategoryIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ThyroidRiskCalculator.calculateTiRads(
                ECHO_HYPO, ECHO_HYPO, SHAPE_WIDER, MARGIN_SMOOTH, List.of()));
        assertThrows(IllegalArgumentException.class, () -> ThyroidRiskCalculator.calculateTiRads(
                COMP_SOLID, ECHO_HYPO, SHAPE_WIDER, MARGIN_SMOOTH, List.of(MARGIN_EXTRA)));
        assertThrows(NullPointerException.class, () -> ThyroidRiskCalculator.calculateTiRads(
                null, ECHO_HYPO, SHAPE_WIDER, MARGIN_SMOOTH, List.of()));
    }
}
