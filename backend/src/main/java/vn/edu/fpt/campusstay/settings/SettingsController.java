package vn.edu.fpt.campusstay.settings;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/settings")
public class SettingsController {

    private final SettingsService service;

    public SettingsController(SettingsService service) {
        this.service = service;
    }

    @GetMapping
    List<SettingsService.SettingView> list() {
        return service.list();
    }

    /** Body: {"KEY": value, ...}; keys not sent keep their value. Values are checked by the service (422). */
    @PutMapping
    @PreAuthorize("hasAnyRole('DORM_MANAGER', 'ACCOUNTANT')")
    List<SettingsService.SettingView> update(@RequestBody Map<String, Object> values) {
        return service.update(values);
    }
}
