package com.sevennstack.autostay.reporting.infrastructure.db;

import com.sevennstack.autostay.reporting.infrastructure.http.dto.ReportFilter;
import com.sevennstack.autostay.reporting.infrastructure.http.dto.ReportResponses.*;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DbReportingRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public DbReportingRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    private MapSqlParameterSource params(ReportFilter f) {
        return new MapSqlParameterSource().addValue("branchId", f.branchId()).addValue("from", f.start())
                .addValue("to", f.end().plusDays(1));
    }
    private String branch() { return " AND (CAST(:branchId AS INTEGER) IS NULL OR r.branch_id = CAST(:branchId AS INTEGER))"; }

    public List<OccupancyRow> occupancy(ReportFilter f) {
        var p = params(f);
        return jdbc.query("""
            SELECT b.name, rt.name, COALESCE(SUM(EXTRACT(EPOCH FROM (COALESCE(s.check_out_at, s.scheduled_end_at) - s.check_in_at))/3600),0),
                   COUNT(DISTINCT r.id) * (CAST(:to AS date) - CAST(:from AS date)) * 24
            FROM room r JOIN branch b ON b.id=r.branch_id JOIN room_type rt ON rt.id=r.room_type_id
            LEFT JOIN stay s ON s.room_id=r.id AND s.check_in_at >= :from AND s.check_in_at < :to AND s.status <> 'VOIDED'
            WHERE r.active""" + branch() + " GROUP BY b.name, rt.name ORDER BY b.name, rt.name", p, (rs,n) -> {
                var sold = rs.getBigDecimal(3); var available = rs.getBigDecimal(4);
                return new OccupancyRow(rs.getString(1), rs.getString(2), sold, available,
                        available.signum() == 0 ? java.math.BigDecimal.ZERO : sold.multiply(java.math.BigDecimal.valueOf(100)).divide(available, 2, java.math.RoundingMode.HALF_UP));
            });
    }

    public Revenue revenue(ReportFilter f) {
        var p=params(f); var issued=" c.status='ISSUED' AND c.charged_at >= :from AND c.charged_at < :to";
        var shifts=jdbc.query("SELECT ss.name, COALESCE(SUM(p.amount),0) FROM payment p JOIN cash_register_shift cr ON cr.id=p.cash_register_shift_id JOIN staff_shift ss ON ss.id=cr.staff_shift_id LEFT JOIN charge c ON c.id=p.charge_id WHERE NOT p.voided AND ("+issued+" OR p.reservation_id IS NOT NULL AND p.paid_at >= :from AND p.paid_at < :to) GROUP BY ss.name ORDER BY ss.name",p,(rs,n)->new RevenueRow(rs.getString(1),rs.getBigDecimal(2)));
        var branches=jdbc.query("SELECT b.name, COALESCE(SUM(p.amount),0) FROM payment p JOIN cash_register_shift cr ON cr.id=p.cash_register_shift_id JOIN branch b ON b.id=cr.branch_id LEFT JOIN charge c ON c.id=p.charge_id WHERE NOT p.voided AND ("+issued+" OR p.reservation_id IS NOT NULL AND p.paid_at >= :from AND p.paid_at < :to) GROUP BY b.name ORDER BY b.name",p,(rs,n)->new BranchRevenueRow(rs.getString(1),rs.getBigDecimal(2)));
        var methods=jdbc.query("SELECT pm.name, COALESCE(SUM(p.amount),0) FROM payment p JOIN payment_method pm ON pm.id=p.payment_method_id LEFT JOIN charge c ON c.id=p.charge_id WHERE NOT p.voided AND ("+issued+" OR p.reservation_id IS NOT NULL AND p.paid_at >= :from AND p.paid_at < :to) GROUP BY pm.name ORDER BY pm.name",p,(rs,n)->new PaymentRevenueRow(rs.getString(1),rs.getBigDecimal(2)));
        return new Revenue(shifts, branches, methods);
    }

    public List<RotationRow> rotation(ReportFilter f) {
        var p=params(f); return jdbc.query("SELECT b.name,rt.name,COUNT(DISTINCT r.id),COUNT(s.id), CASE WHEN COUNT(DISTINCT r.id)=0 THEN 0 ELSE COUNT(s.id)::numeric/(COUNT(DISTINCT r.id)*GREATEST(CAST(:to AS date)-CAST(:from AS date),1)) END FROM room r JOIN branch b ON b.id=r.branch_id JOIN room_type rt ON rt.id=r.room_type_id LEFT JOIN stay s ON s.room_id=r.id AND s.check_in_at>=:from AND s.check_in_at<:to AND s.status<>'VOIDED' WHERE r.active"+branch()+" GROUP BY b.name,rt.name ORDER BY b.name,rt.name",p,(rs,n)->new RotationRow(rs.getString(1),rs.getString(2),rs.getInt(3),rs.getLong(4),rs.getBigDecimal(5)));
    }

    public List<PeakCell> peak(ReportFilter f) {
        var p=params(f); return jdbc.query("SELECT EXTRACT(ISODOW FROM check_in_at), (EXTRACT(HOUR FROM check_in_at)::int/2)*2, COUNT(*) FROM stay s JOIN room r ON r.id=s.room_id WHERE s.check_in_at>=:from AND s.check_in_at<:to AND s.status<>'VOIDED'"+branch()+" GROUP BY 1,2 ORDER BY 1,2",p,(rs,n)->new PeakCell(rs.getInt(1),rs.getInt(2),rs.getLong(3)));
    }

    public CleaningTimes cleaning(ReportFilter f) {
        var p=params(f); var base=" FROM cleaning_task ct JOIN room r ON r.id=ct.room_id JOIN room_type rt ON rt.id=r.room_type_id LEFT JOIN user_account u ON u.id=ct.housekeeper_id WHERE ct.status='COMPLETED' AND ct.completed_at>=:from AND ct.completed_at<:to"+branch();
        var staff=jdbc.query("SELECT COALESCE(u.full_name,'Sin asignar'),COUNT(*),AVG(EXTRACT(EPOCH FROM (ct.completed_at-ct.started_at))/60)"+base+" GROUP BY u.full_name ORDER BY u.full_name",p,(rs,n)->new HousekeeperCleaning(rs.getString(1),rs.getLong(2),rs.getBigDecimal(3)));
        var types=jdbc.query("SELECT rt.name,COUNT(*),AVG(EXTRACT(EPOCH FROM (ct.completed_at-ct.started_at))/60)"+base+" GROUP BY rt.name ORDER BY rt.name",p,(rs,n)->new RoomTypeCleaning(rs.getString(1),rs.getLong(2),rs.getBigDecimal(3)));
        return new CleaningTimes(staff,types);
    }

    public Consumption consumption(ReportFilter f) {
        var p=params(f); var products=jdbc.query("SELECT pr.name,SUM(oi.quantity),SUM(oi.subtotal) FROM customer_order_item oi JOIN customer_order o ON o.id=oi.order_id JOIN product pr ON pr.id=oi.product_id JOIN stay s ON s.id=o.stay_id JOIN room r ON r.id=s.room_id WHERE o.status<>'CANCELLED' AND o.ordered_at>=:from AND o.ordered_at<:to"+branch()+" GROUP BY pr.name ORDER BY SUM(oi.quantity) DESC LIMIT 10",p,(rs,n)->new TopProduct(rs.getString(1),rs.getLong(2),rs.getBigDecimal(3)));
        var alerts=jdbc.query("SELECT b.name,pr.name,i.stock,i.minimum_stock FROM inventory i JOIN branch b ON b.id=i.branch_id JOIN product pr ON pr.id=i.product_id WHERE i.stock<i.minimum_stock"+(f.branchId()==null?"":" AND i.branch_id=:branchId")+" ORDER BY b.name,pr.name",p,(rs,n)->new StockAlert(rs.getString(1),rs.getString(2),rs.getInt(3),rs.getInt(4)));
        return new Consumption(products,alerts);
    }

    public Rankings rankings(ReportFilter f) {
        var p=params(f); var rooms=jdbc.query("SELECT r.number,rt.name,b.name,COALESCE(SUM(c.total),0) FROM room r JOIN room_type rt ON rt.id=r.room_type_id JOIN branch b ON b.id=r.branch_id LEFT JOIN stay s ON s.room_id=r.id LEFT JOIN charge c ON c.stay_id=s.id AND c.status='ISSUED' AND c.charged_at>=:from AND c.charged_at<:to WHERE 1=1"+branch()+" GROUP BY r.number,rt.name,b.name ORDER BY 4 DESC LIMIT 5",p,(rs,n)->new TopRoom(rs.getString(1),rs.getString(2),rs.getString(3),rs.getBigDecimal(4)));
        var hours=jdbc.query("SELECT EXTRACT(ISODOW FROM check_in_at)::int,(EXTRACT(HOUR FROM check_in_at)::int/2)*2,COUNT(*) FROM stay s JOIN room r ON r.id=s.room_id WHERE s.check_in_at>=:from AND s.check_in_at<:to"+branch()+" GROUP BY 1,2 ORDER BY 3 DESC LIMIT 5",p,(rs,n)->new TopHour("Día "+rs.getInt(1)+" "+String.format("%02d:00 a %02d:00",rs.getInt(2),(rs.getInt(2)+2)%24),rs.getLong(3)));
        var cash=jdbc.query("SELECT u.full_name,COUNT(*),COALESCE(SUM(ABS(cr.difference)),0) FROM cash_register_shift cr JOIN user_account u ON u.id=cr.user_id WHERE cr.closed_at IS NOT NULL AND cr.opened_at>=:from AND cr.opened_at<:to"+(f.branchId()==null?"":" AND cr.branch_id=:branchId")+" GROUP BY u.full_name ORDER BY 3 LIMIT 5",p,(rs,n)->new TopCashier(rs.getString(1),rs.getLong(2),rs.getBigDecimal(3)));
        return new Rankings(rooms,hours,cash);
    }
}
