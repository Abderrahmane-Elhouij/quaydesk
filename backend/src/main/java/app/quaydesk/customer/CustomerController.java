package app.quaydesk.customer;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customers")
@Tag(name = "Customers")
public class CustomerController {

    public record CustomerView(Long id, String name, Tier tier) {
    }

    private final CustomerRepository customers;

    public CustomerController(CustomerRepository customers) {
        this.customers = customers;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "All customers, for pickers and filters")
    public List<CustomerView> list() {
        return customers.findAllByOrderByNameAsc().stream()
                .map(c -> new CustomerView(c.getId(), c.getName(), c.getTier()))
                .toList();
    }
}
