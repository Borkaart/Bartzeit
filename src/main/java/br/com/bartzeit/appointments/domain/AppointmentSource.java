package br.com.bartzeit.appointments.domain;

/** Who created the booking: the front desk/owner (STAFF) or the customer in the marketplace (ONLINE). */
public enum AppointmentSource {
    STAFF,
    ONLINE
}
