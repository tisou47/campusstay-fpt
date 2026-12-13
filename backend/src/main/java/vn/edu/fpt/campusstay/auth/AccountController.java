package vn.edu.fpt.campusstay.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/** Staff accounts (spec lát 22, 3.1, 9). Students are not managed here: they come from the import and log in by OTP. */
@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AccountController {

    public record CreateAccountRequest(@NotBlank @Email @Size(max = 255) String email,
                                       @NotBlank @Size(max = 100) String fullName, @NotNull Set<Role> roles) {}

    /** A field left out (null) stays as it is. */
    public record UpdateAccountRequest(@Size(min = 1, max = 100) String fullName, Set<Role> roles) {}

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    List<AccountService.AccountView> list() {
        return accounts.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountService.AccountView create(@Valid @RequestBody CreateAccountRequest request) {
        return accounts.create(request.email(), request.fullName(), request.roles());
    }

    @PatchMapping("/{id}")
    AccountService.AccountView update(@PathVariable long id, @Valid @RequestBody UpdateAccountRequest request) {
        return accounts.update(id, request.fullName(), request.roles());
    }

    @PostMapping("/{id}/lock")
    AccountService.AccountView lock(@PathVariable long id) {
        return accounts.lock(id);
    }

    @PostMapping("/{id}/unlock")
    AccountService.AccountView unlock(@PathVariable long id) {
        return accounts.unlock(id);
    }

    @PostMapping("/{id}/reset-password")
    AccountService.AccountView resetPassword(@PathVariable long id) {
        return accounts.resetPassword(id);
    }
}
