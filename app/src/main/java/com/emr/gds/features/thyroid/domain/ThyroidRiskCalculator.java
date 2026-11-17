package com.emr.gds.features.thyroid.domain;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Utility class for Endocrinology-specific calculations and risk assessments.
 */
public class ThyroidRiskCalculator {

    /**
     * Estimates full replacement Levothyroxine dose (1.6 mcg/kg).
     * For elderly or cardiac patients, start lower.
     */
    public static double calculateFullReplacementDose(double weightKg) {
        return Math.round(weightKg * 1.6);
    }

    /** ATA 2015: a metastatic lymph node of 3 cm or larger is a high-risk feature. */
    public static final double ATA_HIGH_RISK_NODE_SIZE_CM = 3.0;
    /** ATA 2015: more than 5 involved nodes (all &lt; 3 cm) is an intermediate-risk feature. */
    public static final int ATA_INTERMEDIATE_NODE_COUNT = 5;

    /**
     * Simplified ATA 2015 Risk Stratification for Differentiated Thyroid Cancer.
     * Returns a risk level string (Low, Intermediate, High).
     */
    public static String calculateAtaRisk(
            boolean grossExtrathyroidalExtension,
            boolean incompleteResection,
            boolean distantMetastases,
            boolean aggressiveHistology, // e.g., Tall cell, hobnail, columnar
            boolean vascularInvasion,
            int numberOfLymphNodes,
            double largestNodeSizeCm
    ) {
        // HIGH RISK (includes pN1 with any metastatic node >= 3 cm)
        if (grossExtrathyroidalExtension || incompleteResection || distantMetastases
                || largestNodeSizeCm >= ATA_HIGH_RISK_NODE_SIZE_CM) {
            return "High Risk";
        }

        // INTERMEDIATE RISK (> 5 involved nodes, all < 3 cm)
        if (aggressiveHistology || vascularInvasion || numberOfLymphNodes > ATA_INTERMEDIATE_NODE_COUNT) {
            return "Intermediate Risk";
        }

        // LOW RISK (Default if no adverse features)
        return "Low Risk";
    }

    /**
     * ACR TI-RADS Calculator with a single echogenic-foci selection.
     * Equivalent to {@link #calculateTiRads(TiRadsFeature, TiRadsFeature, TiRadsFeature, TiRadsFeature, Collection)}
     * with one focus type.
     */
    public static TiRadsResult calculateTiRads(
            TiRadsFeature composition,
            TiRadsFeature echogenicity,
            TiRadsFeature shape,
            TiRadsFeature margin,
            TiRadsFeature echogenicFoci
    ) {
        return calculateTiRads(composition, echogenicity, shape, margin, Set.of(echogenicFoci));
    }

    /**
     * ACR TI-RADS Calculator.
     * Echogenic foci are additive in ACR TI-RADS: every focus type present contributes its points
     * (e.g. macrocalcifications + punctate foci = 1 + 3). An empty collection means "none".
     */
    public static TiRadsResult calculateTiRads(
            TiRadsFeature composition,
            TiRadsFeature echogenicity,
            TiRadsFeature shape,
            TiRadsFeature margin,
            Collection<TiRadsFeature> echogenicFoci
    ) {
        requireCategory(composition, TiRadsCategory.COMPOSITION);
        requireCategory(echogenicity, TiRadsCategory.ECHOGENICITY);
        requireCategory(shape, TiRadsCategory.SHAPE);
        requireCategory(margin, TiRadsCategory.MARGIN);
        Objects.requireNonNull(echogenicFoci, "echogenicFoci");

        Set<TiRadsFeature> foci = EnumSet.noneOf(TiRadsFeature.class);
        for (TiRadsFeature focus : echogenicFoci) {
            requireCategory(focus, TiRadsCategory.ECHOGENIC_FOCI);
            foci.add(focus); // de-duplicate: each focus type counts once
        }

        int score = composition.points + echogenicity.points + shape.points + margin.points;
        for (TiRadsFeature focus : foci) {
            score += focus.points;
        }

        String level;
        String recommendation;

        if (score <= 1) {
            // ACR lists TR1 as 0 points and TR2 as 2 points; 1 point is reachable
            // (e.g. mixed cystic/solid + anechoic) and is treated as TR1 here.
            level = "TR1 (Benign)";
            recommendation = "No FNA required.";
        } else if (score == 2) {
            level = "TR2 (Not Suspicious)";
            recommendation = "No FNA required.";
        } else if (score == 3) {
            level = "TR3 (Mildly Suspicious)";
            recommendation = "FNA if ≥ 2.5 cm. Follow-up if ≥ 1.5 cm.";
        } else if (score <= 6) {
            level = "TR4 (Moderately Suspicious)";
            recommendation = "FNA if ≥ 1.5 cm. Follow-up if ≥ 1.0 cm.";
        } else {
            level = "TR5 (Highly Suspicious)";
            recommendation = "FNA if ≥ 1.0 cm. Follow-up if ≥ 0.5 cm.";
        }

        return new TiRadsResult(score, level, recommendation);
    }

    private static void requireCategory(TiRadsFeature feature, TiRadsCategory expected) {
        Objects.requireNonNull(feature, expected + " is required");
        if (feature.category != expected) {
            throw new IllegalArgumentException(feature + " is not a " + expected + " feature");
        }
    }

    public enum TiRadsCategory { COMPOSITION, ECHOGENICITY, SHAPE, MARGIN, ECHOGENIC_FOCI }

    public static class TiRadsResult {
        public final int score;
        public final String level;
        public final String recommendation;

        public TiRadsResult(int score, String level, String recommendation) {
            this.score = score;
            this.level = level;
            this.recommendation = recommendation;
        }
    }

    public enum TiRadsFeature {
        // Composition
        COMP_CYSTIC_SPONGI("Cystic or almost completely cystic / Spongiform", 0, TiRadsCategory.COMPOSITION),
        COMP_MIXED("Mixed cystic and solid", 1, TiRadsCategory.COMPOSITION),
        COMP_SOLID("Solid or almost completely solid", 2, TiRadsCategory.COMPOSITION),

        // Echogenicity
        ECHO_ANECHOIC("Anechoic", 0, TiRadsCategory.ECHOGENICITY),
        ECHO_HYPER_ISO("Hyperechoic or Isoechoic", 1, TiRadsCategory.ECHOGENICITY),
        ECHO_HYPO("Hypoechoic", 2, TiRadsCategory.ECHOGENICITY),
        ECHO_VERY_HYPO("Very hypoechoic", 3, TiRadsCategory.ECHOGENICITY),

        // Shape
        SHAPE_WIDER("Wider-than-tall", 0, TiRadsCategory.SHAPE),
        SHAPE_TALLER("Taller-than-wide", 3, TiRadsCategory.SHAPE),

        // Margin
        MARGIN_SMOOTH("Smooth / Ill-defined", 0, TiRadsCategory.MARGIN),
        MARGIN_LOBULATED("Lobulated or irregular", 2, TiRadsCategory.MARGIN),
        MARGIN_EXTRA("Extrathyroidal extension", 3, TiRadsCategory.MARGIN),

        // Echogenic Foci
        FOCI_NONE("None or large comet-tail artifacts", 0, TiRadsCategory.ECHOGENIC_FOCI),
        FOCI_MACRO("Macrocalcifications", 1, TiRadsCategory.ECHOGENIC_FOCI),
        FOCI_RIM("Peripheral (rim) calcifications", 2, TiRadsCategory.ECHOGENIC_FOCI),
        FOCI_PUNCTATE("Punctate echogenic foci", 3, TiRadsCategory.ECHOGENIC_FOCI);

        public final String description;
        public final int points;
        public final TiRadsCategory category;

        TiRadsFeature(String description, int points, TiRadsCategory category) {
            this.description = description;
            this.points = points;
            this.category = category;
        }
        
        @Override
        public String toString() {
            return description + " (" + points + "pts)";
        }
    }
}
