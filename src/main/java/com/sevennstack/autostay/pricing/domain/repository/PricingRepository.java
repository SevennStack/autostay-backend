package com.sevennstack.autostay.pricing.domain.repository;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingSurchargeDay;
import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingConfiguration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Defines persistence operations for pricing configuration. */
public interface PricingRepository {
    /** Finds the complete configuration used to quote a stay.
     *
     * @param roomTypeId room type identifier
     * @param stayShiftId stay shift identifier
     * @param pricingDate date used to select effective rates
     * @param isoDay check-in weekday using ISO numbering
     * @return the configuration, or empty when any required value is missing
     */
    Optional<StayPricingConfiguration> findConfiguration(
            int roomTypeId, int stayShiftId, LocalDate pricingDate, int isoDay);

    /** Returns all configured stay shifts. */
    List<PricingStayShift> findShifts();

    /** Returns base rates effective on the given date.
     *
     * @param asOfDate date used to select effective rates
     * @return effective base rates
     */
    List<PricingRate> findRates(LocalDate asOfDate);

    /** Returns overtime rates effective on the given date.
     *
     * @param asOfDate date used to select effective rates
     * @return effective overtime rates
     */
    List<PricingOvertimeRate> findOvertimeRates(LocalDate asOfDate);

    /** Returns configured surcharge percentages for each weekday. */
    List<PricingSurchargeDay> findSurchargeDays();

    /** Persists base rates, overtime rates, and surcharge percentages.
     *
     * @param changes values to save
     * @param effectiveFrom first date on which new rates apply
     */
    void save(PricingChanges changes, LocalDate effectiveFrom);
}