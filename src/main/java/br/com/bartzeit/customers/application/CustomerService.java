package br.com.bartzeit.customers.application;

import br.com.bartzeit.customers.domain.Customer;
import br.com.bartzeit.customers.infrastructure.CustomerRepository;
import br.com.bartzeit.shared.error.ResourceNotFoundException;
import br.com.bartzeit.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class CustomerService {
    private static final int SEARCH_LIMIT = 50;

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    public CustomerResponse createCustomer(TenantContext tenant, CreateCustomerRequest request) {
        Customer customer = new Customer(UUID.randomUUID(), tenant.barbershopId(), request.name().trim(),
                blankToNull(request.email()), blankToNull(request.phone()));
        return toResponse(customerRepository.save(customer));
    }

    public List<CustomerResponse> listCustomers(TenantContext tenant) {
        return listCustomers(tenant, null);
    }

    public List<CustomerResponse> listCustomers(TenantContext tenant, String query) {
        List<Customer> customers = query == null || query.isBlank()
                ? customerRepository.findAllByBarbershopId(tenant.barbershopId())
                : customerRepository.search(tenant.barbershopId(),
                        query.length() > 120 ? query.substring(0, 120) : query, SEARCH_LIMIT);
        return customers.stream().map(this::toResponse).toList();
    }

    public CustomerResponse getCustomer(TenantContext tenant, UUID customerId) {
        return toResponse(requireCustomerInTenant(tenant, customerId));
    }

    public CustomerResponse updateCustomer(TenantContext tenant, UUID customerId, CreateCustomerRequest request) {
        Customer customer = requireCustomerInTenant(tenant, customerId);
        customer.setName(request.name().trim());
        customer.setEmail(blankToNull(request.email()));
        customer.setPhone(blankToNull(request.phone()));
        return toResponse(customerRepository.save(customer));
    }

    public Customer requireCustomerInTenant(TenantContext tenant, UUID customerId) {
        return customerRepository.findByIdAndBarbershopId(customerId, tenant.barbershopId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer was not found in this tenant."));
    }

    public CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getBarbershopId(), customer.getName(),
                customer.getEmail(), customer.getPhone(), customer.getAccountId() != null);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record CreateCustomerRequest(String name, String email, String phone) {
    }

    /** {@code onlineAccount} tells staff the customer books through the marketplace. */
    public record CustomerResponse(UUID id, UUID barbershopId, String name, String email, String phone,
                                   boolean onlineAccount) {
    }
}
