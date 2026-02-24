package com.internalsearch.baggage;

import java.util.*;
import java.util.logging.Logger;

/**
 * 非成人旅客行李额校验与补全工具。
 *
 * 当入参存在非成人旅客(CHD/INF)时，供应商返回的结果中非成人节点不一定包含行李额。
 * 此工具负责：
 * 1. 校验非成人行李额是否存在
 * 2. 根据降级策略补全缺失的行李额
 * 3. 记录缺失情况用于监控
 */
public class NonAdultBaggageAllowanceValidator {

    private static final Logger log = Logger.getLogger(NonAdultBaggageAllowanceValidator.class.getName());

    public enum PassengerType {
        ADT,  // Adult (成人)
        CHD,  // Child (儿童, 2-11岁)
        CNN,  // Child (儿童, 同CHD)
        INF   // Infant (婴儿, 0-2岁)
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
            this.isFallback = false;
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
            return "BaggageAllowance{" +
                    "weightInKg=" + weightInKg +
                    ", pieceCount=" + pieceCount +
                    ", description='" + description + '\'' +
                    ", isFallback=" + isFallback +
                    '}';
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
            return "ValidationResult{" +
                    "totalNonAdult=" + totalNonAdultSegments +
                    ", withBaggage=" + segmentsWithBaggage +
                    ", withFallback=" + segmentsWithFallback +
                    ", missing=" + missingSegments.size() +
                    '}';
        }
    }

    /**
     * 校验非成人旅客的行李额是否完整。
     * 不修改任何数据，仅做检查。
     */
    public ValidationResult validate(List<PassengerSegment> segments) {
        ValidationResult result = new ValidationResult();

        for (PassengerSegment segment : segments) {
            if (isNonAdult(segment.getPassengerType())) {
                result.totalNonAdultSegments++;

                BaggageAllowance baggage = segment.getBaggageAllowance();
                if (baggage == null || baggage.isEmpty()) {
                    result.missingSegments.add(segment.getSegmentId());
                    result.warnings.add(String.format(
                            "Non-adult baggage missing: segmentId=%s, paxType=%s, airline=%s, route=%s",
                            segment.getSegmentId(),
                            segment.getPassengerType(),
                            segment.getAirlineCode(),
                            segment.getRoute()
                    ));
                } else {
                    result.segmentsWithBaggage++;
                    if (baggage.isFallback()) {
                        result.segmentsWithFallback++;
                    }
                }
            }
        }

        if (!result.isAllPresent()) {
            log.warning("Non-adult baggage allowance validation failed: " + result);
        }

        return result;
    }

    /**
     * 校验并补全非成人旅客的行李额。
     *
     * 降级策略：
     * 1. 如果已有行李额 → 保持不变
     * 2. 如果缺失，且同航段存在成人行李额：
     *    - 儿童(CHD/CNN): 使用成人行李额
     *    - 婴儿(INF): 标记为无免费行李额(0kg/0件)
     * 3. 如果完全无法推算 → 标记为待确认
     */
    public ValidationResult validateAndEnrich(List<PassengerSegment> segments) {
        Map<String, BaggageAllowance> adultBaggageBySegment = buildAdultBaggageIndex(segments);

        ValidationResult result = new ValidationResult();

        for (PassengerSegment segment : segments) {
            if (!isNonAdult(segment.getPassengerType())) {
                continue;
            }

            result.totalNonAdultSegments++;
            BaggageAllowance baggage = segment.getBaggageAllowance();

            if (baggage != null && !baggage.isEmpty()) {
                result.segmentsWithBaggage++;
                continue;
            }

            BaggageAllowance fallback = buildFallback(
                    segment.getPassengerType(),
                    segment.getSegmentId(),
                    adultBaggageBySegment
            );

            if (fallback != null) {
                segment.setBaggageAllowance(fallback);
                result.segmentsWithBaggage++;
                result.segmentsWithFallback++;
                result.warnings.add(String.format(
                        "Fallback baggage applied: segmentId=%s, paxType=%s, baggage=%s",
                        segment.getSegmentId(),
                        segment.getPassengerType(),
                        fallback
                ));
            } else {
                result.missingSegments.add(segment.getSegmentId());
                result.warnings.add(String.format(
                        "Unable to determine baggage: segmentId=%s, paxType=%s, airline=%s",
                        segment.getSegmentId(),
                        segment.getPassengerType(),
                        segment.getAirlineCode()
                ));
            }
        }

        return result;
    }

    private BaggageAllowance buildFallback(PassengerType paxType, String segmentId,
                                           Map<String, BaggageAllowance> adultBaggageBySegment) {
        switch (paxType) {
            case CHD:
            case CNN:
                return buildChildFallback(segmentId, adultBaggageBySegment);
            case INF:
                return buildInfantFallback();
            default:
                return null;
        }
    }

    private BaggageAllowance buildChildFallback(String segmentId,
                                                 Map<String, BaggageAllowance> adultBaggageBySegment) {
        BaggageAllowance adultBaggage = adultBaggageBySegment.get(segmentId);
        if (adultBaggage != null && !adultBaggage.isEmpty()) {
            BaggageAllowance fallback = new BaggageAllowance(
                    adultBaggage.getWeightInKg(),
                    adultBaggage.getPieceCount(),
                    "Fallback: same as adult"
            );
            fallback.setFallback(true);
            return fallback;
        }
        return null;
    }

    private BaggageAllowance buildInfantFallback() {
        BaggageAllowance fallback = new BaggageAllowance(0, 0,
                "Fallback: infant typically has no free checked baggage");
        fallback.setFallback(true);
        return fallback;
    }

    private Map<String, BaggageAllowance> buildAdultBaggageIndex(List<PassengerSegment> segments) {
        Map<String, BaggageAllowance> index = new HashMap<>();
        for (PassengerSegment segment : segments) {
            if (segment.getPassengerType() == PassengerType.ADT) {
                BaggageAllowance baggage = segment.getBaggageAllowance();
                if (baggage != null && !baggage.isEmpty()) {
                    index.put(segment.getSegmentId(), baggage);
                }
            }
        }
        return index;
    }

    private boolean isNonAdult(PassengerType type) {
        return type == PassengerType.CHD
                || type == PassengerType.CNN
                || type == PassengerType.INF;
    }
}
