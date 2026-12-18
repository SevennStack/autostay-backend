package com.sevennstack.autostay.reporting.infrastructure.http.dto;

import java.math.BigDecimal;
import java.util.List;

public final class ReportResponses {
    private ReportResponses() { }
    public record OccupancyRow(String branchName, String roomType, BigDecimal soldHours, BigDecimal availableHours, BigDecimal occupancyPercentage) { }
    public record RevenueRow(String staffShift, BigDecimal amount) { }
    public record BranchRevenueRow(String branchName, BigDecimal amount) { }
    public record PaymentRevenueRow(String method, BigDecimal amount) { }
    public record Revenue(List<RevenueRow> byStaffShift, List<BranchRevenueRow> byBranch, List<PaymentRevenueRow> byPaymentMethod) { }
    public record RotationRow(String branchName, String roomType, int rooms, long stays, BigDecimal staysPerRoomPerDay) { }
    public record PeakCell(int dayOfWeek, int startHour, long checkIns) { }
    public record HousekeeperCleaning(String housekeeperName, long tasks, BigDecimal averageMinutes) { }
    public record RoomTypeCleaning(String roomType, long tasks, BigDecimal averageMinutes) { }
    public record CleaningTimes(List<HousekeeperCleaning> byHousekeeper, List<RoomTypeCleaning> byRoomType) { }
    public record TopProduct(String productName, long quantity, BigDecimal amount) { }
    public record StockAlert(String branchName, String productName, int stock, int minimumStock) { }
    public record Consumption(List<TopProduct> topProducts, List<StockAlert> stockAlerts) { }
    public record TopRoom(String roomNumber, String roomType, String branchName, BigDecimal revenue) { }
    public record TopHour(String label, long checkIns) { }
    public record TopCashier(String cashierName, long closings, BigDecimal accumulatedDifference) { }
    public record Rankings(List<TopRoom> topRooms, List<TopHour> topHours, List<TopCashier> topCashiers) { }
}
