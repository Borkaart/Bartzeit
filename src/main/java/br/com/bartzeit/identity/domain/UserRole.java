package br.com.bartzeit.identity.domain;

/**
 * Tenant account roles.
 * OWNER manages the whole barbershop; STAFF runs the front desk (agenda and customers);
 * BARBER is a professional who only works with their own schedule.
 */
public enum UserRole {
    OWNER,
    STAFF,
    BARBER
}
