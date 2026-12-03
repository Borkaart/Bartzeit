package br.com.bartzeit.dashboard.application;

import br.com.bartzeit.appointments.application.AppointmentService;
import br.com.bartzeit.appointments.domain.AppointmentStatus;
import br.com.bartzeit.dashboard.infrastructure.DashboardQueries;
import br.com.bartzeit.shared.tenant.TenantContext;
import br.com.bartzeit.tenants.domain.Barbershop;
import br.com.bartzeit.tenants.infrastructure.BarbershopRepository;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DashboardService {
    private static final int TREND_DAYS = 14;
    private static final int UPCOMING_LIMIT = 6;

    private final DashboardQueries queries;
    private final AppointmentService appointmentService;
    private final BarbershopRepository barbershopRepository;

    public DashboardService(DashboardQueries queries, AppointmentService appointmentService,
                            BarbershopRepository barbershopRepository) {
        this.queries = queries;
        this.appointmentService = appointmentService;
        this.barbershopRepository = barbershopRepository;
    }

    public Dashboard build(TenantContext tenant, LocalDate requestedDate) {
        LocalDate day = requestedDate == null ? LocalDate.now() : requestedDate;
        Barbershop shop = barbershopRepository.findById(tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Tenant was not found."));
        LocalDateTime dayStart = day.atStartOfDay();
        LocalDateTime dayEnd = day.plusDays(1).atStartOfDay();

        DashboardQueries.Totals today = queries.totals(tenant.barbershopId(), dayStart, dayEnd);
        LocalDateTime monthStart = day.withDayOfMonth(1).atStartOfDay();
        DashboardQueries.Totals month = queries.totals(tenant.barbershopId(), monthStart, dayEnd);
        LocalDateTime last30Start = day.minusDays(29).atStartOfDay();
        DashboardQueries.Totals last30 = queries.totals(tenant.barbershopId(), last30Start, dayEnd);

        int openMinutes = (int) Duration.between(shop.getOpeningTime(), shop.getClosingTime()).toMinutes();
        List<BarberOccupancy> occupancy = queries.barberLoad(tenant.barbershopId(), dayStart, dayEnd).stream()
                .map(load -> new BarberOccupancy(load.barberId(), load.name(), load.appointments(),
                        load.bookedMinutes(), percent(load.bookedMinutes(), openMinutes), load.revenue()))
                .toList();

        LocalDate trendStart = day.minusDays(TREND_DAYS - 1L);
        Map<LocalDate, DashboardQueries.DailyFigure> dailyByDay = queries
                .daily(tenant.barbershopId(), trendStart.atStartOfDay(), dayEnd).stream()
                .collect(Collectors.toMap(DashboardQueries.DailyFigure::day, Function.identity()));
        List<DashboardQueries.DailyFigure> trend = new ArrayList<>();
        for (LocalDate cursor = trendStart; !cursor.isAfter(day); cursor = cursor.plusDays(1)) {
            trend.add(dailyByDay.getOrDefault(cursor, new DashboardQueries.DailyFigure(cursor, 0, BigDecimal.ZERO)));
        }

        LocalDateTime now = LocalDateTime.now();
        List<AppointmentService.AppointmentResponse> upcoming = appointmentService
                .listAppointments(tenant, now.minusHours(1), now.plusDays(7), null).stream()
                .filter(a -> a.status() == AppointmentStatus.CONFIRMED || a.status() == AppointmentStatus.IN_PROGRESS)
                .filter(a -> a.endsAt().isAfter(now))
                .limit(UPCOMING_LIMIT)
                .toList();

        return new Dashboard(
                day,
                new DayFigures(today.active(), today.completed(), today.cancelled(),
                        today.expectedRevenue(), today.completedRevenue()),
                new PeriodFigures(month.completed(), month.completedRevenue(),
                        average(month.completedRevenue(), month.completed())),
                new RateFigures(percent(last30.cancelled(), last30.total()), percent(last30.online(), last30.active()),
                        queries.newCustomers(tenant.barbershopId(), day.minusDays(29)), last30.active()),
                queries.topServices(tenant.barbershopId(), last30Start, dayEnd, 5),
                occupancy,
                trend,
                upcoming);
    }

    private static int percent(int part, int whole) {
        return whole <= 0 ? 0 : (int) Math.round(part * 100.0 / whole);
    }

    private static BigDecimal average(BigDecimal total, int count) {
        return count == 0 ? BigDecimal.ZERO : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    public record Dashboard(LocalDate date, DayFigures today, PeriodFigures monthToDate, RateFigures last30Days,
                            List<DashboardQueries.ServiceRanking> topServices, List<BarberOccupancy> barbersToday,
                            List<DashboardQueries.DailyFigure> trend,
                            List<AppointmentService.AppointmentResponse> upcoming) {
    }

    public record DayFigures(int appointments, int completed, int cancelled, BigDecimal expectedRevenue,
                             BigDecimal completedRevenue) {
    }

    public record PeriodFigures(int completed, BigDecimal revenue, BigDecimal averageTicket) {
    }

    public record RateFigures(int cancellationRate, int onlineShare, int newCustomers, int appointments) {
    }

    public record BarberOccupancy(java.util.UUID barberId, String name, int appointments, int bookedMinutes,
                                  int occupancyPercent, BigDecimal revenue) {
    }
}
