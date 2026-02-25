package com.internalsearch.baggage;

import java.util.*;
import java.util.logging.Logger;

public class NonAdultBaggageAllowanceValidator {

    private static final Logger log = Logger.getLogger(NonAdultBaggageAllowanceValidator.class.getName());

    public enum PassengerType {
        ADT, CHD, CNN, INF
    }

    public static class BaggageAllowance {
        private Integer weightInKg;
        private Integer pieceCount;
        private String description;
        private boolean isFallback;

        public BaggageAllowance() {}

        public BaggageAllowance(Integer weightInKg, Integer pieceCount, String description) {
            this.weightInKg = weightInKg;
            this.pieceCount = pieceCount;
            this.description = description;
        }

        public Integer getWeightInKg() { return weightInKg; }
        public void setWeightInKg(Integer weightInKg) { this.weightInKg = weightInKg; }
        public Integer getPieceCount() { return pieceCount; }
        public void setPieceCount(Integer pieceCount) { this.pieceCount = pieceCount; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public boolean isFallback() { return isFallback; }
        public void setFallback(boolean fallback) { isFallback = fallback; }

        public boolean isEmpty() {
            return weightInKg == null && pieceCount == null;
        }

        @Override
        public String toString() {
            return "BaggageAllowance{weight=" + weightInKg + "kg, piece=" + pieceCount +
                    ", desc='" + description + "', fallback=" + isFallback + '}';
        }
    }

    public static class PassengerSegment {
        private String segmentId;
        private PassengerType passengerType;
        private String airlineCode;
        private String route;
        private BaggageAllowance baggageAllowance;

        public String getSegmentId() { return segmentId; }
        public void setSegmentId(String segmentId) { this.segmentId = segmentId; }
        public PassengerType getPassengerType() { return passengerType; }
        public void setPassengerType(PassengerType passengerType) { this.passengerType = passengerType; }
        public String getAirlineCode() { return airlineCode; }
        public void setAirlineCode(String airlineCode) { this.airlineCode = airlineCode; }
        public String getRoute() { return route; }
        public void setRoute(String route) { this.route = route; }
        public BaggageAllowance getBaggageAllowance() { return baggageAllowance; }
        public void setBaggageAllowance(BaggageAllowance baggageAllowance) { this.baggageAllowance = baggageAllowance; }
    }

    public static class ValidationResult {
        private final List<String> warnings = new ArrayList<>();
        private final List<String> missingSegments = new ArrayList<>();
        private int totalNonAdultSegments;
        private int segmentsWithBaggage;
        private int segmentsWithFallback;

        public List<String> getWarnings() { return warnings; }
        public List<String> getMissingSegments() { return missingSegments; }
        public int getTotalNonAdultSegments() { return totalNonAdultSegments; }
        public int getSegmentsWithBaggage() { return segmentsWithBaggage; }
        public int getSegmentsWithFallback() { return segmentsWithFallback; }
        public boolean isAllPresent() { return missingSegments.isEmpty(); }

        @Override
        public String toString() {
            return "ValidationResult{totalNonAdult=" + totalNonAdultSegments +
                    ", withBaggage=" + segmentsWithBaggage +
                    ", withFallback=" + segmentsWithFallback +
                    ", missing=" + missingSegments.size() + '}';
        }
    }

    /**
     * 一个方法完成所有逻辑：校验非成人行李额，缺失时按降级策略补全，直接返回结果。
     *
     * 降级策略:
     *   CHD/CNN → 取同航段成人行李额
     *   INF     → 0kg/0件
     */
    public ValidationResult computeNonAdultBaggageAllowance(List<PassengerSegment> segments) {
        ValidationResult result = new ValidationResult();

        Map<String, BaggageAllowance> adultBaggageBySegment = new HashMap<>();
        for (PassengerSegment seg : segments) {
            if (seg.getPassengerType() == PassengerType.ADT) {
                BaggageAllowance b = seg.getBaggageAllowance();
                if (b != null && !b.isEmpty()) {
                    adultBaggageBySegment.put(seg.getSegmentId(), b);
                }
            }
        }

        for (PassengerSegment seg : segments) {
            PassengerType pax = seg.getPassengerType();
            if (pax == PassengerType.ADT) {
                continue;
            }

            result.totalNonAdultSegments++;
            BaggageAllowance baggage = seg.getBaggageAllowance();

            if (baggage != null && !baggage.isEmpty()) {
                result.segmentsWithBaggage++;
                continue;
            }

            BaggageAllowance fallback = null;
            if (pax == PassengerType.CHD || pax == PassengerType.CNN) {
                BaggageAllowance adultBaggage = adultBaggageBySegment.get(seg.getSegmentId());
                if (adultBaggage != null) {
                    fallback = new BaggageAllowance(adultBaggage.getWeightInKg(),
                            adultBaggage.getPieceCount(), "Fallback: same as adult");
                    fallback.setFallback(true);
                }
            } else if (pax == PassengerType.INF) {
                fallback = new BaggageAllowance(0, 0, "Fallback: infant no free checked baggage");
                fallback.setFallback(true);
            }

            if (fallback != null) {
                seg.setBaggageAllowance(fallback);
                result.segmentsWithBaggage++;
                result.segmentsWithFallback++;
                result.warnings.add(String.format("Fallback applied: segment=%s, pax=%s, baggage=%s",
                        seg.getSegmentId(), pax, fallback));
            } else {
                result.missingSegments.add(seg.getSegmentId());
                result.warnings.add(String.format("Baggage unknown: segment=%s, pax=%s, airline=%s",
                        seg.getSegmentId(), pax, seg.getAirlineCode()));
            }
        }

        if (!result.isAllPresent()) {
            log.warning("Non-adult baggage validation failed: " + result);
        }

        return result;
    }
}
