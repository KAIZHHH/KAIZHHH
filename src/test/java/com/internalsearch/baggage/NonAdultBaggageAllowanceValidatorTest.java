package com.internalsearch.baggage;

import com.internalsearch.baggage.NonAdultBaggageAllowanceValidator.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class NonAdultBaggageAllowanceValidatorTest {

    private final NonAdultBaggageAllowanceValidator validator = new NonAdultBaggageAllowanceValidator();

    public static void main(String[] args) {
        NonAdultBaggageAllowanceValidatorTest t = new NonAdultBaggageAllowanceValidatorTest();
        t.testChildWithBaggage();
        t.testChildWithoutBaggage_FallbackFromAdult();
        t.testInfantWithoutBaggage_FallbackToZero();
        t.testMixedPassengers();
        t.testEmptyInput();
        t.testAllAdults();
        t.testChildNoBaggage_NoAdultEither();
        System.out.println("\nAll tests passed!");
    }

    void testChildWithBaggage() {
        PassengerSegment child = seg("S1", PassengerType.CHD, "CA", "PEKSHA",
                new BaggageAllowance(20, 1, "20kg"));
        ValidationResult r = validator.computeNonAdultBaggageAllowance(Arrays.asList(child));

        eq(true, r.isAllPresent(), "childWithBaggage: all present");
        eq(1, r.getSegmentsWithBaggage(), "childWithBaggage: count");
        System.out.println("PASS: testChildWithBaggage");
    }

    void testChildWithoutBaggage_FallbackFromAdult() {
        PassengerSegment adult = seg("S1", PassengerType.ADT, "MU", "PVGCAN",
                new BaggageAllowance(23, 1, "23kg"));
        PassengerSegment child = seg("S1", PassengerType.CHD, "MU", "PVGCAN", null);

        List<PassengerSegment> segs = new ArrayList<>(Arrays.asList(adult, child));
        ValidationResult r = validator.computeNonAdultBaggageAllowance(segs);

        eq(true, r.isAllPresent(), "childFallback: present");
        eq(1, r.getSegmentsWithFallback(), "childFallback: fallback count");
        notNull(child.getBaggageAllowance(), "childFallback: enriched");
        eq(23, child.getBaggageAllowance().getWeightInKg(), "childFallback: weight");
        eq(true, child.getBaggageAllowance().isFallback(), "childFallback: marked");
        System.out.println("PASS: testChildWithoutBaggage_FallbackFromAdult");
    }

    void testInfantWithoutBaggage_FallbackToZero() {
        PassengerSegment adult = seg("S1", PassengerType.ADT, "CZ", "CANCTU",
                new BaggageAllowance(30, 2, "30kg"));
        PassengerSegment infant = seg("S1", PassengerType.INF, "CZ", "CANCTU", null);

        List<PassengerSegment> segs = new ArrayList<>(Arrays.asList(adult, infant));
        ValidationResult r = validator.computeNonAdultBaggageAllowance(segs);

        eq(true, r.isAllPresent(), "infantFallback: present");
        eq(0, infant.getBaggageAllowance().getWeightInKg(), "infantFallback: weight=0");
        eq(0, infant.getBaggageAllowance().getPieceCount(), "infantFallback: piece=0");
        System.out.println("PASS: testInfantWithoutBaggage_FallbackToZero");
    }

    void testMixedPassengers() {
        PassengerSegment adult = seg("S1", PassengerType.ADT, "CA", "PEKLHR",
                new BaggageAllowance(23, 2, "2PC"));
        PassengerSegment child = seg("S1", PassengerType.CNN, "CA", "PEKLHR",
                new BaggageAllowance(23, 2, "2PC"));
        PassengerSegment infant = seg("S1", PassengerType.INF, "CA", "PEKLHR", null);

        List<PassengerSegment> segs = new ArrayList<>(Arrays.asList(adult, child, infant));
        ValidationResult r = validator.computeNonAdultBaggageAllowance(segs);

        eq(2, r.getTotalNonAdultSegments(), "mixed: non-adult count");
        eq(true, r.isAllPresent(), "mixed: all present");
        eq(1, r.getSegmentsWithFallback(), "mixed: one fallback");
        System.out.println("PASS: testMixedPassengers");
    }

    void testEmptyInput() {
        ValidationResult r = validator.computeNonAdultBaggageAllowance(new ArrayList<>());
        eq(0, r.getTotalNonAdultSegments(), "empty: count");
        eq(true, r.isAllPresent(), "empty: pass");
        System.out.println("PASS: testEmptyInput");
    }

    void testAllAdults() {
        PassengerSegment a1 = seg("S1", PassengerType.ADT, "MU", "PVGNRT",
                new BaggageAllowance(23, 2, "2PC"));
        ValidationResult r = validator.computeNonAdultBaggageAllowance(Arrays.asList(a1));
        eq(0, r.getTotalNonAdultSegments(), "allAdults: count");
        System.out.println("PASS: testAllAdults");
    }

    void testChildNoBaggage_NoAdultEither() {
        PassengerSegment child = seg("S1", PassengerType.CHD, "9C", "PVGCTU", null);
        ValidationResult r = validator.computeNonAdultBaggageAllowance(Arrays.asList(child));

        eq(false, r.isAllPresent(), "noAdult: missing");
        eq(1, r.getMissingSegments().size(), "noAdult: missing count");
        System.out.println("PASS: testChildNoBaggage_NoAdultEither");
    }

    private PassengerSegment seg(String id, PassengerType pax, String airline, String route,
                                 BaggageAllowance baggage) {
        PassengerSegment s = new PassengerSegment();
        s.setSegmentId(id);
        s.setPassengerType(pax);
        s.setAirlineCode(airline);
        s.setRoute(route);
        s.setBaggageAllowance(baggage);
        return s;
    }

    private void eq(Object expected, Object actual, String msg) {
        if (!expected.equals(actual))
            throw new AssertionError(msg + " — expected: " + expected + ", actual: " + actual);
    }

    private void notNull(Object obj, String msg) {
        if (obj == null) throw new AssertionError(msg + " — expected non-null");
    }
}
