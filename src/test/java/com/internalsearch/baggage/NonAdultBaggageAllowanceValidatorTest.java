package com.internalsearch.baggage;

import com.internalsearch.baggage.NonAdultBaggageAllowanceValidator.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 非成人行李额校验的测试用例，覆盖以下场景：
 *
 * 1. 非成人有行李额 → 校验通过
 * 2. 非成人无行李额 → 校验失败
 * 3. 儿童无行李额，成人有 → 降级补全为成人额度
 * 4. 婴儿无行李额 → 降级补全为0
 * 5. 混合场景（成人+儿童+婴儿）
 */
public class NonAdultBaggageAllowanceValidatorTest {

    private final NonAdultBaggageAllowanceValidator validator = new NonAdultBaggageAllowanceValidator();

    public static void main(String[] args) {
        NonAdultBaggageAllowanceValidatorTest test = new NonAdultBaggageAllowanceValidatorTest();

        test.testNonAdultWithBaggage_ShouldPass();
        test.testNonAdultWithoutBaggage_ShouldFail();
        test.testChildFallbackFromAdult();
        test.testInfantFallbackToZero();
        test.testMixedPassengers();
        test.testEmptyInput();
        test.testAllAdults_NoNonAdultValidation();

        System.out.println("\nAll tests passed!");
    }

    void testNonAdultWithBaggage_ShouldPass() {
        PassengerSegment child = createSegment("SEG-1", PassengerType.CHD, "CA", "PEKSHA",
                new BaggageAllowance(20, 1, "20kg"));

        ValidationResult result = validator.validate(Arrays.asList(child));

        assertEqual(true, result.isAllPresent(), "testNonAdultWithBaggage: should pass");
        assertEqual(1, result.getTotalNonAdultSegments(), "testNonAdultWithBaggage: total count");
        assertEqual(1, result.getSegmentsWithBaggage(), "testNonAdultWithBaggage: with baggage count");
        System.out.println("PASS: testNonAdultWithBaggage_ShouldPass");
    }

    void testNonAdultWithoutBaggage_ShouldFail() {
        PassengerSegment child = createSegment("SEG-1", PassengerType.CHD, "CA", "PEKSHA", null);

        ValidationResult result = validator.validate(Arrays.asList(child));

        assertEqual(false, result.isAllPresent(), "testNonAdultWithoutBaggage: should fail");
        assertEqual(1, result.getMissingSegments().size(), "testNonAdultWithoutBaggage: missing count");
        System.out.println("PASS: testNonAdultWithoutBaggage_ShouldFail");
    }

    void testChildFallbackFromAdult() {
        PassengerSegment adult = createSegment("SEG-1", PassengerType.ADT, "MU", "PVGCAN",
                new BaggageAllowance(23, 1, "23kg free"));
        PassengerSegment child = createSegment("SEG-1", PassengerType.CHD, "MU", "PVGCAN", null);

        List<PassengerSegment> segments = new ArrayList<>(Arrays.asList(adult, child));
        ValidationResult result = validator.validateAndEnrich(segments);

        assertEqual(true, result.isAllPresent(), "testChildFallback: should pass after enrichment");
        assertEqual(1, result.getSegmentsWithFallback(), "testChildFallback: fallback count");

        BaggageAllowance enriched = child.getBaggageAllowance();
        assertNotNull(enriched, "testChildFallback: baggage should be enriched");
        assertEqual(23, enriched.getWeightInKg(), "testChildFallback: weight should match adult");
        assertEqual(true, enriched.isFallback(), "testChildFallback: should be marked as fallback");
        System.out.println("PASS: testChildFallbackFromAdult");
    }

    void testInfantFallbackToZero() {
        PassengerSegment adult = createSegment("SEG-1", PassengerType.ADT, "CZ", "CANCTU",
                new BaggageAllowance(30, 2, "30kg"));
        PassengerSegment infant = createSegment("SEG-1", PassengerType.INF, "CZ", "CANCTU", null);

        List<PassengerSegment> segments = new ArrayList<>(Arrays.asList(adult, infant));
        ValidationResult result = validator.validateAndEnrich(segments);

        assertEqual(true, result.isAllPresent(), "testInfantFallback: should pass after enrichment");

        BaggageAllowance enriched = infant.getBaggageAllowance();
        assertNotNull(enriched, "testInfantFallback: baggage should be enriched");
        assertEqual(0, enriched.getWeightInKg(), "testInfantFallback: infant weight should be 0");
        assertEqual(0, enriched.getPieceCount(), "testInfantFallback: infant piece should be 0");
        assertEqual(true, enriched.isFallback(), "testInfantFallback: should be marked as fallback");
        System.out.println("PASS: testInfantFallbackToZero");
    }

    void testMixedPassengers() {
        PassengerSegment adult = createSegment("SEG-1", PassengerType.ADT, "CA", "PEKLHR",
                new BaggageAllowance(23, 2, "2PC"));
        PassengerSegment child = createSegment("SEG-1", PassengerType.CNN, "CA", "PEKLHR",
                new BaggageAllowance(23, 2, "2PC"));
        PassengerSegment infant = createSegment("SEG-1", PassengerType.INF, "CA", "PEKLHR", null);

        List<PassengerSegment> segments = new ArrayList<>(Arrays.asList(adult, child, infant));
        ValidationResult result = validator.validateAndEnrich(segments);

        assertEqual(2, result.getTotalNonAdultSegments(), "testMixed: non-adult count");
        assertEqual(true, result.isAllPresent(), "testMixed: all present after enrichment");
        assertEqual(1, result.getSegmentsWithFallback(), "testMixed: one fallback (infant only)");
        System.out.println("PASS: testMixedPassengers");
    }

    void testEmptyInput() {
        ValidationResult result = validator.validate(new ArrayList<>());

        assertEqual(0, result.getTotalNonAdultSegments(), "testEmpty: no non-adults");
        assertEqual(true, result.isAllPresent(), "testEmpty: should pass vacuously");
        System.out.println("PASS: testEmptyInput");
    }

    void testAllAdults_NoNonAdultValidation() {
        PassengerSegment adult1 = createSegment("SEG-1", PassengerType.ADT, "MU", "PVGNRT",
                new BaggageAllowance(23, 2, "2PC"));
        PassengerSegment adult2 = createSegment("SEG-1", PassengerType.ADT, "MU", "PVGNRT",
                new BaggageAllowance(23, 2, "2PC"));

        ValidationResult result = validator.validate(Arrays.asList(adult1, adult2));

        assertEqual(0, result.getTotalNonAdultSegments(), "testAllAdults: no non-adults");
        assertEqual(true, result.isAllPresent(), "testAllAdults: should pass");
        System.out.println("PASS: testAllAdults_NoNonAdultValidation");
    }

    // --- Helper methods ---

    private PassengerSegment createSegment(String segmentId, PassengerType paxType,
                                           String airline, String route,
                                           BaggageAllowance baggage) {
        PassengerSegment seg = new PassengerSegment();
        seg.setSegmentId(segmentId);
        seg.setPassengerType(paxType);
        seg.setAirlineCode(airline);
        seg.setRoute(route);
        seg.setBaggageAllowance(baggage);
        return seg;
    }

    private void assertEqual(Object expected, Object actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError(message + " - Expected: " + expected + ", Actual: " + actual);
        }
    }

    private void assertNotNull(Object obj, String message) {
        if (obj == null) {
            throw new AssertionError(message + " - Expected non-null value");
        }
    }
}
